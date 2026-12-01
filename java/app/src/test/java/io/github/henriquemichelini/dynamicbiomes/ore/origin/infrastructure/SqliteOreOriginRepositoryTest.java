package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginPersistenceException;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class SqliteOreOriginRepositoryTest {
    @TempDir
    Path directory;

    @Test
    void importsOnlyPlacedOreOnceAndRestoresCommittedChangesOnReopen() throws Exception {
        Path legacy = directory.resolve("ore-origins.yml");
        BlockPosition first = position(UUID.randomUUID(), -10);
        BlockPosition otherWorld = position(UUID.randomUUID(), -10);
        BlockPosition natural = position(first.world().id(), -11);
        String yaml = "origins:\n" + entry(first, "PLAYER_PLACED")
            + entry(otherWorld, "PLAYER_PLACED") + entry(natural, "NATURAL");
        Files.writeString(legacy, yaml);

        try (var repository = open()) {
            assertEquals(Set.of(first, otherWorld), repository.load());
            var change = new OreOriginChange(Set.of(first), Set.of(natural));
            repository.writeBatch(List.of(change, change));
        }

        try (var repository = open()) {
            assertEquals(Set.of(otherWorld, natural), repository.load());
        }
        assertEquals(yaml, Files.readString(legacy));
    }

    @Test
    void importsAndReopensLegacySnapshotsLargerThanTheDefaultYamlLimit() throws Exception {
        Path legacy = directory.resolve("ore-origins.yml");
        UUID world = UUID.fromString("fdab89dd-8aac-4be0-9c26-8752ae6ce85e");
        Set<BlockPosition> placed = new HashSet<>();
        StringBuilder yaml = new StringBuilder("origins:\n");
        for (int x = 0; x < 40_000; x++) {
            BlockPosition position = position(world, x);
            placed.add(position);
            yaml.append(entry(position, "PLAYER_PLACED"));
        }
        yaml.append(entry(position(world, -1), "NATURAL"));
        String snapshot = yaml.toString();
        assertTrue(snapshot.length() > 3_145_728);
        Files.writeString(legacy, snapshot);

        try (var repository = open()) {
            assertEquals(placed, repository.load());
        }
        try (var repository = open()) {
            assertEquals(placed, repository.load());
        }
        assertEquals(snapshot, Files.readString(legacy));
    }

    @Test
    void leavesAnInvalidMigrationUnmarkedSoItCanBeRetried() throws Exception {
        Path legacy = directory.resolve("ore-origins.yml");
        BlockPosition first = position(UUID.randomUUID(), 2);
        Files.writeString(legacy, "origins:\n" + entry(first, "PLAYER_PLACED") + "  - broken\n");
        assertThrows(IllegalArgumentException.class, this::open);

        Files.writeString(legacy, "origins:\n" + entry(first, "PLAYER_PLACED"));
        try (var repository = open()) {
            assertEquals(Set.of(first), repository.load());
        }
    }

    @Test
    void aFailureAfterAnEarlierChangeRollsBackTheWholeBatch() throws Exception {
        var original = position(UUID.randomUUID(), 9);
        var replacement = position(original.world().id(), 10);
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + directory.resolve("ore-origins.sqlite"));

        try (var repository = open(); var connection = source.getConnection();
             var statement = connection.createStatement()) {
            repository.writeBatch(List.of(new OreOriginChange(Set.of(), Set.of(original))));
            statement.execute("""
                CREATE TRIGGER reject_replacement BEFORE INSERT ON player_placed_ore
                WHEN NEW.x = 10 BEGIN SELECT RAISE(ABORT, 'injected failure'); END
                """);
            var changes = List.of(
                new OreOriginChange(Set.of(original), Set.of()),
                new OreOriginChange(Set.of(), Set.of(replacement))
            );
            assertThrows(OreOriginPersistenceException.class, () -> repository.writeBatch(changes));
            try (var recovered = open()) {
                assertEquals(Set.of(original), recovered.load());
            }

            statement.execute("DROP TRIGGER reject_replacement");
            repository.writeBatch(changes);
            assertEquals(Set.of(replacement), repository.load());
        }
    }

    private SqliteOreOriginRepository open() {
        return new SqliteOreOriginRepository(
            directory.resolve("ore-origins.sqlite"), directory.resolve("ore-origins.yml")
        );
    }

    private static BlockPosition position(UUID world, int x) {
        return new BlockPosition(new WorldReference(world), x, 64, -20);
    }

    private static String entry(BlockPosition position, String type) {
        return """
              - world: %s
                x: %d
                y: %d
                z: %d
                type: %s
            """.formatted(position.world().id(), position.x(), position.y(), position.z(), type);
    }
}
