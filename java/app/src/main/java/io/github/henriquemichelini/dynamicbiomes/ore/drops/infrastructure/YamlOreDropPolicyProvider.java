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

    private static final String BIOMES_KEY = "biomes";
    private static final String DEFAULTS_KEY = "defaults";
    private static final String ORES_KEY = "ores";
    private static final String SEASONAL_FACTORS_KEY = "seasonal-factors";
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
        Map<?, ?> biomes = root;
        Map<OreKind, OreDropOreRule> defaultRules = Map.of();
        if (root.containsKey(BIOMES_KEY) || root.containsKey(DEFAULTS_KEY)) {
            rejectUnknownKeys(root, "ore drop policy root", BIOMES_KEY, DEFAULTS_KEY);
            biomes = requiredMap(root, BIOMES_KEY, "ore drop policy root.biomes");
            defaultRules = parseDefaultRules(root);
        }

        Map<BiomeId, OreDropPolicy> policies = new LinkedHashMap<>();
        for (Map.Entry<?, ?> policyEntry : biomes.entrySet()) {
            BiomeId configuredBiomeId = new BiomeId(
                requiredKey(policyEntry.getKey(), "biome policy key")
            );
            OreDropPolicy previous = policies.put(
                configuredBiomeId,
                parsePolicy(configuredBiomeId, policyEntry.getValue(), defaultRules, configuredSeason)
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

    private static Map<OreKind, OreDropOreRule> parseDefaultRules(Map<?, ?> root) {
        if (!root.containsKey(DEFAULTS_KEY)) {
            return Map.of();
        }

        String path = "ore drop policy root.defaults";
        Map<?, ?> defaults = requiredMap(root, DEFAULTS_KEY, path);
        rejectUnknownKeys(defaults, path, MULTIPLIER_KEY);
        OreDropOreRule rule = new OreDropOreRule(parseMultiplierRange(defaults, path), Map.of());
        Map<OreKind, OreDropOreRule> rules = new LinkedHashMap<>();
        PaperOreMaterialMapper.supportedOreKinds().forEach(oreKind -> rules.put(oreKind, rule));
        return rules;
    }

    private static OreDropPolicy parsePolicy(
        BiomeId biomeId,
        Object policyValue,
        Map<OreKind, OreDropOreRule> defaultRules,
        Consumer<SeasonId> configuredSeason
    ) {
        String policyDescription = "policy '" + biomeId.value() + "'";
        Map<?, ?> policy = requiredMapValue(policyValue, policyDescription);
        rejectUnknownKeys(policy, policyDescription, ORES_KEY);
        Map<?, ?> ores = policy.isEmpty() && !defaultRules.isEmpty()
            ? Map.of()
            : requiredMap(policy, ORES_KEY, policyDescription + ".ores");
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
            rejectUnknownKeys(oreRule, rulePath,
                MULTIPLIER_KEY, MIN_KEY, MAX_KEY, SEASONAL_FACTORS_KEY, SEASONAL_ADJUSTMENTS_KEY);
            OreDropMultiplierRange multiplierRange = parseMultiplierRange(oreRule, rulePath);
            Map<SeasonId, OreDropSeasonalAdjustment> seasonalAdjustments =
                parseSeasonalAdjustments(oreRule, rulePath, configuredSeason);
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

        defaultRules.forEach(rules::putIfAbsent);
        return new OreDropPolicy(biomeId, rules);
    }

    private static OreDropMultiplierRange parseMultiplierRange(Map<?, ?> oreRule, String rulePath) {
        Map<?, ?> rangeMap = oreRule;
        if (oreRule.containsKey(MULTIPLIER_KEY)) {
            if (oreRule.containsKey(MIN_KEY) || oreRule.containsKey(MAX_KEY)) {
                throw new IllegalArgumentException("Use either flat bounds or multiplier bounds at " + rulePath);
            }
            rulePath += ".multiplier";
            rangeMap = requiredMapValue(oreRule.get(MULTIPLIER_KEY), rulePath);
            rejectUnknownKeys(rangeMap, rulePath, MIN_KEY, MAX_KEY);
        }

        double minimum = requiredNumber(rangeMap.get(MIN_KEY), rulePath + ".min");
        double maximum = requiredNumber(rangeMap.get(MAX_KEY), rulePath + ".max");
        return new OreDropMultiplierRange(minimum, maximum);
    }

    private static Map<SeasonId, OreDropSeasonalAdjustment> parseSeasonalAdjustments(
        Map<?, ?> oreRule,
        String rulePath,
        Consumer<SeasonId> configuredSeason
    ) {
        boolean numericFactors = oreRule.containsKey(SEASONAL_FACTORS_KEY);
        if (numericFactors && oreRule.containsKey(SEASONAL_ADJUSTMENTS_KEY)) {
            throw new IllegalArgumentException("Use only one of seasonal-factors and seasonal-adjustments at " + rulePath);
        }
        if (!numericFactors && oreRule.get(SEASONAL_ADJUSTMENTS_KEY) == null) {
            return Map.of();
        }

        String seasonalKey = numericFactors ? SEASONAL_FACTORS_KEY : SEASONAL_ADJUSTMENTS_KEY;
        String adjustmentsPath = rulePath + "." + seasonalKey;
        Map<?, ?> adjustments = requiredMap(oreRule, seasonalKey, adjustmentsPath);
        Map<SeasonId, OreDropSeasonalAdjustment> result = new LinkedHashMap<>();

        for (Map.Entry<?, ?> adjustmentEntry : adjustments.entrySet()) {
            SeasonId seasonId = new SeasonId(
                requiredKey(adjustmentEntry.getKey(), adjustmentsPath + " key")
            );
            configuredSeason.accept(seasonId);
            String seasonPath = adjustmentsPath + "." + seasonId.value();
            Object value = adjustmentEntry.getValue();
            double factor;
            if (numericFactors) {
                factor = requiredNumber(value, seasonPath);
            } else {
                Map<?, ?> adjustment = requiredMapValue(value, seasonPath);
                rejectUnknownKeys(adjustment, seasonPath, MULTIPLIER_FACTOR_KEY);
                factor = requiredNumber(adjustment.get(MULTIPLIER_FACTOR_KEY), seasonPath + ".multiplier-factor");
            }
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

    private static double requiredNumber(Object value, String path) {
        if (!(value instanceof Number number)) {
            throw new IllegalArgumentException("Expected a number at " + path);
        }
        return number.doubleValue();
    }
}
