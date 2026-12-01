package io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.application.AnimalBreedingService;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.climate.application.AnimalClimateService;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.UnsupportedBiomeException;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonProfile;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaperAnimalBreedingListenerTest {
    private static final SeasonId WINTER = new SeasonId("minecraft:winter");
    private static final ItemStack BREED_ITEM = new ItemStack() {};
    private static final UUID FEEDER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static final World TEST_WORLD = world(new AtomicBoolean());

    @ParameterizedTest
    @CsvSource({"COW, COW", "SHEEP, SHEEP", "PIG, PIG", "CHICKEN, CHICKEN"})
    void cancelsEligibleBreedingWhenThePolicyDeniesIt(EntityType type, AnimalKind expectedAnimal) {
        EntityBreedEvent event = eventFor(type, type, player(), BREED_ITEM);
        PaperAnimalBreedingListener listener = listener(animal -> {
            assertEquals(expectedAnimal, animal);
            return Optional.of(new AnimalBreedingPolicy(Map.of(WINTER, 0.0)));
        });

        listener.onEntityBreed(event);

        assertTrue(event.isCancelled());
        assertEquals(3, event.getExperience());
        assertSame(BREED_ITEM, event.getBredWith());
    }

    @Test
    void leavesAllowedBreedingAndItsExperienceUnchanged() {
        EntityBreedEvent event = eventFor(EntityType.COW, EntityType.COW, player(), BREED_ITEM);

        listener(animal -> Optional.empty()).onEntityBreed(event);

        assertFalse(event.isCancelled());
        assertEquals(3, event.getExperience());
        assertSame(BREED_ITEM, event.getBredWith());
    }

    @Test
    void leavesCancelledBreedingUntouched() {
        EntityBreedEvent event = eventFor(EntityType.COW, EntityType.COW, player(), BREED_ITEM);
        event.setCancelled(true);

        ineligibleListener().onEntityBreed(event);

        assertTrue(event.isCancelled());
    }

    @Test
    void skipsUnsupportedEntitiesAndMismatchedParents() {
        PaperAnimalBreedingListener listener = ineligibleListener();
        EntityBreedEvent unsupportedEvent = eventFor(
            EntityType.VILLAGER, EntityType.VILLAGER, player(), BREED_ITEM
        );
        EntityBreedEvent mismatchedEvent = eventFor(
            EntityType.COW, EntityType.SHEEP, player(), BREED_ITEM
        );

        listener.onEntityBreed(unsupportedEvent);
        listener.onEntityBreed(mismatchedEvent);

        assertFalse(unsupportedEvent.isCancelled());
        assertFalse(mismatchedEvent.isCancelled());
    }

    @Test
    void skipsBreedingWithoutPlayerFeedingMetadata() {
        PaperAnimalBreedingListener listener = ineligibleListener();
        EntityBreedEvent noBreeder = cowEvent(null, BREED_ITEM, null, null);
        EntityBreedEvent nonPlayerBreeder = eventFor(
            EntityType.COW, EntityType.COW, entity(EntityType.ZOMBIE), BREED_ITEM
        );
        EntityBreedEvent noBreedItem = cowEvent(player(), null, null, null);

        listener.onEntityBreed(noBreeder);
        listener.onEntityBreed(nonPlayerBreeder);
        listener.onEntityBreed(noBreedItem);

        assertFalse(noBreeder.isCancelled());
        assertFalse(nonPlayerBreeder.isCancelled());
        assertFalse(noBreedItem.isCancelled());
    }

    @Test
    void skipsAnExplicitNonPlayerBreederEvenWhenAParentRetainsAFeederUuid() {
        EntityBreedEvent event = cowEvent(entity(EntityType.ZOMBIE), null, FEEDER, null);

        ineligibleListener().onEntityBreed(event);

        assertFalse(event.isCancelled());
    }

    @ParameterizedTest
    @CsvSource({"true, false, false", "true, false, true", "false, true, false", "false, false, false"})
    void enforcesPoliciesWhenPaperRetainsAParentsFeederUuid(
        boolean motherWasFed,
        boolean hasEventBreeder,
        boolean hasBreedItem
    ) {
        EntityBreedEvent event = cowEvent(
            hasEventBreeder ? player() : null,
            hasBreedItem ? BREED_ITEM : null,
            motherWasFed ? FEEDER : null,
            motherWasFed ? null : FEEDER
        );

        listener(animal -> Optional.of(new AnimalBreedingPolicy(Map.of(WINTER, 0.0)))).onEntityBreed(event);

        assertTrue(event.isCancelled());
        assertEquals(3, event.getExperience());
    }

    @ParameterizedTest
    @CsvSource({"true, false, true", "false, false, false", "true, true, false"})
    void spawnsABonusBabyOnlyAfterAnUncancelledVanillaBirth(
        boolean childSpawned, boolean laterCancelled, boolean shouldSpawnTwin
    ) {
        AtomicBoolean twinIsBaby = new AtomicBoolean();
        LivingEntity child = entityProxy(Animals.class, EntityType.COW, null, world(twinIsBaby), childSpawned, null);
        EntityBreedEvent event = new EntityBreedEvent(
            child, entity(EntityType.COW), entity(EntityType.COW), player(), BREED_ITEM, 3
        );
        BiomeId biome = new BiomeId("minecraft:plains");
        AnimalClimateService favorableClimate = new AnimalClimateService(
            position -> new BiomeContext(biome, new BiomeProfile(
                biome, new ClimateProfile(new Humidity(0.5), new Temperature(0.6)), new Fertility(0.5)
            )),
            id -> new SeasonProfile(id, new SeasonClimateAdjustment(
                new SeasonalAdjustment(0.0), new SeasonalAdjustment(0.0)
            ))
        );
        List<Runnable> scheduledTasks = new ArrayList<>();
        PaperAnimalBreedingListener listener = new PaperAnimalBreedingListener(
            new AnimalBreedingService(animal -> Optional.empty(), () -> WINTER, favorableClimate, () -> 0.0),
            scheduledTasks::add
        );

        listener.onEntityBreed(event);

        assertFalse(twinIsBaby.get());
        assertEquals(1, scheduledTasks.size());
        event.setCancelled(laterCancelled);
        scheduledTasks.getFirst().run();
        assertEquals(shouldSpawnTwin, twinIsBaby.get());
        assertEquals(3, event.getExperience());
    }

    private static PaperAnimalBreedingListener listener(AnimalBreedingPolicyProvider provider) {
        return new PaperAnimalBreedingListener(new AnimalBreedingService(
            provider,
            () -> WINTER,
            new AnimalClimateService(
                position -> { throw new UnsupportedBiomeException("No biome profile"); },
                season -> { throw new AssertionError("No biome profile is available"); }
            ),
            () -> { throw new AssertionError("No roll is needed for these policies"); }
        ), task -> { throw new AssertionError("These policies cannot produce twins"); });
    }

    private static PaperAnimalBreedingListener ineligibleListener() {
        return listener(animal -> {
            throw new AssertionError("Ineligible events must not read the policy");
        });
    }

    private static EntityBreedEvent eventFor(
        EntityType childAndMother,
        EntityType father,
        LivingEntity breeder,
        ItemStack breedItem
    ) {
        return new EntityBreedEvent(
            entity(childAndMother),
            entity(childAndMother),
            entity(father),
            breeder,
            breedItem,
            3
        );
    }

    private static LivingEntity entity(EntityType type) {
        return entityProxy(LivingEntity.class, type, null);
    }

    private static Player player() {
        return entityProxy(Player.class, EntityType.PLAYER, null);
    }

    private static EntityBreedEvent cowEvent(LivingEntity breeder, ItemStack item, UUID motherFeeder, UUID fatherFeeder) {
        return new EntityBreedEvent(
            entity(EntityType.COW),
            entityProxy(Animals.class, EntityType.COW, motherFeeder),
            entityProxy(Animals.class, EntityType.COW, fatherFeeder),
            breeder,
            item,
            3
        );
    }

    private static <T extends LivingEntity> T entityProxy(Class<T> apiType, EntityType entityType, UUID feeder) {
        return entityProxy(apiType, entityType, feeder, TEST_WORLD, false, null);
    }

    private static <T extends LivingEntity> T entityProxy(
        Class<T> apiType, EntityType entityType, UUID feeder, World world, boolean valid, AtomicBoolean isBaby
    ) {
        return apiType.cast(Proxy.newProxyInstance(
            apiType.getClassLoader(),
            new Class<?>[] {apiType},
            (entity, method, arguments) -> switch (method.getName()) {
                case "getType" -> entityType;
                case "getBreedCause" -> feeder;
                case "getLocation" -> new Location(world, 0, 64, 0);
                case "getWorld" -> world;
                case "isValid" -> valid;
                case "isDead" -> false;
                case "setBaby" -> {
                    isBaby.set(true);
                    yield null;
                }
                default -> throw new AssertionError("Unexpected entity call: " + method.getName());
            }
        ));
    }

    private static World world(AtomicBoolean twinIsBaby) {
        return (World) Proxy.newProxyInstance(
            World.class.getClassLoader(),
            new Class<?>[] {World.class},
            (world, method, arguments) -> switch (method.getName()) {
                case "getUID" -> new UUID(0, 42);
                case "spawnEntity" -> {
                    assertEquals(EntityType.COW, arguments[1]);
                    assertEquals(SpawnReason.BREEDING, arguments[2]);
                    Animals sibling = entityProxy(Animals.class, EntityType.COW, null, (World) world, true, twinIsBaby);
                    @SuppressWarnings("unchecked")
                    Consumer<Entity> initializer = (Consumer<Entity>) arguments[3];
                    initializer.accept(sibling);
                    yield sibling;
                }
                default -> throw new AssertionError("Unexpected world call: " + method.getName());
            }
        );
    }
}
