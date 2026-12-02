package io.github.henriquemichelini.dynamicbiomes.ore.drops.application;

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

public final class OreDropService {

    private final OreOriginQuery originQuery;
    private final BiomeResolver biomeResolver;
    private final OreDropPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final OreDropMultiplierCalculator multiplierCalculator;
    private final OreDropQuantityCalculator quantityCalculator;

    public OreDropService(
        OreOriginQuery originQuery,
        BiomeResolver biomeResolver,
        OreDropPolicyProvider policyProvider,
        CurrentSeasonQuery currentSeasonQuery,
        OreDropMultiplierCalculator multiplierCalculator,
        OreDropQuantityCalculator quantityCalculator
    ) {
        this.originQuery = originQuery;
        this.biomeResolver = biomeResolver;
        this.policyProvider = policyProvider;
        this.currentSeasonQuery = currentSeasonQuery;
        this.multiplierCalculator = multiplierCalculator;
        this.quantityCalculator = quantityCalculator;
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
        if (!originQuery.originTypeAt(position).isEligibleForBiomeBasedMultiplier()) {
            return vanillaFortuneQuantity;
        }

        try {
            BiomeContext biomeContext = biomeResolver.resolve(position);
            OreDropPolicy policy = policyProvider.policyFor(biomeContext.biomeId());
            double selectedMultiplier = multiplierCalculator.calculate(
                policy.multiplierRangeFor(oreKind)
            );
            SeasonId currentSeason = currentSeasonQuery.currentSeason();
            double seasonalFactor = policy.seasonalMultiplierFactorFor(
                oreKind,
                currentSeason
            );

            return quantityCalculator.calculateOrVanilla(
                vanillaFortuneQuantity,
                selectedMultiplier * seasonalFactor,
                maximumQuantity
            );
        } catch (
            UnsupportedBiomeException
            | UnsupportedOreDropConfigurationException e
        ) {
            return vanillaFortuneQuantity;
        }
    }
}
