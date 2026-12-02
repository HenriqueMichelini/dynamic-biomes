package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.List;
import org.bukkit.ExplosionResult;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;

public final class PaperOreRemovalListener implements Listener {
    private final OreOriginTrackingService originTracking;
    private final PaperOreBreakCleanup breakCleanup;

    public PaperOreRemovalListener(OreOriginTrackingService originTracking, PaperOreBreakCleanup breakCleanup) {
        this.originTracking = originTracking;
        this.breakCleanup = breakCleanup;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!PaperOreMaterialMapper.isSupportedOre(block.getType())) return;

        BlockPosition position = positionOf(block);
        if (originTracking.originTypeAt(position) != OreOriginType.PLAYER_PLACED) return;

        // The captured drop event still needs the original ore origin for this break.
        breakCleanup.defer(event, position);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        clearExplodedOres(event.getExplosionResult(), event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        clearExplodedOres(event.getExplosionResult(), event.blockList());
    }

    private void clearExplodedOres(ExplosionResult result, List<Block> blocks) {
        if (result != ExplosionResult.DESTROY && result != ExplosionResult.DESTROY_WITH_DECAY) return;

        List<BlockPosition> positions = blocks.stream()
            .filter(block -> PaperOreMaterialMapper.isSupportedOre(block.getType()))
            .map(PaperOreRemovalListener::positionOf)
            .toList();
        if (!positions.isEmpty()) originTracking.clearTrackedOrigins(positions);
    }

    private static BlockPosition positionOf(Block block) {
        return new BlockPosition(
            new WorldReference(block.getWorld().getUID()),
            block.getX(),
            block.getY(),
            block.getZ()
        );
    }
}
