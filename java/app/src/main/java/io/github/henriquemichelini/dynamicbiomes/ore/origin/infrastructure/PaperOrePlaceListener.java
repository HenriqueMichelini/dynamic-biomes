package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.application.OreOriginTrackingService.PendingChange;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.IdentityHashMap;
import java.util.Map;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;

public final class PaperOrePlaceListener implements Listener {
    private final OreOriginTrackingService originTracking;
    private final Map<BlockPlaceEvent, PendingChange> pending = new IdentityHashMap<>();

    public PaperOrePlaceListener(OreOriginTrackingService originTracking) {
        this.originTracking = originTracking;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (!event.canBuild() || !PaperOreMaterialMapper.isSupportedOre(block.getType())) {
            return;
        }

        BlockPosition position = new BlockPosition(
            new WorldReference(block.getWorld().getUID()),
            block.getX(),
            block.getY(),
            block.getZ()
        );
        originTracking.reservePlayerPlacement(position).ifPresentOrElse(
            change -> pending.put(event, change), () -> event.setCancelled(true)
        );
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockPlaceFinished(BlockPlaceEvent event) {
        PendingChange change = pending.remove(event);
        if (change != null) change.finish(!event.isCancelled() && event.canBuild());
    }
}
