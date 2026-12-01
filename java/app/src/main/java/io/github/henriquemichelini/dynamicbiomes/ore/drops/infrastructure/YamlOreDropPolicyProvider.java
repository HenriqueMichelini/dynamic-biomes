package io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropMultiplierRange;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropOreRule;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicy;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropSeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.UnsupportedOreDropConfigurationException;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.domain.OreKind;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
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

public final class YamlOreDropPolicyProvider implements OreDropPolicyProvider {

    private static final String MULTIPLIER_KEY = "multiplier";
    private static final String MIN_KEY = "min";
    private static final String MAX_KEY = "max";
    private static final String SEASONAL_ADJUSTMENTS_KEY = "seasonal-adjustments";
    private static final String MULTIPLIER_FACTOR_KEY = "multiplier-factor";

    private final Path policyFile;

    public YamlOreDropPolicyProvider(Path policyFile) {
        this.policyFile = policyFile;
    }

    @Override
    public OreDropPolicy policyFor(BiomeId biomeId) {
        return load().policyFor(biomeId);
    }

    public OreDropPolicyProvider load() {
        return load(biomeId -> {}, seasonId -> {});
    }

    public OreDropPolicyProvider load(Consumer<BiomeId> configuredBiome, Consumer<SeasonId> configuredSeason) {
        Map<?, ?> root = loadRoot();
        Map<BiomeId, OreDropPolicy> policies = new LinkedHashMap<>();

        for (Map.Entry<?, ?> policyEntry : root.entrySet()) {
            BiomeId configuredBiomeId = new BiomeId(
                requiredKey(policyEntry.getKey(), "biome policy key")
            );
            OreDropPolicy previous = policies.put(
                configuredBiomeId,
                parsePolicy(configuredBiomeId, policyEntry.getValue(), configuredSeason)
            );
            configuredBiome.accept(configuredBiomeId);
            if (previous != null) {
                throw new IllegalArgumentException(
                    "Duplicate ore drop policy for biome: " +
                        configuredBiomeId.value()
                );
            }
        }

        Map<BiomeId, OreDropPolicy> snapshot = Map.copyOf(policies);
        return biomeId -> policyFrom(snapshot, biomeId);
    }

    private static OreDropPolicy policyFrom(
        Map<BiomeId, OreDropPolicy> policies,
        BiomeId biomeId
    ) {
        OreDropPolicy policy = policies.get(biomeId);
        if (policy == null) {
            throw new UnsupportedOreDropConfigurationException(
                "Missing ore drop policy for biome: " + biomeId.value()
            );
        }
        return policy;
    }

    private static OreDropPolicy parsePolicy(
        BiomeId biomeId,
        Object policyValue,
        Consumer<SeasonId> configuredSeason
    ) {
        String policyDescription = "policy '" + biomeId.value() + "'";
        Map<?, ?> policy = requiredMapValue(policyValue, policyDescription);
        rejectUnknownKeys(policy, policyDescription, "ores");
        Map<?, ?> ores = requiredMap(
            policy,
            "ores",
            policyDescription + ".ores"
        );
        Map<OreKind, OreDropOreRule> rules = new LinkedHashMap<>();

        for (Map.Entry<?, ?> oreEntry : ores.entrySet()) {
            OreKind oreKind = new OreKind(
                requiredKey(oreEntry.getKey(), "ore kind key")
            );
            String rulePath = policyDescription + ".ores." + oreKind.value();
            if (!PaperOreMaterialMapper.supportsOreKind(oreKind)) {
                throw new IllegalArgumentException("Unsupported ore material at " + rulePath);
            }
            Map<?, ?> oreRule = requiredMapValue(
                oreEntry.getValue(),
                rulePath
            );
            rejectUnknownKeys(oreRule, rulePath, MULTIPLIER_KEY, MIN_KEY, MAX_KEY, SEASONAL_ADJUSTMENTS_KEY);
            OreDropMultiplierRange multiplierRange = parseMultiplierRange(
                oreRule,
                biomeId,
                oreKind
            );
            Map<SeasonId, OreDropSeasonalAdjustment> seasonalAdjustments =
                parseSeasonalAdjustments(oreRule, biomeId, oreKind, configuredSeason);
            OreDropOreRule previous = rules.put(
                oreKind,
                new OreDropOreRule(multiplierRange, seasonalAdjustments)
            );
            if (previous != null) {
                throw new IllegalArgumentException(
                    "Duplicate ore drop rule for ore kind: " + oreKind.value()
                );
            }
        }

        return new OreDropPolicy(biomeId, rules);
    }

