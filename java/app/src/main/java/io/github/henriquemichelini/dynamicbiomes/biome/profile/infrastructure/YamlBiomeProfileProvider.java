package io.github.henriquemichelini.dynamicbiomes.biome.profile.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

public final class YamlBiomeProfileProvider implements BiomeProfileProvider {
    private final Path profileFile;

    public YamlBiomeProfileProvider(Path profileFile) {
        this.profileFile = profileFile;
    }

    @Override
    public BiomeProfile profileFor(BiomeId biomeId) {
        Map<?, ?> profiles = loadProfiles();
        if (!profiles.containsKey(biomeId.value())) {
            return null;
        }
        return readProfile(biomeId, profiles.get(biomeId.value()));
    }

    /** Reads and validates the entire file for reuse without additional file access. */
    public BiomeProfileProvider load() {
        return load(biomeId -> {});
    }

    public BiomeProfileProvider load(Consumer<BiomeId> configuredBiome) {
        Map<BiomeId, BiomeProfile> profiles = new HashMap<>();
        loadProfiles().forEach((key, value) -> {
            if (!(key instanceof String name)) {
                throw new IllegalArgumentException(
                    "Biome profile ID must be a namespaced string in " + profileFile + ": " + key
                );
            }
            try {
                BiomeId biomeId = new BiomeId(name);
                profiles.put(biomeId, readProfile(biomeId, value));
                configuredBiome.accept(biomeId);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                    "Invalid biome profile '" + name + "' in " + profileFile + ": "
                        + exception.getMessage(),
                    exception
                );
            }
        });
        return Map.copyOf(profiles)::get;
    }

    private static BiomeProfile readProfile(BiomeId biomeId, Object value) {
        String profilePath = "profiles." + biomeId.value();
        Map<?, ?> profile = requiredMapValue(value, profilePath);
        rejectUnknownKeys(profile, Set.of("climate", "soil-fertility", "fertility"), profilePath + ".");
        if (profile.containsKey("soil-fertility") && profile.containsKey("fertility")) {
            throw new IllegalArgumentException("Use only one of soil-fertility and fertility in " + profilePath);
        }
        String fertilityKey = profile.containsKey("fertility") ? "fertility" : "soil-fertility";
        Map<?, ?> climate = requiredMap(profile, "climate", profilePath + ".climate");
        rejectUnknownKeys(climate, Set.of("humidity", "temperature"), profilePath + ".climate.");

        return new BiomeProfile(
            biomeId,
            new ClimateProfile(
                new Humidity(requiredNumber(climate, "humidity", biomeId)),
                new Temperature(requiredNumber(climate, "temperature", biomeId))
            ),
            new Fertility(requiredNumber(profile, fertilityKey, biomeId))
        );
    }

    private Map<?, ?> loadProfiles() {
        Map<?, ?> root = loadRoot();
        rejectUnknownKeys(root, Set.of("profiles"), profileFile + ": ");
        return requiredMap(root, "profiles", "biome profiles");
    }

    private Map<?, ?> loadRoot() {
        LoaderOptions loaderOptions = new LoaderOptions();
        loaderOptions.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));

        try (Reader reader = Files.newBufferedReader(profileFile)) {
            Object loaded = yaml.load(reader);
            return requiredMapValue(loaded, "biome profile root");
        } catch (IOException exception) {
            throw new IllegalArgumentException(
                "Unable to read biome profile file: " + profileFile,
                exception
            );
        } catch (YAMLException exception) {
            throw new IllegalArgumentException(
                "Invalid biome profile YAML file: " + profileFile,
                exception
            );
        }
    }

    private static Map<?, ?> requiredMap(
        Map<?, ?> parent,
        String key,
        String description
    ) {
        if (!parent.containsKey(key)) {
            throw new IllegalArgumentException("Missing required " + description);
        }
        return requiredMapValue(parent.get(key), description);
    }

    private static Map<?, ?> requiredMapValue(Object value, String description) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("Required " + description + " must be a mapping");
        }
        return map;
    }

    private static void rejectUnknownKeys(Map<?, ?> fields, Set<String> supportedKeys, String path) {
        for (Object key : fields.keySet()) {
            if (!(key instanceof String name) || !supportedKeys.contains(name)) {
                throw new IllegalArgumentException("Unknown biome profile setting: " + path + key);
            }
        }
    }

    private static double requiredNumber(
        Map<?, ?> profile,
        String field,
        BiomeId biomeId
    ) {
        Object value = profile.get(field);
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException(
                "Missing required " + field + " for biome profile '" + biomeId.value() + "'"
            );
        }
        return number.doubleValue();
    }
}
