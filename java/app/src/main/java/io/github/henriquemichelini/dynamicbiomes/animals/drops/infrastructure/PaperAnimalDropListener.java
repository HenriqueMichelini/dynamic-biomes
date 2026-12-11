package io.github.henriquemichelini.dynamicbiomes.animals.drops.infrastructure;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ANIMAL_DROPS;

import io.github.henriquemichelini.dynamicbiomes.animals.drops.application.AnimalDropService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.application.AnimalDropService.Adjustment;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

public final class PaperAnimalDropListener implements Listener {
    private static final int MAX_ADDITIONAL_STACKS = 16;

    private final AnimalDropService dropService;
    private final Telemetry telemetry;

    public PaperAnimalDropListener(AnimalDropService dropService) {
        this(dropService, Telemetry.disabled());
    }

    public PaperAnimalDropListener(AnimalDropService dropService, Telemetry telemetry) {
        this.dropService = Objects.requireNonNull(dropService);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        AnimalKind animal = PaperAnimalMapper.kind(event.getEntityType());
        if (event.isCancelled() || animal == null) {
            return;
        }

        Predicate<ItemStack> isAnimalDrop = stack -> stack.getAmount() > 0 && isProduct(animal, stack.getType());
        List<ItemStack> drops = event.getDrops();
        List<ItemStack> products = drops.stream().filter(isAnimalDrop).toList();
        if (products.isEmpty()) {
            return;
        }

        long started = telemetry.start(ANIMAL_DROPS);
        Outcome outcome = Outcome.FAILED;
        try {
            List<Integer> quantities = products.stream().map(ItemStack::getAmount).toList();
            Adjustment adjustment = dropService.calculate(PaperAnimalMapper.position(event.getEntity()), quantities);
            List<Integer> adjusted = adjustment.quantities();
            if (exceedsStackBudget(products, adjusted)) {
                outcome = Outcome.VANILLA;
            } else {
                outcome = applyAdjustment(drops, isAnimalDrop, quantities, adjusted);
            }
            if (telemetry.shouldLog(ANIMAL_DROPS)) {
                long vanillaItems = quantities.stream().mapToLong(Integer::longValue).sum();
                long proposedItems = adjusted.stream().mapToLong(Integer::longValue).sum();
                telemetry.logSample(ANIMAL_DROPS, outcome,
                    "animal=" + animal + " vanillaItems=" + vanillaItems + " suitability=" + adjustment.suitability()
                        + " proposedItems=" + proposedItems
                        + " finalItems=" + (outcome == Outcome.VANILLA ? vanillaItems : proposedItems));
            }
        } finally {
            telemetry.finish(ANIMAL_DROPS, started, outcome);
        }
    }

    private static Outcome applyAdjustment(
        List<ItemStack> drops, Predicate<ItemStack> isAnimalDrop, List<Integer> quantities, List<Integer> adjusted
    ) {
        ListIterator<ItemStack> stacks = drops.listIterator();
        int productIndex = 0;
        long change = 0;
        while (stacks.hasNext()) {
            ItemStack stack = stacks.next();
            if (isAnimalDrop.test(stack)) {
                int amount = adjusted.get(productIndex);
                int original = quantities.get(productIndex);
                if (amount != original) {
                    replaceAmount(stacks, stack, amount);
                    change += (long) amount - original;
                }
                productIndex++;
            }
        }
        if (change > 0) return Outcome.INCREASED;
        if (change < 0) return Outcome.DECREASED;
        return Outcome.UNCHANGED;
    }

    private static boolean exceedsStackBudget(List<ItemStack> products, List<Integer> adjusted) {
        int remainingBudget = MAX_ADDITIONAL_STACKS;
        for (int index = 0; index < products.size(); index++) {
            ItemStack stack = products.get(index);
            int amount = adjusted.get(index);
            if (amount > 0 && amount != stack.getAmount()) {
                remainingBudget -= Math.ceilDiv(amount, stack.getMaxStackSize()) - 1;
                if (remainingBudget < 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void replaceAmount(ListIterator<ItemStack> stacks, ItemStack stack, int amount) {
        if (amount == 0) {
            stacks.remove();
            return;
        }

        int maxStackSize = stack.getMaxStackSize();
        stack.setAmount(Math.min(amount, maxStackSize));
        int remaining = amount - stack.getAmount();
        while (remaining > 0) {
            ItemStack extra = stack.clone();
            extra.setAmount(Math.min(remaining, maxStackSize));
            stacks.add(extra);
            remaining -= extra.getAmount();
        }
    }

    private static boolean isProduct(AnimalKind animal, Material material) {
        return switch (animal) {
            case COW -> material == Material.BEEF || material == Material.COOKED_BEEF || material == Material.LEATHER;
            case SHEEP -> material == Material.MUTTON || material == Material.COOKED_MUTTON || isWool(material);
            case PIG -> material == Material.PORKCHOP || material == Material.COOKED_PORKCHOP;
            case CHICKEN -> material == Material.CHICKEN || material == Material.COOKED_CHICKEN || material == Material.FEATHER;
        };
    }

    private static boolean isWool(Material material) {
        return switch (material) {
            case WHITE_WOOL, ORANGE_WOOL, MAGENTA_WOOL, LIGHT_BLUE_WOOL, YELLOW_WOOL, LIME_WOOL,
                PINK_WOOL, GRAY_WOOL, LIGHT_GRAY_WOOL, CYAN_WOOL, PURPLE_WOOL, BLUE_WOOL,
                BROWN_WOOL, GREEN_WOOL, RED_WOOL, BLACK_WOOL -> true;
            default -> false;
        };
    }
}
