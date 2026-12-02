package io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.identity.domain.OreKind;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Material;

public final class PaperOreMaterialMapper {

    private static final Map<Material, OreMaterial> ORES = Map.ofEntries(
        ore(Material.COAL_ORE, Material.COAL),
        ore(Material.DEEPSLATE_COAL_ORE, Material.COAL),
        ore(Material.COPPER_ORE, Material.RAW_COPPER),
        ore(Material.DEEPSLATE_COPPER_ORE, Material.RAW_COPPER),
        ore(Material.IRON_ORE, Material.RAW_IRON),
        ore(Material.DEEPSLATE_IRON_ORE, Material.RAW_IRON),
        ore(Material.GOLD_ORE, Material.RAW_GOLD),
        ore(Material.DEEPSLATE_GOLD_ORE, Material.RAW_GOLD),
        ore(Material.REDSTONE_ORE, Material.REDSTONE),
        ore(Material.DEEPSLATE_REDSTONE_ORE, Material.REDSTONE),
        ore(Material.LAPIS_ORE, Material.LAPIS_LAZULI),
        ore(Material.DEEPSLATE_LAPIS_ORE, Material.LAPIS_LAZULI),
        ore(Material.DIAMOND_ORE, Material.DIAMOND),
        ore(Material.DEEPSLATE_DIAMOND_ORE, Material.DIAMOND),
        ore(Material.EMERALD_ORE, Material.EMERALD),
        ore(Material.DEEPSLATE_EMERALD_ORE, Material.EMERALD)
    );

    private static final Set<OreKind> SUPPORTED_ORE_KINDS = ORES.values().stream()
        .map(OreMaterial::kind)
        .collect(Collectors.toUnmodifiableSet());

    private PaperOreMaterialMapper() {}

    public static Optional<OreKind> oreKindFor(Material material) {
        return Optional.ofNullable(ORES.get(material)).map(OreMaterial::kind);
    }

    public static Optional<Material> vanillaProductFor(Material material) {
        return Optional.ofNullable(ORES.get(material)).map(OreMaterial::vanillaProduct);
    }

    public static boolean isSupportedOre(Material material) {
        return ORES.containsKey(material);
    }

    public static boolean supportsOreKind(OreKind oreKind) {
        return SUPPORTED_ORE_KINDS.contains(oreKind);
    }

    public static Set<OreKind> supportedOreKinds() {
        return SUPPORTED_ORE_KINDS;
    }

    private static Map.Entry<Material, OreMaterial> ore(Material block, Material vanillaProduct) {
        return Map.entry(block, new OreMaterial(new OreKind(block.getKey().toString()), vanillaProduct));
    }

    private record OreMaterial(OreKind kind, Material vanillaProduct) {}
}
