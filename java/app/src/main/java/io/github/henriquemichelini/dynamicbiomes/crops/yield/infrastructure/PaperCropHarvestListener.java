package io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure.PaperCropMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.application.CropYieldService;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Stream;
import lombok.NonNull;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.inventory.ItemStack;

public final class PaperCropHarvestListener implements Listener {
    private static final int MAX_ADDITIONAL_STACKS = 16;
    private static final int MAX_MELON_SLICES = 9;
    private static final TextColor POSITIVE_DELTA_COLOR = TextColor.color(
        0x90EE90
    );
    private static final TextColor NEGATIVE_DELTA_COLOR = NamedTextColor.RED;
    private final CropYieldService cropYieldService;
    private final CropYieldActionBarNotifier actionBarNotifier;
    private final Map<Cancellable, YieldDelta> pendingFeedback = new WeakHashMap<>();

    public PaperCropHarvestListener(@NonNull CropYieldService cropYieldService) {
        this(cropYieldService, (player, message, color, tone) -> {
            player.sendActionBar(Component.text(message, color));
            player.playSound(player.getLocation(), soundFor(tone), 1.0f, 1.0f);
        });
    }

    PaperCropHarvestListener(
        @NonNull CropYieldService cropYieldService,
        @NonNull CropYieldActionBarNotifier actionBarNotifier
    ) {
        this.cropYieldService = cropYieldService;
        this.actionBarNotifier = actionBarNotifier;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        if (event.isCancelled()) {
            return;
        }

        BlockState harvestedState = event.getBlockState();
        CropKind cropKind = PaperCropMaterialMapper
            .cropKindFor(harvestedState.getType())
            .orElse(null);
        if (cropKind == null) {
            return;
        }
        Material produceMaterial = PaperCropMaterialMapper.harvestProduceFor(cropKind).orElse(null);
        if (produceMaterial == null || !PaperCropMaterialMapper.isReadyForHarvest(cropKind, harvestedState.getBlockData())) {
            return;
        }

        List<Item> capturedDrops = event.getItems();
        List<Item> produceDrops = capturedDrops.stream()
            .filter(drop -> drop.getItemStack().getType() == produceMaterial)
            .toList();
        YieldDelta change = yieldChange(event.getBlock(), cropKind, produceMaterial,
            produceDrops.stream().map(Item::getItemStack).toList());
        if (change == null) {
            return;
        }

        if (change.amount() > 0) {
            addProduce(capturedDrops, produceDrops, change.amount());
        } else {
            removeProduce(capturedDrops, produceMaterial, -change.amount());
        }
        pendingFeedback.put(event, change);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerHarvest(PlayerHarvestBlockEvent event) {
        Block block = event.getHarvestedBlock();
        if (event.isCancelled() || block.getType() != Material.SWEET_BERRY_BUSH
            || !PaperCropMaterialMapper.isReadyForHarvest(CropKind.SWEET_BERRY_BUSH, block.getBlockData())) {
            return;
        }

        List<ItemStack> drops = event.getItemsHarvested();
        List<ItemStack> berries = drops.stream().filter(stack -> stack.getType() == Material.SWEET_BERRIES).toList();
        YieldDelta change = yieldChange(block, CropKind.SWEET_BERRY_BUSH, Material.SWEET_BERRIES, berries);
        if (change == null) {
            return;
        }

        if (change.amount() > 0) {
            addPickedBerries(drops, berries, change.amount());
        } else {
            removePickedBerries(drops, -change.amount());
        }
        pendingFeedback.put(event, change);
    }

    private YieldDelta yieldChange(Block block, CropKind cropKind, Material produceMaterial, List<ItemStack> stacks) {
        if (stacks.isEmpty()) {
            return null;
        }
        long vanillaQuantity = 0;
        long capacity = (long) MAX_ADDITIONAL_STACKS * stacks.getFirst().getMaxStackSize();
        for (ItemStack stack : stacks) {
            vanillaQuantity += stack.getAmount();
            capacity += Math.max(stack.getAmount(), stack.getMaxStackSize());
        }
        if (vanillaQuantity <= 0 || vanillaQuantity > Integer.MAX_VALUE) {
            return null;
        }

        int vanillaProduceQuantity = (int) vanillaQuantity;
        if (cropKind == CropKind.MELON) {
            // Nine slices craft a placeable melon, so the rule may not produce a surplus over that recipe.
            capacity = Math.min(capacity, Math.max(vanillaProduceQuantity, MAX_MELON_SLICES));
        }
        int adjustedProduceQuantity = cropYieldService.calculateProduceQuantity(
            new BlockPosition(
                new WorldReference(block.getWorld().getUID()),
                block.getX(),
                block.getY(),
                block.getZ()
            ),
            cropKind,
            vanillaProduceQuantity,
            (int) Math.min(capacity, Integer.MAX_VALUE)
        );
        int delta = adjustedProduceQuantity - vanillaProduceQuantity;
        return delta == 0 ? null : new YieldDelta(delta, produceMaterial, adjustedProduceQuantity);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void reportYieldDelta(BlockDropItemEvent event) {
        reportYieldDelta(event, event.getPlayer(), event.getItems().stream().map(Item::getItemStack));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void reportYieldDelta(PlayerHarvestBlockEvent event) {
        reportYieldDelta(event, event.getPlayer(), event.getItemsHarvested().stream());
    }

    private void reportYieldDelta(Cancellable event, Player player, Stream<ItemStack> drops) {
        YieldDelta change = pendingFeedback.remove(event);
        if (change == null || event.isCancelled()) {
            return;
        }
        long capturedProduceQuantity = drops
            .filter(stack -> stack.getType() == change.material())
            .mapToLong(ItemStack::getAmount)
            .sum();
        if (capturedProduceQuantity != change.expectedQuantity()) {
            return;
        }
        int delta = change.amount();
        actionBarNotifier.send(
            player,
            formatDeltaMessage(delta, change.material()),
            deltaColor(delta),
            deltaTone(delta)
        );
    }

    private static void addPickedBerries(List<ItemStack> drops, List<ItemStack> berries, int remaining) {
        for (ItemStack stack : berries) {
            int added = Math.max(0, Math.min(remaining, stack.getMaxStackSize() - stack.getAmount()));
            if (added > 0) {
                stack.setAmount(stack.getAmount() + added);
                remaining -= added;
            }
            if (remaining == 0) {
                return;
            }
        }

        ItemStack template = berries.getFirst();
        int maximumStackSize = template.getMaxStackSize();
        while (remaining > 0) {
            ItemStack stack = template.clone();
            stack.setAmount(Math.min(remaining, maximumStackSize));
            drops.add(stack);
            remaining -= stack.getAmount();
        }
    }

    private static void removePickedBerries(List<ItemStack> drops, int remaining) {
        ListIterator<ItemStack> iterator = drops.listIterator(drops.size());
        while (remaining > 0 && iterator.hasPrevious()) {
            ItemStack stack = iterator.previous();
            if (stack.getType() != Material.SWEET_BERRIES) {
                continue;
            }
            int removed = Math.min(remaining, stack.getAmount());
            if (removed == stack.getAmount()) {
                iterator.remove();
            } else {
                stack.setAmount(stack.getAmount() - removed);
            }
            remaining -= removed;
        }
    }

    private static void addProduce(List<Item> drops, List<Item> produceDrops, int remaining) {
        for (Item item : produceDrops) {
            ItemStack stack = item.getItemStack();
            int added = Math.min(remaining, stack.getMaxStackSize() - stack.getAmount());
            if (added <= 0) {
                continue;
            }
            stack.setAmount(stack.getAmount() + added);
            item.setItemStack(stack);
            remaining -= added;
            if (remaining == 0) {
                return;
            }
        }

        Item source = produceDrops.getFirst();
        ItemStack template = source.getItemStack();
        int maximumStackSize = template.getMaxStackSize();
        while (remaining > 0) {
            ItemStack stack = template.clone();
            stack.setAmount(Math.min(remaining, maximumStackSize));
            Item extraDrop = source.getWorld().createEntity(source.getLocation(), Item.class);
            extraDrop.setItemStack(stack);
            extraDrop.setPickupDelay(source.getPickupDelay());
            extraDrop.setVelocity(source.getVelocity());
            drops.add(extraDrop);
            remaining -= stack.getAmount();
        }
    }

    private static void removeProduce(List<Item> drops, Material material, int remaining) {
        ListIterator<Item> iterator = drops.listIterator(drops.size());
        while (remaining > 0 && iterator.hasPrevious()) {
            Item item = iterator.previous();
            ItemStack stack = item.getItemStack();
            if (stack.getType() != material) {
                continue;
            }
            int removed = Math.min(remaining, stack.getAmount());
            if (removed == stack.getAmount()) {
                iterator.remove();
            } else {
                stack.setAmount(stack.getAmount() - removed);
                item.setItemStack(stack);
            }
            remaining -= removed;
        }
    }

    private record YieldDelta(int amount, Material material, int expectedQuantity) {}

    private static String formatDeltaMessage(int delta, Material material) {
        String produceName = material.name().toLowerCase().replace('_', ' ');
        if (delta > 0) {
            return "+" + delta + " " + produceName + " extra!";
        }
        return delta + " " + produceName;
    }

    private static TextColor deltaColor(int delta) {
        return delta > 0 ? POSITIVE_DELTA_COLOR : NEGATIVE_DELTA_COLOR;
    }

    private static CropYieldDeltaTone deltaTone(int delta) {
        return delta > 0
            ? CropYieldDeltaTone.POSITIVE
            : CropYieldDeltaTone.NEGATIVE;
    }

    private static Sound soundFor(CropYieldDeltaTone tone) {
        return switch (tone) {
            case POSITIVE -> Sound.ENTITY_EXPERIENCE_ORB_PICKUP;
            case NEGATIVE -> Sound.ITEM_WOLF_ARMOR_REPAIR;
        };
    }
}

@FunctionalInterface
interface CropYieldActionBarNotifier {
    void send(
        Player player,
        String message,
        TextColor color,
        CropYieldDeltaTone tone
    );
}

enum CropYieldDeltaTone {
    POSITIVE,
    NEGATIVE,
}
