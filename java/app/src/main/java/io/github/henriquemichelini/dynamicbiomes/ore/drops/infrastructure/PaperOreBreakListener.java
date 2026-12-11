package io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ORE_DROPS;

import io.github.henriquemichelini.dynamicbiomes.ore.drops.application.OreDropService;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.domain.OreKind;
import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.NonNull;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;

public final class PaperOreBreakListener implements Listener {

    private final OreDropService dropService;
    private final PaperVanillaDropScanner vanillaDropScanner;
    private final OreDropDeltaNotifier deltaNotifier;
    private final Telemetry telemetry;
    private final Map<BlockDropItemEvent, DropDelta> pendingDeltas = new IdentityHashMap<>();

    public PaperOreBreakListener(OreDropService dropService) {
        this(dropService, Telemetry.disabled());
    }

    public PaperOreBreakListener(OreDropService dropService, Telemetry telemetry) {
        this(
            dropService,
            new PaperVanillaDropScanner(),
            new PaperOreDropDeltaNotifier(),
            telemetry
        );
    }

    PaperOreBreakListener(
        @NonNull OreDropService dropService,
        @NonNull PaperVanillaDropScanner vanillaDropScanner,
        @NonNull OreDropDeltaNotifier deltaNotifier
    ) {
        this(dropService, vanillaDropScanner, deltaNotifier, Telemetry.disabled());
    }

    PaperOreBreakListener(
        @NonNull OreDropService dropService,
        @NonNull PaperVanillaDropScanner vanillaDropScanner,
        @NonNull OreDropDeltaNotifier deltaNotifier,
        @NonNull Telemetry telemetry
    ) {
        this.dropService = dropService;
        this.vanillaDropScanner = vanillaDropScanner;
        this.deltaNotifier = deltaNotifier;
        this.telemetry = telemetry;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDropItems(BlockDropItemEvent event) {
        if (event.isCancelled()) return;

        Material material = event.getBlockState().getType();
        Optional<OreKind> oreKind = PaperOreMaterialMapper.oreKindFor(material);
        if (oreKind.isEmpty()) return;

        List<Item> drops = event.getItems();
        PaperVanillaDropScan scan = vanillaDropScanner.scan(drops, material);
        if (scan.wouldDropOriginalBlock() || scan.quantity() <= 0 || scan.quantity() > Integer.MAX_VALUE) {
            telemetry.count(ORE_DROPS, Outcome.VANILLA);
            if (telemetry.shouldLog(ORE_DROPS)) {
                String reason = scan.wouldDropOriginalBlock() ? "original_block" : "unsupported_capture_quantity";
                telemetry.logSample(ORE_DROPS, Outcome.VANILLA, "ore=" + oreKind.orElseThrow().value()
                    + " captured_quantity=" + scan.quantity() + " reason=" + reason);
            }
            return;
        }

        Block block = event.getBlock();
        int capturedQuantity = (int) scan.quantity();
        int adjustedQuantity = dropService.calculateDrops(
            positionOf(block),
            oreKind.orElseThrow(),
            capturedQuantity,
            scan.maximumAdjustedQuantity()
        );
        int delta = adjustedQuantity - capturedQuantity;
        if (delta == 0) return;

        scan.adjustQuantity(drops, block.getWorld(), delta);
        pendingDeltas.put(event, new DropDelta(scan.product(), delta));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockDropItemsFinished(BlockDropItemEvent event) {
        DropDelta delta = pendingDeltas.remove(event);
        if (delta != null && !event.isCancelled()) {
            deltaNotifier.notifyDelta(event.getPlayer(), delta.product(), delta.quantity());
        }
    }

    private static BlockPosition positionOf(Block block) {
        return new BlockPosition(
            new WorldReference(block.getWorld().getUID()),
            block.getX(),
            block.getY(),
            block.getZ()
        );
    }

    private record DropDelta(Material product, int quantity) {}
}
