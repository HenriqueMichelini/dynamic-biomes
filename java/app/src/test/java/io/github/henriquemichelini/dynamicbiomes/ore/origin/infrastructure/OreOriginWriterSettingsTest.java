package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OreOriginWriterSettingsTest {
    @TempDir
    Path directory;

    @Test
    void bundledSettingsMatchTheDefaults() throws IOException {
        Path file = directory.resolve("config.yml");
        try (var defaults = getClass().getResourceAsStream("/config.yml")) {
            Files.copy(defaults, file);
        }
        assertEquals(new OreOriginWriterSettings(4096, 128, 100, 5000), OreOriginWriterSettings.load(file));
        assertEquals(OreOriginWriterSettings.DEFAULTS, OreOriginWriterSettings.load(file));
    }

    @Test
    void loadsEachOverride() throws IOException {
        assertEquals(new OreOriginWriterSettings(300, 20, 15, 3000), load("""
            ore-origin-writer:
              queue-capacity: 300
              batch-size: 20
              retry-delay-ms: 15
              shutdown-timeout-ms: 3000
            """));
    }

    @Test
    void usesDefaultsForOmittedSettings() throws IOException {
        assertEquals(OreOriginWriterSettings.DEFAULTS, load("{}"));
        assertEquals(new OreOriginWriterSettings(1, 128, 100, 5000), load("""
            ore-origin-writer:
              queue-capacity: 1
            """));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "'8'", "null", "2147483648"})
    void rejectsInvalidValuesAndNamesTheSetting(String value) {
        var error = assertThrows(IllegalArgumentException.class,
            () -> load("ore-origin-writer:\n  retry-delay-ms: " + value + "\n"));
        assertTrue(error.getMessage().contains("ore-origin-writer.retry-delay-ms"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ore-origin-writer: []",
        "ore-origin-writer:\n  queue-capcity: 2",
        "ore-origin-writer:\n  batch-size: 10\n  batch-size: 20"
    })
    void rejectsInvalidMappings(String yaml) {
        assertThrows(IllegalArgumentException.class, () -> load(yaml));
    }

    private OreOriginWriterSettings load(String yaml) throws IOException {
        Path file = directory.resolve("config.yml");
        Files.writeString(file, yaml);
        return OreOriginWriterSettings.load(file);
    }
}
