package io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Material;

public final class PaperCropMaterialMapper {
    private static final Map<Material, CropKind> CROP_KINDS = Map.of(
        Material.WHEAT, CropKind.WHEAT,
        Material.CARROTS, CropKind.CARROTS,
        Material.POTATOES, CropKind.POTATOES,
        Material.BEETROOTS, CropKind.BEETROOT,
        Material.COCOA, CropKind.COCOA,
        Material.SWEET_BERRY_BUSH, CropKind.SWEET_BERRY_BUSH,
        Material.MELON_STEM, CropKind.MELON_STEM,
        Material.PUMPKIN_STEM, CropKind.PUMPKIN_STEM,
        Material.NETHER_WART, CropKind.NETHER_WART
    );
    private static final Map<CropKind, Material> HARVEST_PRODUCE = Map.of(
        CropKind.WHEAT, Material.WHEAT,
        CropKind.CARROTS, Material.CARROT,
        CropKind.POTATOES, Material.POTATO,
        CropKind.BEETROOT, Material.BEETROOT
    );

    private PaperCropMaterialMapper() {}

    public static Optional<CropKind> cropKindFor(Material material) {
        return Optional.ofNullable(CROP_KINDS.get(material));
    }

    public static boolean isSupportedCrop(Material material) {
        return CROP_KINDS.containsKey(material);
    }

    public static Optional<Material> harvestProduceFor(CropKind cropKind) {
        return Optional.ofNullable(HARVEST_PRODUCE.get(cropKind));
    }
}
