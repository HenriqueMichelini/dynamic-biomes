package io.github.henriquemichelini.dynamicbiomes.animals.drops.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.drops.application.AnimalDropService;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.Test;

class PaperAnimalDropListenerTest {
    private static final World WORLD = proxy(World.class, Map.of("getUID", new UUID(0, 1)));

    @Test
    void coldReducesMeatAndCanRemoveLeatherWhileKeepingOtherDropsAndExperience() {
        EntityDeathEvent death = death(EntityType.COW, new TestStack(Material.COOKED_BEEF, 4),
            new TestStack(Material.LEATHER, 1), new TestStack(Material.STONE, 3));

        listener(0.3125, -0.2).onEntityDeath(death);

        assertEquals(List.of(Material.COOKED_BEEF, Material.STONE), death.getDrops().stream().map(ItemStack::getType).toList());
        assertEquals(List.of(1, 3), quantities(death));
        assertEquals(7, death.getDroppedExp());
    }

    @Test
    void favorableClimateSplitsColoredWoolAtItsCustomLimitAndPreservesMetadata() {
        Component name = Component.text("Blue fleece");
        ItemMeta meta = proxy(ItemMeta.class, Map.of("displayName", name, "getMaxStackSize", 32));
        EntityDeathEvent death = death(EntityType.SHEEP, new TestStack(Material.BLUE_WOOL, 32, meta));

        listener(0.6, 0.0).onEntityDeath(death);

        assertEquals(List.of(Material.BLUE_WOOL, Material.BLUE_WOOL), death.getDrops().stream().map(ItemStack::getType).toList());
        assertEquals(List.of(32, 16), quantities(death));
        assertEquals(List.of(name, name), death.getDrops().stream().map(stack -> stack.getItemMeta().displayName()).toList());
    }

    @Test
    void sixteenAdditionalStacksAcrossTheEventAreAllowed() {
        EntityDeathEvent death = death(EntityType.COW, fullProductStacks(16));

        listener(0.6, 0.0).onEntityDeath(death);

        assertEquals(Collections.nCopies(16, List.of(64, 32)).stream().flatMap(List::stream).toList(), quantities(death));
    }

    @Test
    void seventeenAdditionalStacksLeaveTheEntireEventIntact() {
        List<ItemStack> captured = new ArrayList<>();
        captured.add(new TestStack(Material.BEEF, 2));
        captured.add(new TestStack(Material.STONE, 3));
        captured.addAll(List.of(fullProductStacks(16)));
        ItemMeta smallerStackLimit = proxy(ItemMeta.class, Map.of("getMaxStackSize", 32));
        captured.add(new TestStack(Material.LEATHER, 32, smallerStackLimit));
        EntityDeathEvent death = death(EntityType.COW, captured.toArray(ItemStack[]::new));
        List<Integer> capturedQuantities = quantities(death);
        Telemetry telemetry = new Telemetry(() -> 1, Logger.getAnonymousLogger());
        telemetry.configure(true, true);

        listener(0.6, 0.0, telemetry).onEntityDeath(death);

        assertEquals(capturedQuantities, quantities(death));
        for (int index = 0; index < captured.size(); index++) {
            assertSame(captured.get(index), death.getDrops().get(index));
        }
        var measurement = telemetry.snapshot().measurements().stream()
            .filter(row -> row.operation() == Operation.ANIMAL_DROPS).findFirst().orElseThrow();
        assertEquals(1L, measurement.outcomes().get(Outcome.VANILLA));
    }

    @Test
    void aCapturedStackNearTheIntegerLimitIsPreservedWhenItsExpansionIsOverBudget() {
        int originalQuantity = Integer.MAX_VALUE - 1;
        ItemStack oversized = new TestStack(Material.BEEF, originalQuantity) {
            @Override
            public void setAmount(int amount) {
                fail("Over-budget adjustment tried to change the captured stack");
            }
        };
        EntityDeathEvent death = death(EntityType.COW, oversized);

        listener(0.6, 0.0).onEntityDeath(death);

        assertEquals(List.of(originalQuantity), quantities(death));
        assertSame(oversized, death.getDrops().getFirst());
    }

