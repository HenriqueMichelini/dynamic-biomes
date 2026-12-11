package io.github.henriquemichelini.dynamicbiomes.crops.growth.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeClimateQuery;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.UnsupportedCropGrowthPolicyException;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthChance;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicy;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthChanceVariationSource;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthDecision;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthSeasonalFactor;
import io.github.henriquemichelini.dynamicbiomes.seasons.cycle.domain.CurrentSeasonQuery;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropEnvironmentalStateComposer;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceQuery;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceService;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropEnvironmentalState;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfile;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.NormalizedEnvironmentalValue;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.UnsupportedCropPerformanceProfileException;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class CropGrowthServiceTest {
    private static final BlockPosition POSITION = new BlockPosition(
        new WorldReference(
            UUID.fromString("fdab89dd-8aac-4be0-9c26-8752ae6ce85e")
        ),
        10,
        64,
        -20
    );
    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private static final BiomeContext FOREST_CONTEXT = new BiomeContext(
        FOREST,
        new BiomeProfile(
            FOREST,
            new ClimateProfile(new Humidity(0.4), new Temperature(0.8)),
            new Fertility(0.7)
        )
    );
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");
    private static final SeasonId SUMMER = new SeasonId("minecraft:summer");
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");

    @Test
    void observesCancellationAndCatchUpChanceWithoutAnotherGrowthRoll() {
        Telemetry telemetry = new Telemetry(System::nanoTime, Logger.getAnonymousLogger());
        telemetry.configure(true, false);
        AtomicInteger draws = new AtomicInteger();
        CropGrowthService service = new CropGrowthService(
            position -> FOREST_CONTEXT,
            new RecordingPolicyProvider(policy(0.5, () -> {
                draws.incrementAndGet();
                return 0.6;
            })),
            () -> SPRING,
            neutralPerformanceQuery(),
            telemetry
        );

        assertEquals(0, service.naturalGrowthStages(POSITION, CropKind.WHEAT, 3));
        var fallbackOutcome = new AtomicReference<Outcome>();
        telemetry.beginBatch();
        try {
            assertEquals(0.5, service.catchUpAdvanceChance(Optional.of(FOREST_CONTEXT), CropKind.WHEAT, SPRING));
            assertEquals(1.0, service.catchUpAdvanceChance(Optional.empty(), CropKind.WHEAT, SPRING,
                fallbackOutcome::set));
        } finally {
            telemetry.endBatch();
        }

        assertEquals(1, draws.get());
        assertEquals(Outcome.VANILLA, fallbackOutcome.get());
        var measurements = telemetry.snapshot().measurements();
        var growth = measurements.stream().filter(value -> value.operation() == Operation.CROP_GROWTH)
            .findFirst().orElseThrow();
        assertEquals(Map.of(Outcome.CANCELLED, 1L), growth.outcomes());
        var catchUp = measurements.stream().filter(value -> value.operation() == Operation.CROP_CATCH_UP_CHANCE)
            .findFirst().orElseThrow();
        assertEquals(2, catchUp.total());
        assertEquals(1L, catchUp.outcomes().get(Outcome.OBSERVED));
        assertEquals(1L, catchUp.outcomes().get(Outcome.VANILLA));
        assertEquals(0, catchUp.timingSamples());
    }

    @Test
    void allowsGrowthForFullConfiguredChance() {
        RecordingBiomeClimateQuery biomeClimate = new RecordingBiomeClimateQuery(FOREST_CONTEXT);
        RecordingPolicyProvider policyProvider = new RecordingPolicyProvider(
            policy(1.0, () -> {
                throw new AssertionError("Variation is unnecessary at full chance");
            })
        );
        RecordingCurrentSeasonQuery currentSeasonQuery =
            new RecordingCurrentSeasonQuery(SPRING);

        CropGrowthDecision decision = new CropGrowthService(
            biomeClimate,
            policyProvider,
            currentSeasonQuery,
            neutralPerformanceQuery()
        ).decideNaturalGrowth(POSITION, CropKind.WHEAT);

        assertEquals(CropGrowthDecision.ALLOW_GROWTH, decision);
        assertEquals(POSITION, biomeClimate.requestedPosition);
        assertEquals(FOREST, policyProvider.requestedBiomeId);
        assertEquals(CropKind.WHEAT, policyProvider.requestedCropKind);
        assertEquals(1, currentSeasonQuery.queryCount);
    }

    @Test
    void passesRequestedCropKindToPolicyProvider() {
        RecordingPolicyProvider policyProvider = new RecordingPolicyProvider(
            policy(1.0, () -> {
                throw new AssertionError("Variation is unnecessary at full chance");
            })
        );
        CropGrowthService service = new CropGrowthService(
            position -> FOREST_CONTEXT,
            policyProvider,
            new RecordingCurrentSeasonQuery(SPRING),
            neutralPerformanceQuery()
        );

        assertEquals(
            CropGrowthDecision.ALLOW_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.CARROTS)
        );
        assertEquals(FOREST, policyProvider.requestedBiomeId);
        assertEquals(CropKind.CARROTS, policyProvider.requestedCropKind);
    }

    @Test
    void cancelsGrowthForZeroConfiguredChance() {
        CropGrowthService service = serviceWith(
            policy(0.0, () -> {
                throw new AssertionError("Variation is unnecessary at zero chance");
            })
        );

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void allowsGrowthWhenVariationIsLowerThanIntermediateChance() {
        CropGrowthService service = serviceWith(policy(0.5, () -> 0.49));

        assertEquals(
            CropGrowthDecision.ALLOW_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void cancelsGrowthWhenVariationIsEqualToIntermediateChance() {
        CropGrowthService service = serviceWith(policy(0.5, () -> 0.5));

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void cancelsGrowthWhenVariationIsGreaterThanIntermediateChance() {
        CropGrowthService service = serviceWith(policy(0.5, () -> 0.51));

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void cancelsGrowthWithZeroSeasonalFactor() {
        CropGrowthService service = serviceWith(
            policy(
                0.5,
                Map.of(SPRING, new CropGrowthSeasonalFactor(0.0)),
                () -> 0.01
            ),
            SPRING
        );

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void allowsGrowthWithCappedSeasonalFactor() {
        CropGrowthService service = serviceWith(
            policy(
                0.5,
                Map.of(SUMMER, new CropGrowthSeasonalFactor(2.0)),
                () -> 1.0
            ),
            SUMMER
        );

        assertEquals(
            CropGrowthDecision.ALLOW_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void usesBaseChanceWhenCurrentSeasonHasNoFactor() {
        CropGrowthService service = serviceWith(
            policy(
                0.5,
                Map.of(SUMMER, new CropGrowthSeasonalFactor(2.0)),
                () -> 0.5
            ),
            WINTER
        );

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void neutralCropPerformancePreservesCurrentDynamicBiomesGrowthBehavior() {
        CropGrowthService service = serviceWith(policy(0.5, () -> 0.5));

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void multipliesEffectiveGrowthChanceByCropPerformanceChanceFactor() {
        RecordingPerformanceQuery performanceQuery = new RecordingPerformanceQuery(
            0.5
        );
        CropGrowthService service = serviceWith(
            policy(0.8, () -> 0.4),
            SPRING,
            performanceQuery
        );

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
        assertEquals(FOREST_CONTEXT, performanceQuery.requestedBiome);
        assertEquals(SPRING, performanceQuery.requestedSeason);
        assertEquals(CropKind.WHEAT, performanceQuery.requestedCropKind);
    }

    @Test
    void cancelsBooleanDecisionWhenTheSpeedFactorAllowsNoStage() {
        CropGrowthService service = serviceWith(
            policy(1.0, () -> { throw new AssertionError("Neither gate needs a roll"); }),
            SPRING,
            (biome, season, cropKind) -> new CropPerformanceResult(OptionalDouble.empty(), 0.0, 1.0, 1.0)
        );

        assertEquals(CropGrowthDecision.CANCEL_GROWTH, service.decideNaturalGrowth(POSITION, CropKind.WHEAT));
        assertEquals(0, service.naturalGrowthStages(POSITION, CropKind.WHEAT, 2));
    }

    @Test
    void configuredCropPerformanceAdvancesAtMostOneStageAndUsesOneEnvironmentalRead() {
        AtomicInteger biomeReads = new AtomicInteger();
        BiomeClimateQuery resolver = position -> {
            biomeReads.incrementAndGet();
            return FOREST_CONTEXT;
        };
        RecordingCurrentSeasonQuery seasons = new RecordingCurrentSeasonQuery(SPRING);
        NormalizedEnvironmentalValue neutral = new NormalizedEnvironmentalValue(0.5);
        CropPerformanceService performanceService = new CropPerformanceService(
            season -> new SeasonProfile(
                season,
                new SeasonClimateAdjustment(new SeasonalAdjustment(0.0), new SeasonalAdjustment(0.0))
            ),
            new CropEnvironmentalStateComposer(),
            kind -> new CropPerformanceProfile(
                kind, neutral, neutral, new NormalizedEnvironmentalValue(0.4),
                new NormalizedEnvironmentalValue(0.8), neutral, new NormalizedEnvironmentalValue(0.7)
            ),
            new CropPerformanceCalculator()
        );
        CropGrowthService service = new CropGrowthService(
            resolver,
            (biomeId, crop) -> policy(1.0, () -> { throw new AssertionError("Perfect match needs no roll"); }),
            seasons,
            performanceService::performanceFor
        );

        assertEquals(1, service.naturalGrowthStages(POSITION, CropKind.WHEAT, 7));
        assertEquals(1, biomeReads.get());
        assertEquals(1, seasons.queryCount);
    }

    @Test
    void capsSeasonAdjustedGrowthChanceBeforeApplyingPerformance() {
        CropGrowthService service = serviceWith(
            policy(
                0.8,
                Map.of(SPRING, new CropGrowthSeasonalFactor(2.0)),
                () -> 0.65
            ),
            SPRING,
            new RecordingPerformanceQuery(0.5)
        );

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void missingCropPerformanceProfilePreservesCurrentDynamicBiomesGrowthBehavior() {
        CropGrowthService service = serviceWith(
            policy(0.5, () -> 0.5),
            SPRING,
            missingPerformanceProfileQuery()
        );

        assertEquals(
            CropGrowthDecision.CANCEL_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void allowsGrowthForUnsupportedBiomeToPreserveVanillaBehavior() {
        RecordingCurrentSeasonQuery currentSeasonQuery =
            new RecordingCurrentSeasonQuery(SPRING);
        RecordingPerformanceQuery performanceQuery = new RecordingPerformanceQuery(
            0.5
        );
        CropGrowthService service = new CropGrowthService(
            position -> {
                throw new UnsupportedBiomeException(
                    "Missing static biome profile for resolved biome: minecraft:ocean"
                );
            },
            (biomeId, cropKind) -> {
                throw new AssertionError("Policy lookup should not run for unsupported biome");
            },
            currentSeasonQuery,
            performanceQuery
        );

        assertEquals(
            CropGrowthDecision.ALLOW_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
        assertEquals(0, currentSeasonQuery.queryCount);
        assertEquals(0, performanceQuery.queryCount);
    }

    @Test
    void allowsGrowthForMissingWheatPolicyToPreserveVanillaBehavior() {
        RecordingCurrentSeasonQuery currentSeasonQuery =
            new RecordingCurrentSeasonQuery(SPRING);
        RecordingPerformanceQuery performanceQuery = new RecordingPerformanceQuery(
            0.5
        );
        CropGrowthService service = new CropGrowthService(
            position -> FOREST_CONTEXT,
            (biomeId, cropKind) -> {
                throw new UnsupportedCropGrowthPolicyException(
                    "Missing wheat growth policy for biome: " + biomeId.value()
                );
            },
            currentSeasonQuery,
            performanceQuery
        );

        assertEquals(
            CropGrowthDecision.ALLOW_GROWTH,
            service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
        assertEquals(0, currentSeasonQuery.queryCount);
        assertEquals(0, performanceQuery.queryCount);
    }

    @Test
    void propagatesBiomeClimateQueryFailure() {
        CropGrowthService service = new CropGrowthService(
            position -> {
                throw new IllegalStateException("Resolver failure");
            },
            (biomeId, cropKind) -> {
                throw new AssertionError("Policy lookup should not run when resolver fails");
            },
            new RecordingCurrentSeasonQuery(SPRING),
            neutralPerformanceQuery()
        );

        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );

        assertEquals("Resolver failure", exception.getMessage());
    }

    @Test
    void propagatesPolicyProviderFailure() {
        CropGrowthService service = new CropGrowthService(
            position -> FOREST_CONTEXT,
            (biomeId, cropKind) -> {
                throw new IllegalStateException("Provider failure");
            },
            new RecordingCurrentSeasonQuery(SPRING),
            neutralPerformanceQuery()
        );

        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );

        assertEquals("Provider failure", exception.getMessage());
    }

    @Test
    void propagatesPolicyDecisionFailure() {
        CropGrowthService service = serviceWith(policy(0.5, () -> Double.NaN));

        assertThrows(
            IllegalArgumentException.class,
            () -> service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );
    }

    @Test
    void propagatesCurrentSeasonQueryFailure() {
        CropGrowthService service = new CropGrowthService(
            position -> FOREST_CONTEXT,
            (biomeId, cropKind) -> policy(0.5, () -> 0.0),
            () -> {
                throw new IllegalStateException("Season query failure");
            },
            neutralPerformanceQuery()
        );

        IllegalStateException exception = assertThrows(
            IllegalStateException.class,
            () -> service.decideNaturalGrowth(POSITION, CropKind.WHEAT)
        );

        assertEquals("Season query failure", exception.getMessage());
    }

    private static CropGrowthService serviceWith(CropGrowthPolicy policy) {
        return serviceWith(policy, SPRING);
    }

    private static CropGrowthService serviceWith(
        CropGrowthPolicy policy,
        SeasonId currentSeason
    ) {
        return serviceWith(policy, currentSeason, neutralPerformanceQuery());
    }

    private static CropGrowthService serviceWith(
        CropGrowthPolicy policy,
        SeasonId currentSeason,
        CropPerformanceQuery cropPerformanceQuery
    ) {
        return new CropGrowthService(
            position -> FOREST_CONTEXT,
            (biomeId, cropKind) -> policy,
            new RecordingCurrentSeasonQuery(currentSeason),
            cropPerformanceQuery
        );
    }

    private static CropPerformanceQuery neutralPerformanceQuery() {
        return (biome, season, cropKind) -> performanceResult(1.0);
    }

    private static CropPerformanceQuery missingPerformanceProfileQuery() {
        CropPerformanceService service = new CropPerformanceService(
            season -> new SeasonProfile(
                season,
                new SeasonClimateAdjustment(new SeasonalAdjustment(0.0), new SeasonalAdjustment(0.0))
            ),
            (biome, climate) -> neutralEnvironmentalState(),
            cropKind -> {
                throw new UnsupportedCropPerformanceProfileException(
                    "Missing crop performance profile for crop: " +
                    cropKind.policyKey()
                );
            },
            new CropPerformanceCalculator()
        );
        return service::performanceFor;
    }

    private static CropPerformanceResult performanceResult(double growthChanceFactor) {
        return new CropPerformanceResult(
            OptionalDouble.empty(),
            1.0,
            growthChanceFactor,
            1.0
        );
    }

    private static CropEnvironmentalState neutralEnvironmentalState() {
        NormalizedEnvironmentalValue neutral = new NormalizedEnvironmentalValue(0.5);
        return new CropEnvironmentalState(
            neutral,
            neutral,
            neutral,
            neutral,
            neutral,
            neutral
        );
    }

    private static CropGrowthPolicy policy(
        double chance,
        CropGrowthChanceVariationSource variationSource
    ) {
        return new CropGrowthPolicy(
            new CropGrowthChance(chance),
            variationSource
        );
    }

    private static CropGrowthPolicy policy(
        double chance,
        Map<SeasonId, CropGrowthSeasonalFactor> seasonalFactors,
        CropGrowthChanceVariationSource variationSource
    ) {
        return new CropGrowthPolicy(
            new CropGrowthChance(chance),
            seasonalFactors,
            variationSource
        );
    }

    private static final class RecordingBiomeClimateQuery implements BiomeClimateQuery {
        private final BiomeContext context;
        private BlockPosition requestedPosition;

        private RecordingBiomeClimateQuery(BiomeContext context) {
            this.context = context;
        }

        @Override
        public BiomeContext resolveClimate(BlockPosition position) {
            requestedPosition = position;
            return context;
        }
    }

    private static final class RecordingPolicyProvider
        implements CropGrowthPolicyProvider {

        private final CropGrowthPolicy policy;
        private BiomeId requestedBiomeId;
        private CropKind requestedCropKind;

        private RecordingPolicyProvider(CropGrowthPolicy policy) {
            this.policy = policy;
        }

        @Override
        public CropGrowthPolicy policyFor(BiomeId biomeId, CropKind cropKind) {
            requestedBiomeId = biomeId;
            requestedCropKind = cropKind;
            return policy;
        }
    }

    private static final class RecordingCurrentSeasonQuery
        implements CurrentSeasonQuery {

        private final SeasonId currentSeason;
        private int queryCount;

        private RecordingCurrentSeasonQuery(SeasonId currentSeason) {
            this.currentSeason = currentSeason;
        }

        @Override
        public SeasonId currentSeason() {
            queryCount++;
            return currentSeason;
        }
    }

    private static final class RecordingPerformanceQuery
        implements CropPerformanceQuery {

        private final double growthChanceFactor;
        private BiomeContext requestedBiome;
        private SeasonId requestedSeason;
        private CropKind requestedCropKind;
        private int queryCount;

        private RecordingPerformanceQuery(double growthChanceFactor) {
            this.growthChanceFactor = growthChanceFactor;
        }

        @Override
        public CropPerformanceResult performanceFor(BiomeContext biome, SeasonId season, CropKind cropKind) {
            requestedBiome = biome;
            requestedSeason = season;
            requestedCropKind = cropKind;
            queryCount++;
            return performanceResult(growthChanceFactor);
        }
    }
}
