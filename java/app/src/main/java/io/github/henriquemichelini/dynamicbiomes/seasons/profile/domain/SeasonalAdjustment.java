package io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain;

public record SeasonalAdjustment(double normalized) {
    public SeasonalAdjustment {
        if (!Double.isFinite(normalized) || normalized < -1.0 || normalized > 1.0) {
            throw new InvalidSeasonProfileException(
                "Seasonal adjustment must be within [-1.0, 1.0]"
            );
        }
    }

    public double factor() {
        return 1.0 + normalized;
    }
}
