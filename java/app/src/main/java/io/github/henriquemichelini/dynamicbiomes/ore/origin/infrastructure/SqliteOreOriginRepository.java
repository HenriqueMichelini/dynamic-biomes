package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginPersistenceException;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

/** Owned by the ore-origin writer thread. */
public final class SqliteOreOriginRepository implements AutoCloseable {
    private final Path database;
    private final Path legacyFile;
    private Connection connection;

    public SqliteOreOriginRepository(Path database, Path legacyFile) {
        this.database = database;
        this.legacyFile = legacyFile;
        try {
            openConnection();
            migrateIfNeeded();
        } catch (SQLException | RuntimeException failure) {
            closeAfterFailure(failure);
            if (failure instanceof RuntimeException runtimeFailure) throw runtimeFailure;
            throw persistenceFailure("initialize", failure);
        }
    }

    public HashSet<BlockPosition> load() {
        try (var statement = connection.createStatement();
             var rows = statement.executeQuery("""
                 SELECT uuid, x, y, z FROM player_placed_ore
                 JOIN world_uuid ON world_uuid.id = player_placed_ore.world_id
                 """)) {
            HashSet<BlockPosition> placed = new HashSet<>();
            while (rows.next()) {
                ByteBuffer uuid = ByteBuffer.wrap(rows.getBytes(1));
                WorldReference world = new WorldReference(new UUID(uuid.getLong(), uuid.getLong()));
                placed.add(new BlockPosition(world, rows.getInt(2), rows.getInt(3), rows.getInt(4)));
            }
            return placed;
        } catch (SQLException failure) {
            throw persistenceFailure("load", failure);
        }
    }

    public void writeBatch(List<OreOriginChange> changes) {
        try {
            if (connection == null) openConnection();
            connection.setAutoCommit(false);
            apply(changes);
            connection.commit();
            connection.setAutoCommit(true);
        } catch (SQLException failure) {
            // Closing discards an uncommitted transaction. Replaying also covers an ambiguous commit.
            closeAfterFailure(failure);
            throw persistenceFailure("write", failure);
        }
    }

    private void openConnection() throws SQLException {
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(250);
        SQLiteDataSource source = new SQLiteDataSource(config);
        source.setUrl("jdbc:sqlite:" + database.toAbsolutePath());
        connection = source.getConnection();
    }

    private void migrateIfNeeded() throws SQLException {
        connection.setAutoCommit(false);
        try (var statement = connection.createStatement()) {
            int version;
            try (var rows = statement.executeQuery("PRAGMA user_version")) {
                version = rows.getInt(1);
            }
            if (version == 0) {
                statement.executeUpdate("""
                    CREATE TABLE world_uuid (
                        id INTEGER PRIMARY KEY,
                        uuid BLOB NOT NULL UNIQUE CHECK (length(uuid) = 16)
                    )
                    """);
                statement.executeUpdate("""
                    CREATE TABLE player_placed_ore (
                        world_id INTEGER NOT NULL REFERENCES world_uuid(id),
                        x INTEGER NOT NULL,
                        y INTEGER NOT NULL,
                        z INTEGER NOT NULL,
                        PRIMARY KEY (world_id, x, y, z)
                    ) WITHOUT ROWID
                    """);
                Set<BlockPosition> imported = LegacyOreOriginReader.readPlayerPlaced(legacyFile);
                if (!imported.isEmpty()) {
                    apply(List.of(new OreOriginChange(Set.of(), imported)));
                }
                statement.executeUpdate("PRAGMA user_version = 1");
            } else if (version != 1) {
                throw new SQLException("Unsupported ore origin schema version " + version);
            }
        }
        connection.commit();
        connection.setAutoCommit(true);
    }

    private void apply(List<OreOriginChange> changes) throws SQLException {
        try (var findWorld = connection.prepareStatement("SELECT id FROM world_uuid WHERE uuid = ?");
             var insertWorld = connection.prepareStatement("INSERT INTO world_uuid (uuid) VALUES (?)");
             var remove = connection.prepareStatement("""
                 DELETE FROM player_placed_ore WHERE world_id = ? AND x = ? AND y = ? AND z = ?
                 """);
             var add = connection.prepareStatement("""
                 INSERT INTO player_placed_ore (world_id, x, y, z) VALUES (?, ?, ?, ?)
                 ON CONFLICT (world_id, x, y, z) DO NOTHING
                 """)) {
            Map<UUID, Long> worldIds = new HashMap<>();
            for (OreOriginChange change : changes) {
                for (BlockPosition position : change.removals()) {
                    UUID world = position.world().id();
                    Long id = worldIds.get(world);
                    if (id == null) {
                        id = findWorldId(findWorld, encode(world));
                        if (id != null) worldIds.put(world, id);
                    }
                    if (id != null) update(remove, id, position);
                }
                for (BlockPosition position : change.additions()) {
                    UUID world = position.world().id();
                    Long id = worldIds.get(world);
                    if (id == null) {
                        byte[] uuid = encode(world);
                        id = findWorldId(findWorld, uuid);
                        if (id == null) {
                            insertWorld.setBytes(1, uuid);
                            insertWorld.executeUpdate();
                            id = findWorldId(findWorld, uuid);
                            if (id == null) throw new SQLException("Could not resolve inserted world " + world);
                        }
                        worldIds.put(world, id);
                    }
                    update(add, id, position);
                }
            }
        }
    }

    private static byte[] encode(UUID uuid) {
        return ByteBuffer.allocate(16).putLong(uuid.getMostSignificantBits())
            .putLong(uuid.getLeastSignificantBits()).array();
    }

    private static Long findWorldId(PreparedStatement statement, byte[] uuid) throws SQLException {
        statement.setBytes(1, uuid);
        try (var rows = statement.executeQuery()) {
            return rows.next() ? rows.getLong(1) : null;
        }
    }

    private static void update(PreparedStatement statement, long world, BlockPosition position) throws SQLException {
        statement.setLong(1, world);
        statement.setInt(2, position.x());
        statement.setInt(3, position.y());
        statement.setInt(4, position.z());
        statement.executeUpdate();
    }

    private OreOriginPersistenceException persistenceFailure(String operation, Throwable failure) {
        return new OreOriginPersistenceException("Could not " + operation + " ore origins in " + database, failure);
    }

    private void closeAfterFailure(Throwable failure) {
        try {
            close();
        } catch (RuntimeException closeFailure) {
            failure.addSuppressed(closeFailure);
        }
    }

    @Override
    public void close() {
        if (connection == null) return;
        try {
            connection.close();
        } catch (SQLException failure) {
            throw persistenceFailure("close", failure);
        } finally {
            connection = null;
        }
    }
}
