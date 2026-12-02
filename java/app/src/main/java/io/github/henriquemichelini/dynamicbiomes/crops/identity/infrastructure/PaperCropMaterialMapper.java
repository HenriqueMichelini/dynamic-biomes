package io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.bukkit.Material;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;

public final class PaperCropMaterialMapper {
    private static final Map<Material, CropKind> GROWTH_CROPS = Map.of(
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
    private static final Map<Material, CropKind> FRUIT_CROPS = Map.of(
        Material.MELON, CropKind.MELON,
        Material.PUMPKIN, CropKind.PUMPKIN
    );
    private static final Map<CropKind, Material> HARVEST_PRODUCE = Map.of(
        CropKind.WHEAT, Material.WHEAT,
        CropKind.CARROTS, Material.CARROT,
        CropKind.POTATOES, Material.POTATO,
        CropKind.BEETROOT, Material.BEETROOT,
        CropKind.COCOA, Material.COCOA_BEANS,
        CropKind.SWEET_BERRY_BUSH, Material.SWEET_BERRIES,
        CropKind.NETHER_WART, Material.NETHER_WART,
        CropKind.MELON, Material.MELON_SLICE,
        CropKind.PUMPKIN, Material.PUMPKIN
    );

    private PaperCropMaterialMapper() {}

    public static Optional<CropKind> cropKindFor(Material material) {
        return growthCropKindFor(material).or(() -> Optional.ofNullable(FRUIT_CROPS.get(material)));
    }

    public static Optional<CropKind> growthCropKindFor(Material material) {
        return Optional.ofNullable(GROWTH_CROPS.get(material));
    }

    public static boolean supportsGrowth(CropKind cropKind) {
        return GROWTH_CROPS.containsValue(cropKind);
    }

    public static boolean isSupportedCrop(Material material) {
        return GROWTH_CROPS.containsKey(material) || FRUIT_CROPS.containsKey(material);
    }

    public static Optional<Material> harvestProduceFor(CropKind cropKind) {
        return Optional.ofNullable(HARVEST_PRODUCE.get(cropKind));
    }

    public static Optional<CropBlock> classify(Material material, Supplier<BlockData> blockData) {
        return cropKindFor(material).map(kind -> {
            if (FRUIT_CROPS.containsKey(material)) {
                return new CropBlock(kind, CropStage.HARVESTABLE);
            }
            return new CropBlock(kind, stageFor(kind, blockData.get()));
        });
    }

    private static CropStage stageFor(CropKind kind, BlockData data) {
        if (!(data instanceof Ageable age)) {
            return CropStage.GROWING;
        }
        boolean mature = kind == CropKind.SWEET_BERRY_BUSH
            ? age.getAge() >= 2
            : age.getAge() == age.getMaximumAge();
        if (!mature) {
            return CropStage.GROWING;
        }
        return HARVEST_PRODUCE.containsKey(kind) ? CropStage.HARVESTABLE : CropStage.MATURE_GROWTH_ONLY;
    }

    public enum CropStage {
        GROWING,
        MATURE_GROWTH_ONLY,
        HARVESTABLE
    }

    public record CropBlock(CropKind kind, CropStage stage) {
        public Optional<Material> harvestProduce() {
            return stage == CropStage.HARVESTABLE ? harvestProduceFor(kind) : Optional.empty();
        }

        public Optional<Material> pickedProduce() {
            return kind == CropKind.SWEET_BERRY_BUSH ? harvestProduce() : Optional.empty();
        }
    }
}
