package io.github.henriquemichelini.dynamicbiomes.crops.growth.infrastructure;

import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.block.BlockGrowEvent;

/** Uses the normal growth handler list so protection listeners can cancel catch-up. */
final class CropCatchUpGrowEvent extends BlockGrowEvent {
    CropCatchUpGrowEvent(Block block, BlockState newState) {
        super(block, newState);
    }
}
