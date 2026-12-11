package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class YamlCropCatchUpSettingsTest {
    @TempDir Path directory;

    @Test
    void oldConfigsRetainAnOptInDefault() throws IOException {
        Path file = Files.writeString(directory.resolve("config.yml"), "player-heat-stress: {}");
        assertEquals(new YamlCropCatchUpSettings(false, 24_000), YamlCropCatchUpSettings.load(file));
    }

    @Test
    void validatesAnExplicitCapAndEnabledSetting() throws IOException {
        Path file = Files.writeString(directory.resolve("config.yml"), """
            crop-catch-up:
              enabled: true
              max-active-ticks: 1040
            """);
        assertEquals(new YamlCropCatchUpSettings(true, 1040), YamlCropCatchUpSettings.load(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "120001", "3.4", "true", "'100'", "null", "9223372036854775808"})
    void rejectsInvalidCapsEvenWhenDisabled(String cap) throws IOException {
        Path file = Files.writeString(directory.resolve("config.yml"),
            "crop-catch-up:\n  enabled: false\n  max-active-ticks: " + cap);
        assertThrows(IllegalArgumentException.class, () -> YamlCropCatchUpSettings.load(file));
    }
}
