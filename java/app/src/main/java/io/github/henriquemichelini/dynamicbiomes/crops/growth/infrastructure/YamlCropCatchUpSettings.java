package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.representer.Representer;

public record YamlCropCatchUpSettings(boolean enabled, int maxActiveTicks) {
    private static final String SECTION = "crop-catch-up";
    private static final String ENABLED = "enabled";
    private static final String CAP = "max-active-ticks";
    private static final int DEFAULT_CAP = 24_000;
    private static final int MAX_CAP = 120_000;
    private static final YamlCropCatchUpSettings DEFAULTS = new YamlCropCatchUpSettings(false, DEFAULT_CAP);

    public static YamlCropCatchUpSettings load(Path file) {
        if (Files.notExists(file)) return DEFAULTS;
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        DumperOptions dumper = new DumperOptions();
        try (var reader = Files.newBufferedReader(file)) {
            Object document = new Yaml(new SafeConstructor(options), new Representer(dumper), dumper, options).load(reader);
            if (document == null) return DEFAULTS;
            if (!(document instanceof Map<?, ?> root)) {
                throw new IllegalArgumentException("config.yml must contain a mapping");
            }
            if (!root.containsKey(SECTION)) return DEFAULTS;
            if (!(root.get(SECTION) instanceof Map<?, ?> settings)) {
                throw new IllegalArgumentException("config.yml " + SECTION + " must be a mapping");
            }
            for (Object key : settings.keySet()) {
                if (!ENABLED.equals(key) && !CAP.equals(key)) {
                    throw new IllegalArgumentException("Unknown config.yml setting " + SECTION + "." + key);
                }
            }
            Object enabled = settings.containsKey(ENABLED) ? settings.get(ENABLED) : DEFAULTS.enabled();
            if (!(enabled instanceof Boolean flag)) {
                throw new IllegalArgumentException("config.yml " + SECTION + "." + ENABLED + " must be a boolean");
            }

            Object cap = settings.containsKey(CAP) ? settings.get(CAP) : DEFAULT_CAP;
            if (!(cap instanceof Integer ticks) || ticks < 1 || ticks > MAX_CAP) {
                throw new IllegalArgumentException(
                    "config.yml " + SECTION + "." + CAP + " must be a whole number between 1 and " + MAX_CAP
                );
            }
            return new YamlCropCatchUpSettings(flag, ticks);
        } catch (IOException failure) {
            throw new IllegalStateException("Could not read plugin configuration in " + file, failure);
        } catch (YAMLException failure) {
            throw new IllegalArgumentException("Invalid plugin configuration YAML in " + file, failure);
        }
    }
}
