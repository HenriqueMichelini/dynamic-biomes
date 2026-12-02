package io.github.henriquemichelini.dynamicbiomes.crops.yield.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.ClimateProfile;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Fertility;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Humidity;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.Temperature;
import io.github.henriquemichelini.dynamicbiomes.biome.resolution.domain.BiomeContext;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.application.CropYieldService;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldCropRule;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierCalculator;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierRange;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicy;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldQuantityCalculator;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PaperCropHarvestListenerTest {
    private static final UUID WORLD_ID = UUID.fromString(
        "fdab89dd-8aac-4be0-9c26-8752ae6ce85e"
    );
    private static final BlockPosition POSITION = new BlockPosition(
        new WorldReference(WORLD_ID),
        10,
        64,
        -20
    );
    private static final BiomeId FOREST = new BiomeId("minecraft:forest");
    private static final SeasonId SUMMER = new SeasonId("minecraft:summer");
    private final RecordingActionBarNotifier notifier = new RecordingActionBarNotifier();
    private BlockPosition resolvedPosition;

    @ParameterizedTest
    @CsvSource({
        "STONE, COBBLESTONE",
        "MELON_STEM, MELON_SEEDS",
        "PUMPKIN_STEM, PUMPKIN_SEEDS",
        "CARVED_PUMPKIN, CARVED_PUMPKIN",
        "MELON, MELON"
    })
    void ignoresBlocksWithoutHarvestYieldSupport(Material block, Material drop) {
        PaperCropHarvestListener listener = listener(2.0);
        BlockDropItemEvent event = eventFor(block, true, List.of(new FakeItemStack(drop, 1)));

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(List.of(1), droppedAmounts(event));
        assertEquals(List.of(), notifier.notifications);
        assertNull(resolvedPosition);
    }

    @ParameterizedTest
    @CsvSource({
        "COCOA, cocoa, COCOA_BEANS, 2, 2, 3, 2.0, 6",
        "NETHER_WART, nether_wart, NETHER_WART, 3, 3, 5, 2.0, 10",
        "SWEET_BERRY_BUSH, sweet_berry_bush, SWEET_BERRIES, 2, 3, 2, 2.0, 4",
        "MELON, melon, MELON_SLICE, 0, 0, 4, 2.0, 8",
        "MELON, melon, MELON_SLICE, 0, 0, 6, 1.5, 9",
        "MELON, melon, MELON_SLICE, 0, 0, 12, 0.5, 6",
        "PUMPKIN, pumpkin, PUMPKIN, 0, 0, 1, 0.0, 0"
    })
    void scalesCapturedProduceForNewHarvests(Material block, String rule, Material produce,
        int age, int maxAge, int vanilla, double multiplier, int expected) {
        PaperCropHarvestListener listener = listener(rule, multiplier);
        BlockDropItemEvent event = eventFor(block, age, maxAge, List.of(
            new FakeItemStack(produce, vanilla), new FakeItemStack(Material.STICK, 1)
        ));
        Item otherDrop = event.getItems().getLast();

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(POSITION, resolvedPosition);
        assertEquals(expected, event.getItems().stream().map(Item::getItemStack)
            .filter(stack -> stack.getType() == produce).mapToInt(ItemStack::getAmount).sum());
        assertSame(otherDrop, event.getItems().getLast());
        assertEquals(1, notifier.notifications.size());
    }

    @ParameterizedTest
    @CsvSource({
        "MELON, melon, MELON_SLICE, 5",
        "MELON, melon, MELON_SLICE, 9",
        "MELON, melon, MELON_SLICE, 12",
        "PUMPKIN, pumpkin, PUMPKIN, 1"
    })
    void fruitDoesNotCreateExtraPlaceableBlocks(Material block, String rule, Material produce, int vanilla) {
        PaperCropHarvestListener listener = listener(rule, 2.0);
        BlockDropItemEvent event = eventFor(block, 0, 0, List.of(new FakeItemStack(produce, vanilla)));

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(POSITION, resolvedPosition);
        assertEquals(List.of(vanilla), droppedAmounts(event));
        assertEquals(List.of(), notifier.notifications);
    }

    @ParameterizedTest
    @CsvSource({"2, 2.0, 4", "3, 0.5, 1"})
    void adjustsPickedBerriesFromBothHarvestableStages(int age, double multiplier, int expected) {
        var listener = listener("sweet_berry_bush", multiplier);
        ItemStack otherDrop = new FakeItemStack(Material.STICK, 1);
        var event = berryHarvest(age, new FakeItemStack(Material.SWEET_BERRIES, 2), otherDrop);

        listener.onPlayerHarvest(event);
        listener.reportYieldDelta(event);

        assertFalse(event.isCancelled());
        assertEquals(POSITION, resolvedPosition);
        assertEquals(expected, event.getItemsHarvested().getFirst().getAmount());
        assertSame(otherDrop, event.getItemsHarvested().getLast());
        assertEquals(1, notifier.notifications.size());
    }

    @Test
    void splitsBonusBerriesIntoValidStacks() {
        var listener = listener("sweet_berry_bush", 2.0);
        var event = berryHarvest(3, new FakeItemStack(Material.SWEET_BERRIES, 40));

        listener.onPlayerHarvest(event);

        assertEquals(List.of(64, 16), event.getItemsHarvested().stream().map(ItemStack::getAmount).toList());
    }

    @Test
    void ignoresCancelledBerryPicking() {
        var listener = listener("sweet_berry_bush", 2.0);
        ItemStack berries = new FakeItemStack(Material.SWEET_BERRIES, 2);
        var event = berryHarvest(3, berries);
        event.setCancelled(true);

        listener.onPlayerHarvest(event);
        listener.reportYieldDelta(event);

        assertNull(resolvedPosition);
        assertEquals(List.of(berries), event.getItemsHarvested());
        assertEquals(2, berries.getAmount());
        assertEquals(List.of(), notifier.notifications);
    }

    @ParameterizedTest
    @CsvSource({
        "WHEAT, wheat, WHEAT, 3, 7",
        "COCOA, cocoa, COCOA_BEANS, 1, 2",
        "NETHER_WART, nether_wart, NETHER_WART, 2, 3",
        "SWEET_BERRY_BUSH, sweet_berry_bush, SWEET_BERRIES, 1, 3"
    })
    void ignoresImmatureCrops(Material block, String rule, Material produce, int age, int maxAge) {
        PaperCropHarvestListener listener = listener(rule, 2.0);
        BlockDropItemEvent event = eventFor(
            block, age, maxAge, List.of(new FakeItemStack(produce, 1))
        );

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(List.of(1), droppedAmounts(event));
        assertEquals(List.of(), notifier.notifications);
        assertNull(resolvedPosition);
    }

    @Test
    void ignoresZeroVanillaProduceQuantity() {
        PaperCropHarvestListener listener = listener(2.0);
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(new FakeItemStack(Material.WHEAT_SEEDS, 2))
        );

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(List.of(2), droppedAmounts(event));
        assertEquals(List.of(), notifier.notifications);
        assertNull(resolvedPosition);
    }

    @Test
    void doublesTheAmountPaperRolledAndPreservesTheEntities() {
        PaperCropHarvestListener listener = listener(2.0);
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(
                new FakeItemStack(Material.WHEAT, 3),
                new FakeItemStack(Material.WHEAT_SEEDS, 2)
            )
        );
        Item originalProduce = event.getItems().getFirst();
        Item originalSeeds = event.getItems().getLast();

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(POSITION, resolvedPosition);
        assertSame(originalProduce, event.getItems().getFirst());
        assertSame(originalSeeds, event.getItems().getLast());
        assertEquals(List.of(6, 2), droppedAmounts(event));
        assertEquals(
            List.of(
                new ActionBarNotification(
                    "+3 wheat extra!",
                    TextColor.color(0x90EE90),
                    CropYieldDeltaTone.POSITIVE
                )
            ),
            notifier.notifications
        );
    }

    @Test
    void preservesSeedsWhenProduceQuantityBecomesZero() {
        PaperCropHarvestListener listener = listener(0.0);
        BlockDropItemEvent event = eventFor(
            Material.BEETROOTS,
            true,
            List.of(
                new FakeItemStack(Material.BEETROOT, 1),
                new FakeItemStack(Material.BEETROOT_SEEDS, 3)
            )
        );
        Item originalSeeds = event.getItems().getLast();

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(POSITION, resolvedPosition);
        assertSame(originalSeeds, event.getItems().getFirst());
        assertEquals(List.of(3), droppedAmounts(event));
        assertEquals(
            List.of(
                new ActionBarNotification(
                    "-1 beetroot",
                    NamedTextColor.RED,
                    CropYieldDeltaTone.NEGATIVE
                )
            ),
            notifier.notifications
        );
    }

    @Test
    void keepsExtraStackWithinPaperDropEventUntilItCompletes() {
        PaperCropHarvestListener listener = listener(3.0);
        BlockDropItemEvent event = eventFor(
            Material.BEETROOTS,
            true,
            List.of(new FakeItemStack(Material.BEETROOT, 32))
        );
        Item original = event.getItems().getFirst();
        Vector velocity = new Vector(0.03, 0.10, 0.02);
        original.setVelocity(velocity);
        original.setPickupDelay(17);

        listener.onBlockDrop(event);

        assertSame(original, event.getItems().getFirst());
        assertEquals(List.of(64, 32), droppedAmounts(event));
        assertEquals(velocity, event.getItems().getLast().getVelocity());
        assertEquals(17, event.getItems().getLast().getPickupDelay());
        assertEquals(List.of(), notifier.notifications);
    }

    @Test
    void reducesProduceAcrossMultipleEntitiesWithoutTouchingInterleavedDrops() {
        PaperCropHarvestListener listener = listener(0.25);
        BlockDropItemEvent event = eventFor(
            Material.BEETROOTS,
            true,
            List.of(
                new FakeItemStack(Material.BEETROOT, 4),
                new FakeItemStack(Material.POISONOUS_POTATO, 1),
                new FakeItemStack(Material.BEETROOT, 4)
            )
        );
        Item secondDrop = event.getItems().get(1);

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertSame(secondDrop, event.getItems().getLast());
        assertEquals(List.of(2, 1), droppedAmounts(event));
    }

    @Test
    void doesNotSendActionBarWhenAdjustedQuantityMatchesVanillaQuantity() {
        PaperCropHarvestListener listener = listener(1.0);
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(
                new FakeItemStack(Material.WHEAT, 1),
                new FakeItemStack(Material.WHEAT_SEEDS, 2)
            )
        );

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(POSITION, resolvedPosition);
        assertEquals(List.of(1, 2), droppedAmounts(event));
        assertEquals(List.of(), notifier.notifications);
    }

    @Test
    void doesNotAdjustOrSendActionBarForAlreadyCancelledEvents() {
        PaperCropHarvestListener listener = listener(2.0);
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(new FakeItemStack(Material.WHEAT, 1))
        );
        event.setCancelled(true);

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(List.of(1), droppedAmounts(event));
        assertEquals(List.of(), notifier.notifications);
        assertNull(resolvedPosition);
    }

    @Test
    void doesNotSendActionBarWhenAnotherHandlerCancelsTheDrops() {
        PaperCropHarvestListener listener = listener(2.0);
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(new FakeItemStack(Material.WHEAT, 1))
        );

        listener.onBlockDrop(event);
        event.setCancelled(true);
        listener.reportYieldDelta(event);

        assertEquals(List.of(), notifier.notifications);
    }

    @ParameterizedTest
    @CsvSource({"1.0e308, 2", "65537, 65537", "1089, 1"})
    void keepsCapturedDropsForAnExcessiveConfiguredYield(
        double multiplier,
        double seasonalFactor,
        @TempDir Path dataDirectory
    ) throws IOException {
        Path config = writeYieldRules(dataDirectory, multiplier, seasonalFactor);
        PaperCropHarvestListener listener = listener(new YamlCropYieldPolicyProvider(config));
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(
                new FakeItemStack(Material.WHEAT, 1),
                new FakeItemStack(Material.WHEAT_SEEDS, 2)
            )
        );
        Item originalProduce = event.getItems().getFirst();
        Item originalSeeds = event.getItems().getLast();

        listener.onBlockDrop(event);
        listener.reportYieldDelta(event);

        assertEquals(List.of(1, 2), droppedAmounts(event));
        assertSame(originalProduce, event.getItems().getFirst());
        assertSame(originalSeeds, event.getItems().getLast());
        assertEquals(List.of(), notifier.notifications);
    }

    @Test
    void fillsExistingStacksAndAddsAtMostSixteenNewStacks() {
        PaperCropHarvestListener listener = listener(576.0);
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(new FakeItemStack(Material.WHEAT, 1), new FakeItemStack(Material.WHEAT, 1))
        );

        listener.onBlockDrop(event);

        assertEquals(Collections.nCopies(18, 64), droppedAmounts(event));
    }

    @Test
    void suppressesFeedbackWhenALaterHandlerChangesTheProduceTotal() {
        PaperCropHarvestListener listener = listener(3.0);
        BlockDropItemEvent event = eventFor(
            Material.WHEAT,
            true,
            List.of(new FakeItemStack(Material.WHEAT, 32))
        );

        listener.onBlockDrop(event);
        event.getItems().removeLast();
        listener.reportYieldDelta(event);

        assertEquals(List.of(64), droppedAmounts(event));
        assertEquals(List.of(), notifier.notifications);
    }

    private static Path writeYieldRules(Path directory, double multiplier, double seasonalFactor)
        throws IOException {
        Path config = directory.resolve("crop-yields.yml");
        Files.writeString(config, """
            crops:
              wheat:
                multiplier:
                  min: %s
                  max: %s
                seasonal-factors:
                  minecraft:summer: %s
            """.formatted(multiplier, multiplier, seasonalFactor));
        return config;
    }

    private PaperCropHarvestListener listener(double multiplier) {
        return listener(biomeId -> new CropYieldPolicy(
            biomeId,
            Map.of(
                CropKind.WHEAT,
                new CropYieldCropRule(new CropYieldMultiplierRange(multiplier, multiplier), Map.of()),
                CropKind.BEETROOT,
                new CropYieldCropRule(new CropYieldMultiplierRange(multiplier, multiplier), Map.of())
            )
        ));
    }

    private PaperCropHarvestListener listener(String policyKey, double multiplier) {
        return listener(biomeId -> new CropYieldPolicy(biomeId, Map.of(
            CropKind.fromPolicyKey(policyKey).orElseThrow(),
            new CropYieldCropRule(new CropYieldMultiplierRange(multiplier, multiplier), Map.of())
        )));
    }

    private PaperCropHarvestListener listener(CropYieldPolicyProvider policyProvider) {
        BiomeContext forestContext = new BiomeContext(
            FOREST,
            new BiomeProfile(
                FOREST,
                new ClimateProfile(new Humidity(0.4), new Temperature(0.8)),
                new Fertility(0.5)
            )
        );
        CropYieldService service = new CropYieldService(
            position -> {
                resolvedPosition = position;
                return forestContext;
            },
            policyProvider,
            () -> SUMMER,
            (biome, season, cropKind) -> new CropPerformanceResult(
                OptionalDouble.empty(),
                1.0,
                1.0,
                1.0
            ),
            new CropYieldMultiplierCalculator(() -> 0.0),
            new CropYieldQuantityCalculator(() -> 0.0)
        );
        return new PaperCropHarvestListener(service, notifier);
    }

    private static BlockDropItemEvent eventFor(
        Material material,
        boolean mature,
        List<ItemStack> drops
    ) {
        return eventFor(material, mature ? 7 : 3, 7, drops);
    }

    private static BlockDropItemEvent eventFor(Material material, int age, int maxAge, List<ItemStack> drops) {
        World world = world();
        Player player = proxy(Player.class, Map.of());
        Block block = proxy(
            Block.class,
            Map.of(
                "getType", Material.AIR,
                "getWorld", world,
                "getX", POSITION.x(),
                "getY", POSITION.y(),
                "getZ", POSITION.z()
            )
        );
        BlockData data = maxAge == 0 ? proxy(BlockData.class, Map.of()) : ageable(age, maxAge);
        BlockState harvestedState = proxy(BlockState.class, Map.of("getType", material, "getBlockData", data));
        Location location = new Location(world, POSITION.x(), POSITION.y(), POSITION.z());
        List<Item> capturedItems = new ArrayList<>();
        for (ItemStack drop : drops) {
            capturedItems.add(item(location, drop));
        }
        return new BlockDropItemEvent(block, harvestedState, player, capturedItems);
    }

    private static PlayerHarvestBlockEvent berryHarvest(int age, ItemStack... drops) {
        Block bush = proxy(Block.class, Map.of(
            "getType", Material.SWEET_BERRY_BUSH, "getBlockData", ageable(age, 3), "getWorld", world(),
            "getX", POSITION.x(), "getY", POSITION.y(), "getZ", POSITION.z()
        ));
        return new PlayerHarvestBlockEvent(proxy(Player.class, Map.of()), bush, EquipmentSlot.HAND,
            new ArrayList<>(List.of(drops)));
    }

    private static BlockData ageable(int age, int maximumAge) {
        return proxy(
            Ageable.class,
            Map.of(
                "getAge", age,
                "getMaximumAge", maximumAge
            )
        );
    }

    private static <T> T proxy(Class<T> type, Map<String, Object> returnValues) {
        return proxy(type, (proxy, method, arguments) -> {
            if (!returnValues.containsKey(method.getName())) {
                throw new AssertionError("Unexpected " + type.getSimpleName() + " operation: " + method.getName());
            }
            return returnValues.get(method.getName());
        });
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(
            type.getClassLoader(),
            new Class<?>[] { type },
            handler
        ));
    }

    private static World world() {
        return proxy(World.class, (proxy, method, arguments) -> switch (method.getName()) {
            case "getUID" -> WORLD_ID;
            case "createEntity" -> {
                assertEquals(Item.class, arguments[1]);
                yield item((Location) arguments[0], null);
            }
            default -> throw new AssertionError("Unexpected world operation: " + method.getName());
        });
    }

    private static Item item(Location location, ItemStack originalStack) {
        AtomicReference<ItemStack> stack = new AtomicReference<>(originalStack);
        AtomicReference<Vector> velocity = new AtomicReference<>(new Vector());
        AtomicInteger pickupDelay = new AtomicInteger();
        return proxy(Item.class, (proxy, method, arguments) -> switch (method.getName()) {
            case "getLocation" -> location;
            case "getWorld" -> location.getWorld();
            case "getItemStack" -> stack.get().clone();
            case "getVelocity" -> velocity.get().clone();
            case "getPickupDelay" -> pickupDelay.get();
            case "setItemStack" -> {
                stack.set((ItemStack) arguments[0]);
                yield null;
            }
            case "setVelocity" -> {
                velocity.set(((Vector) arguments[0]).clone());
                yield null;
            }
            case "setPickupDelay" -> {
                pickupDelay.set((int) arguments[0]);
                yield null;
            }
            default -> throw new AssertionError("Unexpected item operation: " + method.getName());
        });
    }

    private static List<Integer> droppedAmounts(BlockDropItemEvent event) {
        return event.getItems().stream()
            .map(Item::getItemStack)
            .map(ItemStack::getAmount)
            .toList();
    }

    private static final class RecordingActionBarNotifier
        implements CropYieldActionBarNotifier {
        private final List<ActionBarNotification> notifications = new ArrayList<>();

        @Override
        public void send(
            Player player,
            String message,
            TextColor color,
            CropYieldDeltaTone tone
        ) {
            notifications.add(new ActionBarNotification(message, color, tone));
        }
    }

    private record ActionBarNotification(
        String message,
        TextColor color,
        CropYieldDeltaTone tone
    ) {}

    private static final class FakeItemStack extends ItemStack {
        private final Material type;
        private int amount;

        FakeItemStack(Material type, int amount) {
            super();
            this.type = type;
            this.amount = amount;
        }

        @Override
        public Material getType() {
            return type;
        }

        @Override
        public int getAmount() {
            return amount;
        }

        @Override
        public void setAmount(int amount) {
            this.amount = amount;
        }

        @Override
        public int getMaxStackSize() {
            return 64;
        }

        @Override
        public ItemStack clone() {
            return new FakeItemStack(type, amount);
        }
    }
}
