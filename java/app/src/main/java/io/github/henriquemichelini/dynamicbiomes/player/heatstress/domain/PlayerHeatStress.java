package io.github.henriquemichelini.dynamicbiomes.player.heatstress.domain;

import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;

public record PlayerHeatStress(int accumulatedChecks) {
    private static final double HAZARDOUS_TEMPERATURE = 0.80;
    private static final double HAZARDOUS_HUMIDITY = 0.75;
    private static final int WARNING_CHECKS = 5;
    private static final int DAMAGE_CHECKS = 10;

    public enum Effect {
        NONE, WARN, DAMAGE
    }

    public PlayerHeatStress {
        if (accumulatedChecks < 0 || accumulatedChecks > DAMAGE_CHECKS) {
            throw new IllegalArgumentException("Accumulated heat checks are outside the supported range");
        }
    }

    public static PlayerHeatStress clear() {
        return new PlayerHeatStress(0);
    }

    public boolean isClear() {
        return accumulatedChecks == 0;
    }

    public Update assess(ClimateProfile climate) {
        if (climate.temperature().normalized() < HAZARDOUS_TEMPERATURE
            || climate.humidity().normalized() < HAZARDOUS_HUMIDITY) {
            return new Update(new PlayerHeatStress(Math.max(0, accumulatedChecks - 1)), Effect.NONE);
        }

        int accumulated = Math.min(DAMAGE_CHECKS, accumulatedChecks + 1);
        if (accumulated == DAMAGE_CHECKS) {
            return new Update(new PlayerHeatStress(accumulated), Effect.DAMAGE);
        }
        Effect effect = accumulated == WARNING_CHECKS ? Effect.WARN : Effect.NONE;
        return new Update(new PlayerHeatStress(accumulated), effect);
    }

    public record Update(PlayerHeatStress stress, Effect effect) {}
}
