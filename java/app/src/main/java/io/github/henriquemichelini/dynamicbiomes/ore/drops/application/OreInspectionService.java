package io.github.henriquemichelini.dynamicbiomes.ore.drops.application;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeResolver;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.OreDropPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.ore.drops.domain.UnsupportedOreDropConfigurationException;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.domain.OreKind;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginQuery;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import java.util.Objects;
import java.util.Optional;

public final class OreInspectionService {
    private final BiomeResolver biomeResolver;
    private final OreDropPolicyProvider policyProvider;
    private final OreOriginQuery originQuery;

    public OreInspectionService(
        BiomeResolver biomeResolver,
        OreDropPolicyProvider policyProvider,
        OreOriginQuery originQuery
    ) {
        this.biomeResolver = Objects.requireNonNull(biomeResolver);
        this.policyProvider = Objects.requireNonNull(policyProvider);
        this.originQuery = Objects.requireNonNull(originQuery);
    }

    public Inspection inspect(BlockPosition position, OreKind oreKind) {
        BiomeId biomeId;
        try {
            biomeId = biomeResolver.resolve(position).biomeId();
        } catch (UnsupportedBiomeException exception) {
            return new UnsupportedBiome(exception.biomeId(), originQuery.originTypeAt(position));
        }

        boolean policySupported = hasPolicyRule(biomeId, oreKind);
        return new SupportedBiome(biomeId, policySupported, originQuery.originTypeAt(position));
    }

    private boolean hasPolicyRule(BiomeId biomeId, OreKind oreKind) {
        try {
            policyProvider.policyFor(biomeId).multiplierRangeFor(oreKind);
            return true;
        } catch (UnsupportedOreDropConfigurationException exception) {
            return false;
        }
    }

    public sealed interface Inspection permits SupportedBiome, UnsupportedBiome {
        OreOriginType originType();
    }

    public record SupportedBiome(
        BiomeId biomeId,
        boolean policySupported,
        OreOriginType originType
    ) implements Inspection {
        public boolean eligibleForMultiplier() {
            return policySupported && originType.isEligibleForBiomeBasedMultiplier();
        }
    }

    public record UnsupportedBiome(Optional<BiomeId> biomeId, OreOriginType originType) implements Inspection {}
}