    private static OreDropMultiplierRange parseMultiplierRange(
        Map<?, ?> oreRule,
        BiomeId biomeId,
        OreKind oreKind
    ) {
        String rulePath = "policy '" + biomeId.value() + "'.ores." + oreKind.value();
        Map<?, ?> rangeMap = oreRule;
        if (oreRule.containsKey(MULTIPLIER_KEY)) {
            if (oreRule.containsKey(MIN_KEY) || oreRule.containsKey(MAX_KEY)) {
                throw new IllegalArgumentException("Use either flat bounds or multiplier bounds at " + rulePath);
            }
            String multiplierPath = rulePath + ".multiplier";
            rangeMap = requiredMapValue(oreRule.get(MULTIPLIER_KEY), multiplierPath);
            rejectUnknownKeys(rangeMap, multiplierPath, MIN_KEY, MAX_KEY);
        }

        double minimum = requiredNumber(rangeMap, MIN_KEY, biomeId, oreKind);
        double maximum = requiredNumber(rangeMap, MAX_KEY, biomeId, oreKind);
        return new OreDropMultiplierRange(minimum, maximum);
    }

    private static Map<SeasonId, OreDropSeasonalAdjustment> parseSeasonalAdjustments(
        Map<?, ?> oreRule,
        BiomeId biomeId,
        OreKind oreKind,
        Consumer<SeasonId> configuredSeason
    ) {
        Object adjustmentsValue = oreRule.get(SEASONAL_ADJUSTMENTS_KEY);
        if (adjustmentsValue == null) {
            return Map.of();
        }

        String adjustmentsPath = "policy '" + biomeId.value() + "'.ores." +
            oreKind.value() + "." + SEASONAL_ADJUSTMENTS_KEY;
        Map<?, ?> adjustments = requiredMapValue(adjustmentsValue, adjustmentsPath);
        Map<SeasonId, OreDropSeasonalAdjustment> result = new LinkedHashMap<>();

        for (Map.Entry<?, ?> adjustmentEntry : adjustments.entrySet()) {
            SeasonId seasonId = new SeasonId(
                requiredKey(adjustmentEntry.getKey(), adjustmentsPath + " key")
            );
            configuredSeason.accept(seasonId);
            Map<?, ?> adjustment = requiredMapValue(
                adjustmentEntry.getValue(),
                adjustmentsPath + "." + seasonId.value()
            );
            rejectUnknownKeys(adjustment, adjustmentsPath + "." + seasonId.value(), MULTIPLIER_FACTOR_KEY);
            double factor = requiredMultiplierFactor(
                adjustment,
                biomeId,
                oreKind,
                seasonId
            );
            OreDropSeasonalAdjustment previous = result.put(
                seasonId,
                new OreDropSeasonalAdjustment(factor)
            );
            if (previous != null) {
                throw new IllegalArgumentException(
                    "Duplicate seasonal adjustment for season: " + seasonId.value()
                );
            }
        }

        return result;
    }

    private static double requiredMultiplierFactor(
        Map<?, ?> adjustment,
        BiomeId biomeId,
        OreKind oreKind,
        SeasonId seasonId
    ) {
        Object value = adjustment.get(MULTIPLIER_FACTOR_KEY);
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException(
                "Missing required multiplier-factor for policy '" +
                    biomeId.value() +
                    "'.ores." +
                    oreKind.value() +
                    ".seasonal-adjustments." +
                    seasonId.value()
            );
        }
        return number.doubleValue();
    }

    private Map<?, ?> loadRoot() {
        LoaderOptions loaderOptions = new LoaderOptions();
        loaderOptions.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(loaderOptions));
        try (Reader reader = Files.newBufferedReader(policyFile)) {
            Object loaded = yaml.load(reader);
            return requiredMapValue(loaded, "ore drop policy root");
        } catch (IOException exception) {
            throw new IllegalArgumentException(
                "Unable to read ore drop policy file: " + policyFile,
                exception
            );
        } catch (YAMLException exception) {
            throw new IllegalArgumentException(
                "Invalid ore drop policy YAML file: " + policyFile,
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

    private static void rejectUnknownKeys(Map<?, ?> fields, String location, String... knownKeys) {
        Set<String> known = Set.of(knownKeys);
        for (Object key : fields.keySet()) {
            if (!(key instanceof String name) || !known.contains(name)) {
                throw new IllegalArgumentException("Unknown field '" + key + "' at " + location);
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
        Map<?, ?> range,
        String bound,
        BiomeId biomeId,
        OreKind oreKind
    ) {
        Object value = range.get(bound);
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException(
                "Missing required " +
                    bound +
                    " for policy '" +
                    biomeId.value() +
                    "'.ores." +
                    oreKind.value()
            );
        }
        return number.doubleValue();
    }
}
