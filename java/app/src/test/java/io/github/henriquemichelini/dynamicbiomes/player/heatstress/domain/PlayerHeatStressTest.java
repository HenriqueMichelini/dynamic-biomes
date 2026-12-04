package io.github.henriquemichelini.dynamicbiomes.player.heatstress.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.player.heatstress.domain.PlayerHeatStress.Effect;
import org.junit.jupiter.api.Test;

class PlayerHeatStressTest {
    private static final ClimateProfile HOT_HUMID = climate(0.80, 0.75);
    private static final ClimateProfile HOT_DRY = climate(0.90, 0.74);
    private static final ClimateProfile COOL_HUMID = climate(0.79, 0.90);

    @Test
    void requiresBothThresholdsAndWarnsBeforeDamage() {
        PlayerHeatStress exposure = PlayerHeatStress.clear();
        for (int check = 1; check <= 15; check++) {
            assertEquals(Effect.NONE, exposure.assess(HOT_DRY).effect());
            assertEquals(Effect.NONE, exposure.assess(COOL_HUMID).effect());
            var result = exposure.assess(HOT_HUMID);
            var expected = check >= 10 ? Effect.DAMAGE : check == 5 ? Effect.WARN : Effect.NONE;
            assertEquals(expected, result.effect(), "confirmed hot, humid checks: " + check);
            exposure = result.stress();
        }
    }

    @Test
    void recoveryStopsDamageImmediatelyAndPreservesPartOfTheGracePeriod() {
        PlayerHeatStress exposure = PlayerHeatStress.clear();
        for (int check = 0; check < 10; check++) exposure = exposure.assess(HOT_HUMID).stress();

        var recovered = exposure.assess(HOT_DRY);
        assertEquals(Effect.NONE, recovered.effect());
        assertEquals(Effect.DAMAGE, recovered.stress().assess(HOT_HUMID).effect());

        exposure = recovered.stress();
        for (int check = 0; check < 9; check++) exposure = exposure.assess(COOL_HUMID).stress();
        assertEquals(PlayerHeatStress.clear(), exposure);
        assertEquals(Effect.NONE, exposure.assess(HOT_HUMID).effect());
    }

    private static ClimateProfile climate(double temperature, double humidity) {
        return new ClimateProfile(new Humidity(humidity), new Temperature(temperature));
    }
}
