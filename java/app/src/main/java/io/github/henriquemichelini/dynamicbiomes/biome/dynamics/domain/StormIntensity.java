package io.github.henriquemichelini.dynamicbiomes.biome.dynamics.domain;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import java.util.SplittableRandom;

public record StormIntensity(double normalized) {
    public StormIntensity {
        if (!(normalized >= 0.0 && normalized <= 1.0)) {
            throw new IllegalArgumentException("Storm intensity must be within [0.0, 1.0]");
        }
    }

    public static StormIntensity forBiome(long stormSeed, BiomeId biomeId) {
        String id = biomeId.value();
        // FNV-1a gives the full canonical identifier a stable 64-bit salt.
        long biomeSalt = 0xcbf29ce484222325L;
        for (int index = 0; index < id.length(); index++) {
            biomeSalt = (biomeSalt ^ id.charAt(index)) * 0x100000001b3L;
        }
        return new StormIntensity(new SplittableRandom(stormSeed ^ biomeSalt).nextDouble());
    }

    public double humidityIncrease() {
        return 0.10 + 0.10 * normalized;
    }

    public double temperatureDrop() {
        return 0.07 + 0.08 * normalized;
    }

    public double rainStrength() {
        return 0.60 + 0.30 * normalized;
    }
}
