package io.github.henriquemichelini.dynamicbiomes.ore.origin.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OreOriginTypeTest {
    @Test
    void naturalOreIsEligibleForBiomeBasedMultipliers() {
        assertTrue(OreOriginType.NATURAL.isEligibleForBiomeBasedMultiplier());
    }

    @Test
    void playerPlacedOreIsNotEligibleForBiomeBasedMultipliers() {
        assertFalse(OreOriginType.PLAYER_PLACED.isEligibleForBiomeBasedMultiplier());
    }
}
