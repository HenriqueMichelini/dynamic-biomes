package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService.PendingChange;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPistonEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;

public final class PaperOreMovementListener implements Listener {
    private final OreOriginTrackingService originTracking;
    private final Map<BlockPistonEvent, PendingChange> pending = new IdentityHashMap<>();

    public PaperOreMovementListener(OreOriginTrackingService originTracking) {
        this.originTracking = originTracking;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        trackMovement(event, event.getBlocks());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        trackMovement(event, event.getBlocks());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPistonExtendFinished(BlockPistonExtendEvent event) {
        finishMovement(event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPistonRetractFinished(BlockPistonRetractEvent event) {
        finishMovement(event);
    }

    private void trackMovement(BlockPistonEvent event, List<Block> movedBlocks) {
        // For a nonempty movement Paper supplies the direction the blocks travel.
        BlockFace direction = event.getDirection();
        Map<BlockPosition, BlockPosition> movements = new LinkedHashMap<>();
        for (Block block : movedBlocks) {
            if (!PaperOreMaterialMapper.isSupportedOre(block.getType())) continue;

            BlockPosition source = blockPosition(block);
            movements.put(source, new BlockPosition(
                source.world(),
                source.x() + direction.getModX(),
                source.y() + direction.getModY(),
                source.z() + direction.getModZ()
            ));
        }

        if (movements.isEmpty()) return;
        originTracking.reserveMovements(movements).ifPresentOrElse(
            change -> pending.put(event, change), () -> event.setCancelled(true)
        );
    }

    private void finishMovement(BlockPistonEvent event) {
        PendingChange change = pending.remove(event);
        if (change != null) change.finish(!event.isCancelled());
    }

    private static BlockPosition blockPosition(Block block) {
        return new BlockPosition(
            new WorldReference(block.getWorld().getUID()),
            block.getX(),
            block.getY(),
            block.getZ()
        );
    }
}