    @Test
    void anOversizedStackWithAnUnchangedQuantityIsKeptAsCaptured() {
        ItemStack oversized = new TestStack(Material.BEEF, Integer.MAX_VALUE);
        EntityDeathEvent death = death(EntityType.COW, oversized, new TestStack(Material.LEATHER, 2));

        listener(0.6, 0.0).onEntityDeath(death);

        assertEquals(List.of(Integer.MAX_VALUE, 3), quantities(death));
        assertSame(oversized, death.getDrops().getFirst());
    }

    @Test
    void cancelledDeathsAndOtherSpeciesKeepTheirDrops() {
        EntityDeathEvent cancelled = death(EntityType.COW, new TestStack(Material.LEATHER, 4));
        cancelled.setCancelled(true);
        EntityDeathEvent otherSpecies = death(EntityType.HORSE, new TestStack(Material.LEATHER, 4));
        PaperAnimalDropListener listener = listener(0.6, 0.0);

        listener.onEntityDeath(cancelled);
        listener.onEntityDeath(otherSpecies);

        assertEquals(List.of(4), quantities(cancelled));
        assertEquals(List.of(4), quantities(otherSpecies));
    }

    private static PaperAnimalDropListener listener(double temperature, double seasonAdjustment) {
        return listener(temperature, seasonAdjustment, Telemetry.disabled());
    }

    private static PaperAnimalDropListener listener(double temperature, double seasonAdjustment, Telemetry telemetry) {
        SeasonId season = new SeasonId("minecraft:winter");
        BiomeId biome = new BiomeId("minecraft:plains");
        AnimalClimateService climate = new AnimalClimateService(
            position -> new BiomeContext(biome, new BiomeProfile(
                biome, new ClimateProfile(new Humidity(0.5), new Temperature(temperature)), new Fertility(0.5)
            )),
            id -> new SeasonProfile(id, new SeasonClimateAdjustment(
                new SeasonalAdjustment(seasonAdjustment), new SeasonalAdjustment(0.0)
            ))
        );
        return new PaperAnimalDropListener(new AnimalDropService(() -> season, climate, () -> 0.9), telemetry);
    }

    private static EntityDeathEvent death(EntityType type, ItemStack... drops) {
        LivingEntity animal = proxy(LivingEntity.class, Map.of(
            "getType", type, "getWorld", WORLD, "getLocation", new Location(WORLD, 0, 64, 0)
        ));
        return new EntityDeathEvent(animal, proxy(DamageSource.class, Map.of()), new ArrayList<>(List.of(drops)), 7);
    }

    private static ItemStack[] fullProductStacks(int size) {
        ItemStack[] stacks = new ItemStack[size];
        for (int index = 0; index < size; index++) {
            stacks[index] = new TestStack(index % 2 == 0 ? Material.BEEF : Material.LEATHER, 64);
        }
        return stacks;
    }

    private static List<Integer> quantities(EntityDeathEvent event) {
        return event.getDrops().stream().map(ItemStack::getAmount).toList();
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(
            type.getClassLoader(), new Class<?>[] {type}, (object, method, arguments) -> values.get(method.getName())
        ));
    }

    private static class TestStack extends ItemStack {
        private final Material type;
        private final ItemMeta meta;
        private int amount;

        private TestStack(Material type, int amount) {
            this(type, amount, null);
        }

        private TestStack(Material type, int amount, ItemMeta meta) {
            this.type = type;
            this.amount = amount;
            this.meta = meta;
        }

        @Override
        public Material getType() { return type; }

        @Override
        public int getAmount() { return amount; }

        @Override
        public void setAmount(int amount) { this.amount = amount; }

        @Override
        public int getMaxStackSize() { return meta == null ? 64 : meta.getMaxStackSize(); }

        @Override
        public ItemMeta getItemMeta() { return meta; }

        @Override
        public ItemStack clone() { return new TestStack(type, amount, meta); }
    }
}
