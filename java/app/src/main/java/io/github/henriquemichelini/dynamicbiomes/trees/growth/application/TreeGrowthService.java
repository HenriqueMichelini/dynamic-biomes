package io.github.henriquemichelini.dynamicbiomes.trees.growth.application;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.TREE_GROWTH;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.domain.TreeGrowthDecision;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.domain.TreeGrowthPolicy;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.domain.TreeGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.trees.growth.domain.UnsupportedTreeGrowthPolicyException;
import lombok.NonNull;

public final class TreeGrowthService {
    private final BiomeResolver biomeResolver;
    private final TreeGrowthPolicyProvider policyProvider;
    private final CurrentSeasonQuery currentSeasonQuery;
    private final Telemetry telemetry;

    public TreeGrowthService(
        @NonNull BiomeResolver biomeResolver,
        @NonNull TreeGrowthPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery
    ) {
        this(biomeResolver, policyProvider, currentSeasonQuery, Telemetry.disabled());
    }

    public TreeGrowthService(
        @NonNull BiomeResolver biomeResolver,
        @NonNull TreeGrowthPolicyProvider policyProvider,
        @NonNull CurrentSeasonQuery currentSeasonQuery,
        @NonNull Telemetry telemetry
    ) {
        this.biomeResolver = biomeResolver;
        this.policyProvider = policyProvider;
        this.currentSeasonQuery = currentSeasonQuery;
        this.telemetry = telemetry;
    }

    public TreeGrowthDecision decideNaturalGrowth(@NonNull BlockPosition position) {
        long started = telemetry.start(TREE_GROWTH);
        Outcome outcome = Outcome.FAILED;
        String sample = null;
        try {
            TreeGrowthPolicy policy;
            BiomeId biome;
            try {
                biome = biomeResolver.resolve(position).biomeId();
                policy = policyProvider.policyFor(biome);
            } catch (UnsupportedBiomeException | UnsupportedTreeGrowthPolicyException unavailable) {
                outcome = Outcome.VANILLA;
                if (telemetry.shouldLog(TREE_GROWTH)) {
                    String reason = unavailable instanceof UnsupportedBiomeException ? "unsupported_biome" : "missing_policy";
                    sample = "reason=" + reason + " decision=ALLOW_GROWTH";
                }
                return TreeGrowthDecision.ALLOW_GROWTH;
            }

            SeasonId season = currentSeasonQuery.currentSeason();
            TreeGrowthDecision decision;
            if (telemetry.shouldLog(TREE_GROWTH)) {
                var assessment = policy.assess(season);
                decision = assessment.decision();
                sample = "biome=" + biome.value() + " season=" + season.value()
                    + " base_chance=" + assessment.baseChance().value()
                    + " seasonal_factor=" + assessment.seasonalFactor()
                    + " effective_chance=" + assessment.effectiveChance().value() + " decision=" + decision;
            } else {
                decision = policy.decide(season);
            }
            outcome = decision == TreeGrowthDecision.CANCEL_GROWTH ? Outcome.CANCELLED : Outcome.UNCHANGED;
            return decision;
        } finally {
            telemetry.finish(TREE_GROWTH, started, outcome);
            if (sample != null) telemetry.logSample(TREE_GROWTH, outcome, sample);
        }
    }
}
