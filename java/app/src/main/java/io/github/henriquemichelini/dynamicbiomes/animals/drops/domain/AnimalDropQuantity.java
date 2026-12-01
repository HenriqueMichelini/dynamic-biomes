package io.github.henriquemichelini.dynamicbiomes.animals.drops.domain;

import java.util.function.DoubleSupplier;

public final class AnimalDropQuantity {
    private AnimalDropQuantity() {}

    public static int adjust(int vanillaQuantity, double suitability, DoubleSupplier variationSource) {
        double scaled = Math.min(Integer.MAX_VALUE, vanillaQuantity * suitability);
        int whole = (int) scaled;
        double remainder = scaled - whole;
        return remainder > 0.0 && variationSource.getAsDouble() < remainder ? whole + 1 : whole;
    }
}
