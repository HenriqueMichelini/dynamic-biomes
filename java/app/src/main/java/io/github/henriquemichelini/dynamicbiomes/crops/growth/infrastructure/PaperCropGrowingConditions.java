package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Cocoa;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.configuration.file.YamlConfiguration;

final class PaperCropGrowingConditions {
    private final EnumMap<CropKind, Integer> modifiers = new EnumMap<>(CropKind.class);

    // Paper 1.21.4 exposes effective growth modifiers through the Spigot configuration.
    @SuppressWarnings("removal")
    PaperCropGrowingConditions(Server server, World world) {
        YamlConfiguration config = server.spigot().getSpigotConfig();
        for (CropKind crop : CropKind.values()) {
            String key = switch (crop) {
                case WHEAT -> "wheat";
                case CARROTS -> "carrot";
                case POTATOES -> "potato";
                case BEETROOT -> "beetroot";
                case COCOA -> "cocoa";
                case SWEET_BERRY_BUSH -> "sweetberry";
                case MELON_STEM -> "melon";
                case PUMPKIN_STEM -> "pumpkin";
                case NETHER_WART -> "netherwart";
                default -> null;
            };
            if (key == null) continue;
            String path = ".growth." + key + "-modifier";
            int modifier = config.getInt("world-settings." + world.getName() + path,
                config.getInt("world-settings.default" + path, 100));
            modifiers.put(crop, modifier == 0 ? 100 : modifier);
        }
    }

    static boolean eligible(Block block, CropKind crop, Ageable data) {
        if (data.getAge() == data.getMaximumAge()) return false;
        if (data instanceof Cocoa cocoa) {
            Block attachment = block.getRelative(cocoa.getFacing());
            if (!loaded(attachment.getWorld(), attachment.getX(), attachment.getZ())) return false;
        }
        boolean enoughLight = switch (crop) {
            case NETHER_WART, COCOA -> true;
            case SWEET_BERRY_BUSH -> bright(block.getRelative(0, 1, 0));
            default -> bright(block);
        };
        return enoughLight && block.canPlace(data);
    }

    double growthChance(Block block, CropKind crop, Material material, FarmlandNeighborhood neighborhood) {
        double modifier = modifiers.get(crop) / 100.0;
        return switch (crop) {
            case COCOA, SWEET_BERRY_BUSH -> Math.clamp(modifier / 5, 0.0, 1.0);
            case NETHER_WART -> Math.clamp(modifier / 10, 0.0, 1.0);
            case BEETROOT -> farmlandChance(block, material, modifier, neighborhood) * (2.0 / 3);
            default -> farmlandChance(block, material, modifier, neighborhood);
        };
    }

    private static double farmlandChance(Block block, Material material, double modifier, FarmlandNeighborhood neighborhood) {
        World world = block.getWorld();
        int x = block.getX();
        int z = block.getZ();
        boolean onEdge = (x & 15) == 0 || (x & 15) == 15 || (z & 15) == 0 || (z & 15) == 15;
        if (onEdge && (!loaded(world, x - 1, z - 1) || !loaded(world, x - 1, z + 1)
            || !loaded(world, x + 1, z - 1) || !loaded(world, x + 1, z + 1))) {
            return 0.0;
        }
        // Minecraft uses the center farmland plus one quarter of each neighboring soil contribution.
        float speed = 1.0F;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int soil = neighborhood.soil(x + dx, block.getY() - 1, z + dz);
                speed += dx == 0 && dz == 0 ? soil : soil / 4.0F;
            }
        }

        int y = block.getY();
        boolean rowX = neighborhood.plant(x - 1, y, z) == material || neighborhood.plant(x + 1, y, z) == material;
        boolean rowZ = neighborhood.plant(x, y, z - 1) == material || neighborhood.plant(x, y, z + 1) == material;
        if ((rowX && rowZ)
            || neighborhood.plant(x - 1, y, z - 1) == material
            || neighborhood.plant(x - 1, y, z + 1) == material
            || neighborhood.plant(x + 1, y, z - 1) == material
            || neighborhood.plant(x + 1, y, z + 1) == material) {
            speed /= 2;
        }
        return Math.clamp(modifier / Math.floor(25.0F / speed + 1.0F), 0.0, 1.0);
    }

    // Adjacent crops share much of their neighborhood. Cache reads for one unload callback.
    static final class FarmlandNeighborhood {
        private final World world;
        private final Map<Long, Integer> soil = new HashMap<>();
        private final Map<Long, Material> plants = new HashMap<>();

        FarmlandNeighborhood(World world) {
            this.world = world;
        }

        private int soil(int x, int y, int z) {
            return soil.computeIfAbsent(Block.getBlockKey(x, y, z), ignored -> {
                if (world.getBlockAt(x, y, z).getBlockData() instanceof Farmland farmland) {
                    return farmland.getMoisture() > 0 ? 3 : 1;
                }
                return 0;
            });
        }

        private Material plant(int x, int y, int z) {
            return plants.computeIfAbsent(Block.getBlockKey(x, y, z), ignored -> world.getBlockAt(x, y, z).getType());
        }
    }

    private static boolean bright(Block block) {
        // getLightLevel includes sky darkening. These random ticks ask for raw brightness.
        return Math.max(block.getLightFromSky(), block.getLightFromBlocks()) >= 9;
    }

    private static boolean loaded(World world, int x, int z) {
        return world.isChunkLoaded(x >> 4, z >> 4);
    }
}
