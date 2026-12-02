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
    private final Map<SeasonId, SeasonProfile> profiles;

    public YamlSeasonProfileProvider(Path profileFile) {
        Map<?, ?> root = loadRoot(profileFile);
        rejectUnknownKeys(root, Set.of("profiles"), "", profileFile);
        Map<?, ?> configuredProfiles = requiredMap(root, "profiles", "season profiles");
        Map<SeasonId, SeasonProfile> profiles = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : configuredProfiles.entrySet()) {
            SeasonId configuredSeasonId = new SeasonId(
                requiredKey(entry.getKey(), "season profile key")
            );
            SeasonProfile previous = profiles.put(
                configuredSeasonId,
                parseProfile(configuredSeasonId, entry.getValue(), profileFile)
            );
            if (previous != null) {
                throw new IllegalArgumentException(
                    "Duplicate season profile: " + configuredSeasonId.value()
                );
            }
        }

        this.profiles = Map.copyOf(profiles);
    }

    @Override
    public SeasonProfile profileFor(SeasonId seasonId) {
        SeasonProfile profile = profiles.get(seasonId);
        if (profile == null) {
            throw new MissingSeasonProfileException(seasonId);
        }
        return profile;
    }

    private static SeasonProfile parseProfile(SeasonId seasonId, Object profileValue, Path profileFile) {
        String profilePath = "profiles." + seasonId.value();
        String climatePath = profilePath + ".climate-adjustment";
        Map<?, ?> profile = requiredMapValue(profileValue, profilePath);
        rejectUnknownKeys(profile, Set.of("climate-adjustment"), profilePath + ".", profileFile);
        Map<?, ?> climate = requiredMap(profile, "climate-adjustment", climatePath);
        rejectUnknownKeys(climate, Set.of("temperature", "humidity"), climatePath + ".", profileFile);
        return new SeasonProfile(
            seasonId,
            new SeasonClimateAdjustment(
                adjustment(climate, "temperature", climatePath, profileFile),
                adjustment(climate, "humidity", climatePath, profileFile)
            )
        );
    }

    private static Map<?, ?> loadRoot(Path profileFile) {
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

    private static void rejectUnknownKeys(
        Map<?, ?> fields,
        Set<String> supportedKeys,
        String path,
        Path profileFile
    ) {
        for (Object key : fields.keySet()) {
            if (!(key instanceof String name) || !supportedKeys.contains(name)) {
                throw new IllegalArgumentException("Unknown season profile setting: " + path + key
                    + " in " + profileFile);
            }
        }
    }

    private static SeasonalAdjustment adjustment(
        Map<?, ?> climate,
        String field,
        String climatePath,
        Path profileFile
    ) {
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
