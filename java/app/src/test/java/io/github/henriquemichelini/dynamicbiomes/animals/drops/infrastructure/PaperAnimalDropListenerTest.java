package io.github.henriquemichelini.dynamicbiomes.animals.drops.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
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
    void favorableClimateIncreasesColoredWoolAndSplitsOversizedStacks() {
        EntityDeathEvent death = death(EntityType.SHEEP, new TestStack(Material.BLUE_WOOL, 64));

        listener(0.6, 0.0).onEntityDeath(death);

        assertEquals(List.of(Material.BLUE_WOOL, Material.BLUE_WOOL), death.getDrops().stream().map(ItemStack::getType).toList());
        assertEquals(List.of(64, 32), quantities(death));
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
        return new PaperAnimalDropListener(new AnimalDropService(() -> season, climate, () -> 0.9));
    }

    private static EntityDeathEvent death(EntityType type, ItemStack... drops) {
        LivingEntity animal = proxy(LivingEntity.class, Map.of(
            "getType", type, "getWorld", WORLD, "getLocation", new Location(WORLD, 0, 64, 0)
        ));
        return new EntityDeathEvent(animal, proxy(DamageSource.class, Map.of()), new ArrayList<>(List.of(drops)), 7);
    }

    private static List<Integer> quantities(EntityDeathEvent event) {
        return event.getDrops().stream().map(ItemStack::getAmount).toList();
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> values) {
        return type.cast(Proxy.newProxyInstance(
            type.getClassLoader(), new Class<?>[] {type}, (object, method, arguments) -> values.get(method.getName())
        ));
    }

    private static final class TestStack extends ItemStack {
        private final Material type;
        private int amount;

        private TestStack(Material type, int amount) {
            this.type = type;
            this.amount = amount;
        }

        @Override
        public Material getType() { return type; }

        @Override
        public int getAmount() { return amount; }

        @Override
        public void setAmount(int amount) { this.amount = amount; }

        @Override
        public int getMaxStackSize() { return 64; }

        @Override
        public ItemStack clone() { return new TestStack(type, amount); }
    }
}
