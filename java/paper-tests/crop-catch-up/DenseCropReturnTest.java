import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Farmland;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/** A disposable Paper fixture. Only this test plugin uses tickets to control the simulated visits. */
public final class DenseCropReturnTest extends JavaPlugin implements Listener {
    private static final int FIRST_CHUNK = 20;
    private static final int CHUNKS = 8;
    private static final int WARMUP_CHUNK = 32;
    private static final int WHEAT_PER_CHUNK = 32;
    private static final int Y = 64;
    private final List<Block> wheat = new ArrayList<>();
    private World world;
    private Plugin dynamicBiomes;
    private Object scheduler;
    private Field evaluatedField;
    private Field advancedField;
    private Field queuedField;
    private int phase;
    private int elapsed;
    private long evaluated;
    private long advanced;
    private int peakChecks;
    private int peakWrites;
    private int pluginLoads;
    private long returnNanos;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, () -> {
            try {
                step();
            } catch (Exception | AssertionError failure) {
                getLogger().severe("Dense crop return FAILED: " + failure);
                getServer().shutdown();
            }
        }, 1, 1);
    }

    private void step() throws ReflectiveOperationException {
        if (phase < 0) return;
        elapsed++;
        switch (phase) {
            case 0 -> {
                world = getServer().getWorlds().getFirst();
                dynamicBiomes = getServer().getPluginManager().getPlugin("dynamic-biomes");
                scheduler = field(dynamicBiomes, "cropCatchUp").get(dynamicBiomes);
                evaluatedField = field(scheduler, "evaluated");
                advancedField = field(scheduler, "advanced");
                queuedField = field(scheduler, "queuedCrops");
                world.setGameRule(GameRule.SPAWN_CHUNK_RADIUS, 0);
                speed(0);
                for (int cx = FIRST_CHUNK; cx < FIRST_CHUNK + CHUNKS; cx++) {
                    wheat.addAll(plant(cx, 8, 4, cx % 2 == 0));
                }
                // Exercise unload observation once before timing the burst.
                plant(WARMUP_CHUNK, 12, 14, true);
                next();
            }
            case 1 -> {
                if (elapsed == 180) unload(WARMUP_CHUNK);
                int departureTick = elapsed - 400;
                if (departureTick < 0 || departureTick % 8 != 0) return;
                int departing = departureTick / 8;
                if (departing < CHUNKS) {
                    // Space out unload confirmations before returning to all eight chunks together.
                    unload(FIRST_CHUNK + departing);
                } else {
                    next();
                }
            }
            case 2 -> {
                if (elapsed > 400) throw new AssertionError("Paper did not unload all fixture chunks");
                for (int cx = FIRST_CHUNK; cx < FIRST_CHUNK + CHUNKS; cx++) {
                    if (world.isChunkLoaded(cx, FIRST_CHUNK)) return;
                }
                // Saturate the burst with successful proposals. No player is ticking these crops.
                speed(250_000);
                next();
            }
            case 3 -> {
                if (elapsed < 16) return;
                speed(0);
                for (int cx = FIRST_CHUNK; cx < FIRST_CHUNK + CHUNKS; cx++) {
                    world.addPluginChunkTicket(cx, FIRST_CHUNK, this);
                }
                returnNanos = System.nanoTime();
                int queued = queuedField.getInt(scheduler);
                if (queued != CHUNKS * WHEAT_PER_CHUNK) {
                    throw new AssertionError("Expected 256 queued crops, saw " + queued);
                }
                Block stale = wheat.get(1);
                Ageable newData = (Ageable) stale.getBlockData();
                newData.setAge(1);
                stale.setBlockData(newData, false);
                next();
            }
            case 4 -> {
                if (queuedField.getInt(scheduler) == 0) finish();
                if (elapsed >= 100) throw new AssertionError("The queue did not drain within 100 ticks");
            }
            default -> throw new IllegalStateException("Unexpected test phase " + phase);
        }
    }

    private List<Block> plant(int cx, int width, int depth, boolean wet) {
        world.setChunkForceLoaded(cx, FIRST_CHUNK, true);
        world.getChunkAt(cx, FIRST_CHUNK);
        var blocks = new ArrayList<Block>();
        var farmland = (Farmland) Material.FARMLAND.createBlockData();
        farmland.setMoisture(wet ? 7 : 0);
        for (int x = 2; x < 2 + width; x++) {
            for (int z = 1; z < 1 + depth; z++) {
                Block block = world.getBlockAt((cx << 4) + x, Y, (FIRST_CHUNK << 4) + z);
                block.getRelative(0, -1, 0).setBlockData(farmland, false);
                block.setType(Material.WHEAT, false);
                blocks.add(block);
            }
        }
        return blocks;
    }

    private void unload(int cx) {
        world.setChunkForceLoaded(cx, FIRST_CHUNK, false);
        world.unloadChunkRequest(cx, FIRST_CHUNK);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void protectCrop(BlockGrowEvent event) {
        if (phase == 4 && event.getBlock().equals(wheat.getFirst())) event.setCancelled(true);
    }

    @EventHandler
    public void trackLoads(ChunkLoadEvent event) {
        if (StackWalker.getInstance().walk(frames -> frames.anyMatch(frame ->
            frame.getClassName().startsWith("io.github.henriquemichelini.dynamicbiomes.crops.growth.")
        ))) pluginLoads++;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void measure(ServerTickEndEvent event) throws IllegalAccessException {
        if (phase != 4) return;
        long checks = evaluatedField.getLong(scheduler);
        long writes = advancedField.getLong(scheduler);
        peakChecks = Math.max(peakChecks, (int) (checks - evaluated));
        peakWrites = Math.max(peakWrites, (int) (writes - advanced));
        evaluated = checks;
        advanced = writes;
    }

    private void finish() {
        long elapsedMillis = (System.nanoTime() - returnNanos) / 1_000_000;
        if (elapsedMillis > 5000 || evaluated != wheat.size() || advanced < 244
            || peakChecks > 16 || peakWrites > 16 || pluginLoads != 0
            || world.getPluginChunkTickets().containsKey(dynamicBiomes)) {
            throw new AssertionError("evaluated=%d advanced=%d peakChecks=%d peakWrites=%d loads=%d elapsedMs=%d"
                .formatted(evaluated, advanced, peakChecks, peakWrites, pluginLoads, elapsedMillis));
        }
        if (age(wheat.getFirst()) != 0 || age(wheat.get(1)) != 1) {
            throw new AssertionError("Catch-up modified the protected or stale crop");
        }
        getLogger().info("Dense crop return PASSED: %d evaluated, %d advanced, %d checks and %d writes at peak, %d ms"
            .formatted(evaluated, advanced, peakChecks, peakWrites, elapsedMillis));
        phase = -1;
        getServer().shutdown();
    }

    private static int age(Block block) {
        return ((Ageable) block.getBlockData()).getAge();
    }

    private static Field field(Object owner, String name) throws NoSuchFieldException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private void speed(int value) {
        world.setGameRule(GameRule.RANDOM_TICK_SPEED, value);
    }

    private void next() {
        phase++;
        elapsed = 0;
    }
}
