package io.github.henriquemichelini.dynamicbiomes.ore.drops.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.identity.infrastructure.PaperOreMaterialMapper;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;

final class PaperVanillaDropScanner {

    PaperVanillaDropScan scan(List<Item> drops, Material blockMaterial) {
        Material oreProduct = PaperOreMaterialMapper.vanillaProductFor(blockMaterial)
            .orElseThrow(() -> new IllegalArgumentException("Unsupported ore block: " + blockMaterial));
        List<Item> oreItems = new ArrayList<>();
        long quantity = 0;

        for (Item drop : drops) {
            ItemStack stack = drop.getItemStack();
            if (stack.getType() == blockMaterial) {
                return new PaperVanillaDropScan(oreProduct, true, 0, List.of());
            }
            if (stack.getType() == oreProduct) {
                oreItems.add(drop);
                quantity += stack.getAmount();
            }
        }

        return new PaperVanillaDropScan(oreProduct, false, quantity, oreItems);
    }
}

record PaperVanillaDropScan(Material product, boolean wouldDropOriginalBlock, long quantity, List<Item> oreItems) {

    private static final int MAXIMUM_EXTRA_STACKS = 16;

    int maximumAdjustedQuantity() {
        long capacity = quantity;
        for (Item item : oreItems) {
            ItemStack stack = item.getItemStack();
            capacity += Math.max(0L, (long) stack.getMaxStackSize() - stack.getAmount());
        }
        capacity += (long) MAXIMUM_EXTRA_STACKS * oreItems.getFirst().getItemStack().getMaxStackSize();
        return (int) Math.min(capacity, Integer.MAX_VALUE);
    }

    void adjustQuantity(List<Item> drops, World world, int delta) {
        if (delta < 0) {
            removeQuantity(drops, -delta);
        } else {
            addQuantity(drops, world, delta);
        }
    }

    private void removeQuantity(List<Item> drops, int remaining) {
        for (Item item : oreItems.reversed()) {
            ItemStack stack = item.getItemStack();
            if (remaining < stack.getAmount()) {
                setAmount(item, stack, stack.getAmount() - remaining);
                return;
            }
            drops.remove(item);
            remaining -= stack.getAmount();
            if (remaining == 0) return;
        }
    }

    private void addQuantity(List<Item> drops, World world, int remaining) {
        for (Item item : oreItems) {
            ItemStack stack = item.getItemStack();
            int added = Math.min(remaining, stack.getMaxStackSize() - stack.getAmount());
            if (added <= 0) continue;

            setAmount(item, stack, stack.getAmount() + added);
            remaining -= added;
            if (remaining == 0) return;
        }

        Item representative = oreItems.getFirst();
        ItemStack template = representative.getItemStack();
        while (remaining > 0) {
            int amount = Math.min(remaining, template.getMaxStackSize());
            Item extra = world.createEntity(representative.getLocation(), Item.class);
            setAmount(extra, template, amount);
            extra.setPickupDelay(representative.getPickupDelay());
            extra.setVelocity(representative.getVelocity());
            drops.add(extra);
            remaining -= amount;
        }
    }

    private static void setAmount(Item item, ItemStack original, int amount) {
        ItemStack adjusted = original.clone();
        adjusted.setAmount(amount);
        item.setItemStack(adjusted);
    }
}
