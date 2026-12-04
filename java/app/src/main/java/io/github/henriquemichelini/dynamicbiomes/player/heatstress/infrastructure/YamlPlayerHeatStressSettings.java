package io.github.henriquemichelini.dynamicbiomes.player.heatstress.infrastructure;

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

public final class YamlPlayerHeatStressSettings {
    private static final String SECTION = "player-heat-stress";
    private static final String ENABLED = "enabled";

    private YamlPlayerHeatStressSettings() {}

    public static boolean enabled(Path file) {
        if (Files.notExists(file)) return true;
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        DumperOptions dumper = new DumperOptions();
        try (var reader = Files.newBufferedReader(file)) {
            Object document = new Yaml(new SafeConstructor(options), new Representer(dumper), dumper, options).load(reader);
            if (document == null) return true;
            if (!(document instanceof Map<?, ?> root)) {
                throw new IllegalArgumentException("config.yml must contain a mapping");
            }
            if (!root.containsKey(SECTION)) return true;
            if (!(root.get(SECTION) instanceof Map<?, ?> settings)) {
                throw new IllegalArgumentException("config.yml " + SECTION + " must be a mapping");
            }
            for (Object key : settings.keySet()) {
                if (!ENABLED.equals(key)) {
                    throw new IllegalArgumentException("Unknown config.yml setting " + SECTION + "." + key);
                }
            }
            if (!settings.containsKey(ENABLED)) return true;
            if (settings.get(ENABLED) instanceof Boolean enabled) return enabled;
            throw new IllegalArgumentException("config.yml " + SECTION + "." + ENABLED + " must be a boolean");
        } catch (IOException failure) {
            throw new IllegalStateException("Could not read plugin configuration in " + file, failure);
        } catch (YAMLException failure) {
            throw new IllegalArgumentException("Invalid plugin configuration YAML in " + file, failure);
        }
    }
}
