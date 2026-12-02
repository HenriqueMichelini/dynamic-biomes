package io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure.PaperCropMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldCropRule;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierRange;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicy;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldSeasonalFactor;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.UnsupportedCropYieldPolicyException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

public final class YamlCropYieldPolicyProvider
    implements CropYieldPolicyProvider {

    private static final String BIOMES_KEY = "biomes";
    private static final String CROPS_KEY = "crops";
    private static final String MULTIPLIER_KEY = "multiplier";
    private static final String MIN_KEY = "min";
    private static final String MAX_KEY = "max";
    private static final String SEASONAL_FACTORS_KEY = "seasonal-factors";

    private final Map<CropKind, CropYieldCropRule> defaultRules;
    private final Map<BiomeId, CropYieldPolicy> policies;

    public YamlCropYieldPolicyProvider(Path policyFile) {
        this(policyFile, biomeId -> {}, seasonId -> {});
    }

    public YamlCropYieldPolicyProvider(
        Path policyFile,
        Consumer<BiomeId> configuredBiome,
        Consumer<SeasonId> configuredSeason
    ) {
        Map<?, ?> root = loadRoot(policyFile);
        this.defaultRules = root.containsKey(CROPS_KEY)
            ? parseRules(
                requiredMap(root, CROPS_KEY, "crop yield policy root.crops"),
                "crop yield policy root.crops",
                configuredSeason
            )
            : Map.of();
        this.policies = parseBiomePolicies(root, defaultRules, configuredBiome, configuredSeason);
    }

    @Override
    public CropYieldPolicy policyFor(BiomeId biomeId) {
        CropYieldPolicy policy = policies.get(biomeId);
        if (policy != null) {
            return policy;
        }
        if (defaultRules.isEmpty()) {
            throw new UnsupportedCropYieldPolicyException(
                "Missing crop yield policy for biome: " + biomeId.value()
            );
        }
        return new CropYieldPolicy(biomeId, defaultRules);
    }

    private static Map<BiomeId, CropYieldPolicy> parseBiomePolicies(
        Map<?, ?> root,
        Map<CropKind, CropYieldCropRule> defaultRules,
        Consumer<BiomeId> configuredBiome,
        Consumer<SeasonId> configuredSeason
    ) {
        Map<BiomeId, CropYieldPolicy> policies = new LinkedHashMap<>();
        boolean wrappedBiomes = root.containsKey(BIOMES_KEY);
        String biomesPath = "crop yield policy root";
        Map<?, ?> biomes = root;
        if (wrappedBiomes) {
            rejectUnknownKeys(root, Set.of(CROPS_KEY, BIOMES_KEY), biomesPath);
            biomesPath += ".biomes";
            biomes = requiredMap(root, BIOMES_KEY, biomesPath);
        }

        for (Map.Entry<?, ?> biomeEntry : biomes.entrySet()) {
            if (!wrappedBiomes && CROPS_KEY.equals(biomeEntry.getKey())) {
                continue;
            }
            String biomeKey = requiredKey(
                biomeEntry.getKey(),
                biomesPath + " biome key"
            );
            BiomeId biomeId = new BiomeId(biomeKey);
            configuredBiome.accept(biomeId);
            String biomePath = biomesPath + "." + biomeId.value();
            Map<?, ?> biomePolicy = requiredMapValue(
                biomeEntry.getValue(),
                biomePath
            );
            rejectUnknownKeys(biomePolicy, Set.of(CROPS_KEY), biomePath);
            Map<?, ?> crops = requiredMap(
                biomePolicy,
                CROPS_KEY,
                biomePath + ".crops"
            );
            Map<CropKind, CropYieldCropRule> rules = new LinkedHashMap<>(defaultRules);
            rules.putAll(parseRules(crops, biomePath + ".crops", configuredSeason));
            policies.put(biomeId, new CropYieldPolicy(biomeId, rules));
        }

        return Map.copyOf(policies);
    }

    private static Map<CropKind, CropYieldCropRule> parseRules(
        Map<?, ?> crops,
        String policyPath,
        Consumer<SeasonId> configuredSeason
    ) {
        Map<CropKind, CropYieldCropRule> rules = new LinkedHashMap<>();

        for (Map.Entry<?, ?> cropEntry : crops.entrySet()) {
            String cropKey = requiredKey(cropEntry.getKey(), policyPath + " crop key");
            CropKind cropKind = CropKind.fromPolicyKey(cropKey)
                .filter(kind -> PaperCropMaterialMapper.harvestProduceFor(kind).isPresent())
                .orElseThrow(() -> new IllegalArgumentException(
                    "Unsupported crop yield policy key in " + policyPath + ": " + cropKey
                ));
            String cropPath = policyPath + "." + cropKind.policyKey();
            Map<?, ?> cropPolicy = requiredMapValue(cropEntry.getValue(), cropPath);
            rejectUnknownKeys(cropPolicy, Set.of(MULTIPLIER_KEY, SEASONAL_FACTORS_KEY), cropPath);
            CropYieldCropRule previous = rules.put(
                cropKind,
                new CropYieldCropRule(
                    parseMultiplierRange(cropPolicy, policyPath, cropKind),
                    parseSeasonalFactors(cropPolicy, policyPath, cropKind, configuredSeason)
                )
            );
            if (previous != null) {
                throw new IllegalArgumentException(
                    "Duplicate crop yield rule for crop kind: " + cropKind.policyKey()
                );
            }
        }

        return Map.copyOf(rules);
    }

    private static CropYieldMultiplierRange parseMultiplierRange(
        Map<?, ?> cropPolicy,
        String policyPath,
        CropKind cropKind
    ) {
        String cropPath = policyPath + "." + cropKind.policyKey();
        Map<?, ?> multiplier = requiredMap(
            cropPolicy,
            MULTIPLIER_KEY,
            cropPath + ".multiplier"
        );
        rejectUnknownKeys(multiplier, Set.of(MIN_KEY, MAX_KEY), cropPath + ".multiplier");
        double minimum = requiredNumber(
            multiplier,
            MIN_KEY,
            cropPath + ".multiplier.min"
        );
        double maximum = requiredNumber(
            multiplier,
            MAX_KEY,
            cropPath + ".multiplier.max"
        );
        return new CropYieldMultiplierRange(minimum, maximum);
    }

    private static Map<SeasonId, CropYieldSeasonalFactor> parseSeasonalFactors(
        Map<?, ?> cropPolicy,
        String policyPath,
        CropKind cropKind,
        Consumer<SeasonId> configuredSeason
    ) {
        if (!cropPolicy.containsKey(SEASONAL_FACTORS_KEY)) {
            return Map.of();
        }

        String cropPath = policyPath + "." + cropKind.policyKey();
        Map<?, ?> seasonalFactors = requiredMap(
            cropPolicy,
            SEASONAL_FACTORS_KEY,
            cropPath + ".seasonal-factors"
        );
        Map<SeasonId, CropYieldSeasonalFactor> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : seasonalFactors.entrySet()) {
            SeasonId seasonId = new SeasonId(
                requiredKey(entry.getKey(), cropPath + ".seasonal-factors key")
            );
            configuredSeason.accept(seasonId);
            double factor = requiredNumberValue(
                entry.getValue(),
                cropPath + ".seasonal-factors." + seasonId.value()
            );
            CropYieldSeasonalFactor previous = result.put(
                seasonId,
                new CropYieldSeasonalFactor(factor)
            );
            if (previous != null) {
                throw new IllegalArgumentException(
                    "Duplicate crop yield seasonal factor for season: " +
                        seasonId.value()
                );
            }
        }
        return result;
    }

    private static Map<?, ?> loadRoot(Path policyFile) {
        LoaderOptions loaderOptions = new LoaderOptions();
        loaderOptions.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));
        try (Reader reader = Files.newBufferedReader(policyFile)) {
            Object loaded = yaml.load(reader);
            return requiredMapValue(loaded, "crop yield policy root");
        } catch (IOException exception) {
            throw new IllegalArgumentException(
                "Unable to read crop yield policy file: " + policyFile,
                exception
            );
        } catch (YAMLException exception) {
            throw new IllegalArgumentException(
                "Invalid crop yield policy YAML file: " + policyFile,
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
            throw new IllegalArgumentException(
                "Missing required " + description
            );
        }
        return requiredMapValue(parent.get(key), description);
    }

    private static Map<?, ?> requiredMapValue(
        Object value,
        String description
    ) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException(
                "Required " + description + " must be a mapping"
            );
        }
        return map;
    }

    private static void rejectUnknownKeys(Map<?, ?> fields, Set<String> supportedKeys, String path) {
        for (Object key : fields.keySet()) {
            if (!(key instanceof String name) || !supportedKeys.contains(name)) {
                throw new IllegalArgumentException("Unknown key in " + path + ": " + key);
            }
        }
    }

    private static String requiredKey(Object key, String description) {
        if (!(key instanceof String stringKey) || stringKey.isBlank()) {
            throw new IllegalArgumentException(
                "Required " + description + " must not be blank"
            );
        }
        return stringKey;
    }

    private static double requiredNumber(
        Map<?, ?> parent,
        String key,
        String description
    ) {
        return requiredNumberValue(parent.get(key), description);
    }

    private static double requiredNumberValue(
        Object value,
        String description
    ) {
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException(
                "Missing required " + description
            );
        }
        return number.doubleValue();
    }
}
