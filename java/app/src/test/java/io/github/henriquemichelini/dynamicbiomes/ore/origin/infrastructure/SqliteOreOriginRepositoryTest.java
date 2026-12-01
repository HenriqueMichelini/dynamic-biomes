package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginChange;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginPersistenceException;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.nio.file.Files;
import java.nio.file.Path;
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
