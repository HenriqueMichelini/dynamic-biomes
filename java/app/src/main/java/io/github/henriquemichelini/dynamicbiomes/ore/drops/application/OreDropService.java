package io.github.henriquemichelini.dynamicbiomes.ore.drops.application;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ORE_DROPS;

import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropMultiplierCalculator;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicy;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropQuantityCalculator;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.UnsupportedOreDropConfigurationException;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.domain.OreKind;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.OptionalInt;

public final class OreDropService {

    private final OreOriginQuery originQuery;
    private final BiomeResolver biomeResolver;
    private final OreDropPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final OreDropMultiplierCalculator multiplierCalculator;
    private final OreDropQuantityCalculator quantityCalculator;
    private final Telemetry telemetry;

    public OreDropService(
        OreOriginQuery originQuery,
        BiomeResolver biomeResolver,
        OreDropPolicyProvider policyProvider,
        CurrentSeasonQuery currentSeasonQuery,
        OreDropMultiplierCalculator multiplierCalculator,
        OreDropQuantityCalculator quantityCalculator
    ) {
        this(originQuery, biomeResolver, policyProvider, currentSeasonQuery, multiplierCalculator,
            quantityCalculator, Telemetry.disabled());
    }

    public OreDropService(
        OreOriginQuery originQuery,
        BiomeResolver biomeResolver,
        OreDropPolicyProvider policyProvider,
        CurrentSeasonQuery currentSeasonQuery,
        OreDropMultiplierCalculator multiplierCalculator,
        OreDropQuantityCalculator quantityCalculator,
        Telemetry telemetry
    ) {
        this.originQuery = originQuery;
        this.biomeResolver = biomeResolver;
        this.policyProvider = policyProvider;
        this.currentSeasonQuery = currentSeasonQuery;
        this.multiplierCalculator = multiplierCalculator;
        this.quantityCalculator = quantityCalculator;
        this.telemetry = telemetry;
    }

    public int calculateDrops(
        BlockPosition position,
        OreKind oreKind,
        int vanillaFortuneQuantity
    ) {
        return calculateDrops(position, oreKind, vanillaFortuneQuantity, Integer.MAX_VALUE);
    }

    public int calculateDrops(
        BlockPosition position,
        OreKind oreKind,
        int vanillaFortuneQuantity,
        int maximumQuantity
    ) {
        long started = telemetry.start(ORE_DROPS);
        Outcome outcome = Outcome.FAILED;
        String sample = null;
        try {
            if (!originQuery.originTypeAt(position).isEligibleForBiomeBasedMultiplier()) {
                outcome = Outcome.VANILLA;
                if (telemetry.shouldLog(ORE_DROPS)) {
                    sample = vanillaSample(oreKind, vanillaFortuneQuantity, "player_placed");
                }
                return vanillaFortuneQuantity;
            }

            try {
                BiomeContext biomeContext = biomeResolver.resolve(position);
                OreDropPolicy policy = policyProvider.policyFor(biomeContext.biomeId());
                var multiplierRange = policy.multiplierRangeFor(oreKind);
                double selectedMultiplier = multiplierCalculator.calculate(multiplierRange);
                SeasonId currentSeason = currentSeasonQuery.currentSeason();
                double seasonalFactor = policy.seasonalMultiplierFactorFor(oreKind, currentSeason);
                OptionalInt adjustment = quantityCalculator.calculateWithinCapacity(
                    vanillaFortuneQuantity, selectedMultiplier * seasonalFactor, maximumQuantity
                );
                int result = adjustment.orElse(vanillaFortuneQuantity);
                outcome = adjustment.isEmpty() ? Outcome.VANILLA : quantityOutcome(vanillaFortuneQuantity, result);
                if (telemetry.shouldLog(ORE_DROPS)) {
                    sample = "ore=" + oreKind.value() + " biome=" + biomeContext.biomeId().value()
                        + " season=" + currentSeason.value() + " captured_quantity=" + vanillaFortuneQuantity
                        + " minimum_multiplier=" + multiplierRange.minimum()
                        + " maximum_multiplier=" + multiplierRange.maximum()
                        + " selected_multiplier=" + selectedMultiplier + " seasonal_factor=" + seasonalFactor
                        + " stack_capacity=" + maximumQuantity + " result_quantity=" + result
                        + (adjustment.isEmpty() ? " reason=stack_capacity" : "");
                }
                return result;
            } catch (UnsupportedBiomeException | UnsupportedOreDropConfigurationException unavailable) {
                outcome = Outcome.VANILLA;
                if (telemetry.shouldLog(ORE_DROPS)) {
                    String reason = unavailable instanceof UnsupportedBiomeException ? "unsupported_biome" : "missing_policy";
                    sample = vanillaSample(oreKind, vanillaFortuneQuantity, reason);
                }
                return vanillaFortuneQuantity;
            }
        } finally {
            telemetry.finish(ORE_DROPS, started, outcome);
            if (sample != null) telemetry.logSample(ORE_DROPS, outcome, sample);
        }
    }

    private static Outcome quantityOutcome(int captured, int result) {
        if (result > captured) return Outcome.INCREASED;
        if (result < captured) return Outcome.DECREASED;
        return Outcome.UNCHANGED;
    }

    private static String vanillaSample(OreKind ore, int quantity, String reason) {
        return "ore=" + ore.value() + " captured_quantity=" + quantity
            + " result_quantity=" + quantity + " reason=" + reason;
    }
}
