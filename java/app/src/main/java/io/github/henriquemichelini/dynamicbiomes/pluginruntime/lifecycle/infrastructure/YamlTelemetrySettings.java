package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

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

record YamlTelemetrySettings(boolean enabled, boolean calculationLogs) {
    private static final YamlTelemetrySettings DEFAULTS = new YamlTelemetrySettings(true, false);
    private static final String SECTION = "telemetry";
    private static final String ENABLED = "enabled";
    private static final String CALCULATION_LOGS = "calculation-logs";

    static YamlTelemetrySettings load(Path file) {
        if (Files.notExists(file)) return DEFAULTS;
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        DumperOptions dumper = new DumperOptions();
        try (var reader = Files.newBufferedReader(file)) {
            Object document = new Yaml(new SafeConstructor(options), new Representer(dumper), dumper, options)
                .load(reader);
            if (document == null) return DEFAULTS;
            if (!(document instanceof Map<?, ?> root)) {
                throw new IllegalArgumentException("config.yml must contain a mapping");
            }
            if (!root.containsKey(SECTION)) return DEFAULTS;
            if (!(root.get(SECTION) instanceof Map<?, ?> settings)) {
                throw new IllegalArgumentException("config.yml telemetry must be a mapping");
            }
            for (Object key : settings.keySet()) {
                if (!ENABLED.equals(key) && !CALCULATION_LOGS.equals(key)) {
                    throw new IllegalArgumentException("Unknown config.yml setting telemetry." + key);
                }
            }
            return new YamlTelemetrySettings(
                readBoolean(settings, ENABLED, DEFAULTS.enabled()),
                readBoolean(settings, CALCULATION_LOGS, DEFAULTS.calculationLogs())
            );
        } catch (IOException failure) {
            throw new IllegalStateException("Could not read plugin configuration in " + file, failure);
        } catch (YAMLException failure) {
            throw new IllegalArgumentException("Invalid plugin configuration YAML in " + file, failure);
        }
    }

    private static boolean readBoolean(Map<?, ?> settings, String key, boolean defaultValue) {
        if (!settings.containsKey(key)) return defaultValue;
        if (settings.get(key) instanceof Boolean value) return value;
        throw new IllegalArgumentException("config.yml telemetry." + key + " must be a boolean");
    }
}
