package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.yaml.snakeyaml.error.YAMLException;

class LegacyOreOriginReaderTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void absentYamlFileContainsNoOrigins() {
        Path missing = temporaryDirectory.resolve("missing/ore-origins.yml");
        assertEquals(Set.of(), LegacyOreOriginReader.readPlayerPlaced(missing));
    }

    @Test
    void invalidPersistedDataStillFailsAfterReadingAValidEntry() throws IOException {
        Path repositoryFile = temporaryDirectory.resolve("ore-origins.yml");
        Files.writeString(
            repositoryFile,
            """
            origins:
              - world: fdab89dd-8aac-4be0-9c26-8752ae6ce85e
                x: 11
                y: 64
                z: -20
                type: PLAYER_PLACED
              - world: not-a-uuid
                x: 10
                y: 64
                z: -20
                type: PLAYER_PLACED
            """
        );

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> LegacyOreOriginReader.readPlayerPlaced(repositoryFile)
        );

        assertTrue(exception.getMessage().contains("world"));
    }

    @Test
    void rejectsDuplicateOriginYamlKeys() throws IOException {
        Path repositoryFile = temporaryDirectory.resolve("ore-origins.yml");
        Files.writeString(repositoryFile, """
            origins:
              - world: fdab89dd-8aac-4be0-9c26-8752ae6ce85e
                x: 10
                y: 64
                z: -20
                type: PLAYER_PLACED
                type: NATURAL
            """);


        assertThrows(YAMLException.class, () -> LegacyOreOriginReader.readPlayerPlaced(repositoryFile));
    }
}
