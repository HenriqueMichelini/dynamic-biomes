package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import org.bukkit.block.Block;

/** Packs signed block coordinates for the in-memory crop indexes. */
final class CropBlockKey {
    // Minecraft's horizontal bounds fit in 26 signed bits and dimension heights fit in 12.
    private static final int HORIZONTAL_BITS = 26;
    private static final int VERTICAL_BITS = 12;
    private static final int X_SHIFT = HORIZONTAL_BITS + VERTICAL_BITS;
    private static final long HORIZONTAL_MASK = (1L << HORIZONTAL_BITS) - 1;
    private static final long VERTICAL_MASK = (1L << VERTICAL_BITS) - 1;

    private CropBlockKey() {}

    static long of(Block block) {
        return pack(block.getX(), block.getY(), block.getZ());
    }

    static long pack(int x, int y, int z) {
        return ((x & HORIZONTAL_MASK) << X_SHIFT)
            | ((z & HORIZONTAL_MASK) << VERTICAL_BITS)
            | (y & VERTICAL_MASK);
    }

    static int x(long key) {
        return (int) (key >> X_SHIFT);
    }

    static int y(long key) {
        int shift = Long.SIZE - VERTICAL_BITS;
        return (int) (key << shift >> shift);
    }

    static int z(long key) {
        return (int) (key << HORIZONTAL_BITS >> X_SHIFT);
    }
}
