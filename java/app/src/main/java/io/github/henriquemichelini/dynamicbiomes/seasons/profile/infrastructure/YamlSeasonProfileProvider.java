package io.github.henriquemichelini.dynamicbiomes.seasons.profile.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.InvalidSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.MissingSeasonProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

public final class YamlSeasonProfileProvider implements SeasonProfileProvider {
    private final Path profileFile;

    public YamlSeasonProfileProvider(Path profileFile) {
        this.profileFile = profileFile;
    }

    @Override
    public SeasonProfile profileFor(SeasonId seasonId) {
        return load().profileFor(seasonId);
    }

    public SeasonProfileProvider load() {
        Map<?, ?> root = loadRoot();
        rejectUnknownKeys(root, Set.of("profiles"), "");
        Map<?, ?> configuredProfiles = requiredMap(root, "profiles", "season profiles");
        Map<SeasonId, SeasonProfile> profiles = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : configuredProfiles.entrySet()) {
            SeasonId configuredSeasonId = new SeasonId(
                requiredKey(entry.getKey(), "season profile key")
            );
            SeasonProfile previous = profiles.put(
                configuredSeasonId,
                parseProfile(configuredSeasonId, entry.getValue())
            );
            if (previous != null) {
                throw new IllegalArgumentException(
                    "Duplicate season profile: " + configuredSeasonId.value()
                );
            }
        }

        Map<SeasonId, SeasonProfile> snapshot = Map.copyOf(profiles);
        return seasonId -> {
            SeasonProfile profile = snapshot.get(seasonId);
            if (profile == null) {
                throw new MissingSeasonProfileException(seasonId);
            }
            return profile;
        };
    }

    private SeasonProfile parseProfile(SeasonId seasonId, Object profileValue) {
        String profilePath = "profiles." + seasonId.value();
        String climatePath = profilePath + ".climate-adjustment";
        Map<?, ?> profile = requiredMapValue(profileValue, profilePath);
        rejectUnknownKeys(profile, Set.of("climate-adjustment"), profilePath + ".");
        Map<?, ?> climate = requiredMap(profile, "climate-adjustment", climatePath);
        rejectUnknownKeys(climate, Set.of("temperature", "humidity"), climatePath + ".");
        return new SeasonProfile(
            seasonId,
            new SeasonClimateAdjustment(
                adjustment(climate, "temperature", climatePath),
                adjustment(climate, "humidity", climatePath)
            )
        );
    }

    private Map<?, ?> loadRoot() {
        LoaderOptions loaderOptions = new LoaderOptions();
        loaderOptions.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));

        try (Reader reader = Files.newBufferedReader(profileFile)) {
            Object loaded = yaml.load(reader);
            return requiredMapValue(loaded, "season profile root");
        } catch (IOException exception) {
            throw new IllegalArgumentException(
                "Unable to read season profile file: " + profileFile,
                exception
            );
        } catch (YAMLException exception) {
            throw new IllegalArgumentException(
                "Invalid season profile YAML file: " + profileFile,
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

    private static String requiredKey(Object key, String description) {
        if (!(key instanceof String stringKey) || stringKey.isBlank()) {
            throw new IllegalArgumentException("Required " + description + " must not be blank");
        }
        return stringKey;
    }

    private void rejectUnknownKeys(Map<?, ?> fields, Set<String> supportedKeys, String path) {
        for (Object key : fields.keySet()) {
            if (!(key instanceof String name) || !supportedKeys.contains(name)) {
                throw new IllegalArgumentException("Unknown season profile setting: " + path + key
                    + " in " + profileFile);
            }
        }
    }

    private SeasonalAdjustment adjustment(Map<?, ?> climate, String field, String climatePath) {
        String location = climatePath + "." + field + " in " + profileFile;
        if (!climate.containsKey(field)) {
            throw new IllegalArgumentException("Missing required " + location);
        }
        if (!(climate.get(field) instanceof Number number)) {
            throw new IllegalArgumentException(location + " must be numeric");
        }
        try {
            return new SeasonalAdjustment(number.doubleValue());
        } catch (InvalidSeasonProfileException exception) {
            throw new InvalidSeasonProfileException(location + ": " + exception.getMessage(), exception);
        }
    }
}
