package io.github.henriquemichelini.dynamicbiomes.crops.performance.application;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropEnvironmentalState;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfile;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfileProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.NormalizedEnvironmentalValue;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.UnsupportedCropPerformanceProfileException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.OptionalDouble;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class CropPerformanceServiceTest {

    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private static final BiomeContext BIOME = new BiomeContext(FOREST, new BiomeProfile(
        FOREST, new ClimateProfile(new Humidity(0.4), new Temperature(0.7)), new Fertility(0.5)
    ));
    private static final SeasonId SPRING = new SeasonId("minecraft:spring");
    private static final SeasonClimateAdjustment CLIMATE = new SeasonClimateAdjustment(
        new SeasonalAdjustment(0.1), new SeasonalAdjustment(-0.2)
    );

    @Test
    void reportsNeutralPerformanceWhenTheCropProfileIsUnavailable() {
        Telemetry telemetry = new Telemetry(System::nanoTime, Logger.getAnonymousLogger());
        telemetry.configure(true, false);
        CropPerformanceService service = new CropPerformanceService(
            season -> new SeasonProfile(season, CLIMATE),
            new RecordingComposer(state(0.50, 0.40, 0.80, 0.60, 0.70, 0.90)),
            crop -> { throw new UnsupportedCropPerformanceProfileException("missing profile"); },
            new CropPerformanceCalculator(),
            telemetry
        );

        assertEquals(OptionalDouble.empty(), service.performanceFor(BIOME, SPRING, CropKind.CARROTS).overallScore());

        var measurement = telemetry.snapshot().measurements().stream()
            .filter(value -> value.operation() == Operation.CROP_PERFORMANCE).findFirst().orElseThrow();
        assertEquals(1, measurement.total());
        assertEquals(1L, measurement.outcomes().get(Outcome.UNAVAILABLE));
    }

    @Test
    void returnsDomainCalculatedPerformanceForSupportedCropProfile() {
        CropEnvironmentalState state = state(0.50, 0.40, 0.80, 0.60, 0.70, 0.90);
        CropPerformanceProfile profile = profile(0.50, 0.40, 0.80, 0.60, 0.70, 0.90);
        RecordingComposer composer = new RecordingComposer(state);
        RecordingProfileProvider profileProvider = new RecordingProfileProvider(profile);

        CropPerformanceResult result = serviceWith(composer, profileProvider)
            .performanceFor(BIOME, SPRING, CropKind.WHEAT);

        assertAll(
            () -> assertEquals(1.0, result.overallScore().orElseThrow()),
            () -> assertEquals(1.0, result.growthSpeedFactor()),
            () -> assertEquals(1.0, result.growthChanceFactor()),
            () -> assertEquals(1.0, result.harvestQuantityFactor()),
            () -> assertEquals(BIOME, composer.requestedBiome),
            () -> assertEquals(CLIMATE, composer.requestedClimate),
            () -> assertEquals(CropKind.WHEAT, profileProvider.requestedCropKind)
        );
    }

    @Test
    void returnsNeutralPerformanceForMissingOrUnsupportedCropProfile() {
        CropPerformanceService service = serviceWith(
            new RecordingComposer(state(0.50, 0.40, 0.80, 0.60, 0.70, 0.90)),
            cropKind -> {
                throw new UnsupportedCropPerformanceProfileException("missing profile");
            }
        );

        CropPerformanceResult result = service.performanceFor(BIOME, SPRING, CropKind.CARROTS);

        assertAll(
            () -> assertEquals(OptionalDouble.empty(), result.overallScore()),
            () -> assertEquals(1.0, result.growthSpeedFactor()),
            () -> assertEquals(1.0, result.growthChanceFactor()),
            () -> assertEquals(1.0, result.harvestQuantityFactor())
        );
    }

    @Test
    void propagatesUnsupportedBiomeFromEnvironmentalComposition() {
        CropPerformanceService service = serviceWith(
            (biome, climate) -> {
                throw new UnsupportedBiomeException("unsupported biome");
            },
            cropKind -> {
                throw new AssertionError("Profile lookup should be skipped");
            }
        );

        assertThrows(
            UnsupportedBiomeException.class,
            () -> service.performanceFor(BIOME, SPRING, CropKind.WHEAT)
        );
    }

    @Test
    void propagatesRealFailuresFromEnvironmentalComposition() {
        CropPerformanceService service = serviceWith(
            (biome, climate) -> {
                throw new IllegalStateException("composition failed");
            },
            cropKind -> {
                throw new AssertionError("Profile lookup should be skipped");
            }
        );

        assertThrows(
            IllegalStateException.class,
            () -> service.performanceFor(BIOME, SPRING, CropKind.WHEAT)
        );
    }

    @Test
    void propagatesRealFailuresFromProfileProvider() {
        CropPerformanceService service = serviceWith(
            new RecordingComposer(state(0.50, 0.40, 0.80, 0.60, 0.70, 0.90)),
            cropKind -> {
                throw new IllegalArgumentException("invalid profile configuration");
            }
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.performanceFor(BIOME, SPRING, CropKind.WHEAT)
        );
    }

    @Test
    void propagatesSeasonProfileProviderFailureBeforeComposing() {
        CropPerformanceService service = new CropPerformanceService(
            season -> { throw new IllegalStateException("season profile lookup failed"); },
            (biome, climate) -> { throw new AssertionError("composition should be skipped"); },
            crop -> { throw new AssertionError("profile lookup should be skipped"); },
            new CropPerformanceCalculator()
        );

        assertThrows(IllegalStateException.class, () -> service.performanceFor(BIOME, SPRING, CropKind.WHEAT));
    }

    private static CropPerformanceService serviceWith(
        EnvironmentalStateComposer composer,
        CropPerformanceProfileProvider profileProvider
    ) {
        return new CropPerformanceService(
            season -> new SeasonProfile(season, CLIMATE),
            composer,
            profileProvider,
            new CropPerformanceCalculator()
        );
    }

    private static CropPerformanceProfile profile(
        double windSpeed,
        double rainStrength,
        double humidity,
        double temperature,
        double solarIncidence,
        double soilFertility
    ) {
        return new CropPerformanceProfile(
            CropKind.WHEAT,
            value(windSpeed),
            value(rainStrength),
            value(humidity),
            value(temperature),
            value(solarIncidence),
            value(soilFertility)
        );
    }

    private static CropEnvironmentalState state(
        double windSpeed,
        double rainStrength,
        double humidity,
        double temperature,
        double solarIncidence,
        double soilFertility
    ) {
        return new CropEnvironmentalState(
            value(windSpeed),
            value(rainStrength),
            value(humidity),
            value(temperature),
            value(solarIncidence),
            value(soilFertility)
        );
    }

    private static NormalizedEnvironmentalValue value(double normalized) {
        return new NormalizedEnvironmentalValue(normalized);
    }

    private static final class RecordingComposer implements EnvironmentalStateComposer {
        private final CropEnvironmentalState state;
        private BiomeContext requestedBiome;
        private SeasonClimateAdjustment requestedClimate;

        private RecordingComposer(CropEnvironmentalState state) {
            this.state = state;
        }

        @Override
        public CropEnvironmentalState compose(BiomeContext biome, SeasonClimateAdjustment climate) {
            requestedBiome = biome;
            requestedClimate = climate;
            return state;
        }
    }

    private static final class RecordingProfileProvider
        implements CropPerformanceProfileProvider {

        private final CropPerformanceProfile profile;
        private CropKind requestedCropKind;

        private RecordingProfileProvider(CropPerformanceProfile profile) {
            this.profile = profile;
        }

        @Override
        public CropPerformanceProfile profileFor(CropKind cropKind) {
            requestedCropKind = cropKind;
            return profile;
        }
    }
}
