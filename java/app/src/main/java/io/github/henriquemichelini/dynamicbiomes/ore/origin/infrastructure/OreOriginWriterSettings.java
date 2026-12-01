package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.representer.Representer;

public record OreOriginWriterSettings(int queueCapacity, int batchSize, int retryDelayMillis, int shutdownTimeoutMillis) {
    private static final String SECTION = "ore-origin-writer";
    private static final String CAPACITY = "queue-capacity";
    private static final String BATCH_SIZE = "batch-size";
    private static final String RETRY_DELAY = "retry-delay-ms";
    private static final String SHUTDOWN_TIMEOUT = "shutdown-timeout-ms";
    private static final Set<String> KEYS = Set.of(CAPACITY, BATCH_SIZE, RETRY_DELAY, SHUTDOWN_TIMEOUT);
    static final OreOriginWriterSettings DEFAULTS = new OreOriginWriterSettings(4096, 128, 100, 5000);

    public OreOriginWriterSettings {
        requirePositive(CAPACITY, queueCapacity);
        requirePositive(BATCH_SIZE, batchSize);
        requirePositive(RETRY_DELAY, retryDelayMillis);
        requirePositive(SHUTDOWN_TIMEOUT, shutdownTimeoutMillis);
    }

    public static OreOriginWriterSettings load(Path file) {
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
            if (!(root.get(SECTION) instanceof Map<?, ?> section)) {
                throw new IllegalArgumentException("config.yml " + SECTION + " must be a mapping");
            }
            for (Object key : section.keySet()) {
                if (!(key instanceof String name) || !KEYS.contains(name)) {
                    throw new IllegalArgumentException("Unknown config.yml setting " + SECTION + "." + key);
                }
            }
            return new OreOriginWriterSettings(
                integerSetting(section, CAPACITY, DEFAULTS.queueCapacity()),
                integerSetting(section, BATCH_SIZE, DEFAULTS.batchSize()),
                integerSetting(section, RETRY_DELAY, DEFAULTS.retryDelayMillis()),
                integerSetting(section, SHUTDOWN_TIMEOUT, DEFAULTS.shutdownTimeoutMillis())
            );
        } catch (IOException failure) {
            throw new IllegalStateException("Could not read plugin configuration in " + file, failure);
        } catch (YAMLException failure) {
            throw new IllegalArgumentException("Invalid plugin configuration YAML in " + file, failure);
        }
    }

    private static int integerSetting(Map<?, ?> section, String key, int fallback) {
        if (!section.containsKey(key)) return fallback;
        if (section.get(key) instanceof Integer value) return value;
        throw invalidInteger(key);
    }

    private static void requirePositive(String key, int value) {
        if (value < 1) throw invalidInteger(key);
    }

    private static IllegalArgumentException invalidInteger(String key) {
        return new IllegalArgumentException("config.yml " + SECTION + "." + key + " must be a positive 32-bit integer");
    }
}
