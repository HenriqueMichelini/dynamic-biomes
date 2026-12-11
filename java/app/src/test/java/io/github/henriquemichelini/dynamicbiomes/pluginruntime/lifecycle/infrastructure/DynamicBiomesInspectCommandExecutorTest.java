package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class DynamicBiomesInspectCommandExecutorTest {
    @Test
    void chatAndHudUseTheFirstSupportedBlockDiagnostic() {
        RecordingSender sender = RecordingSender.playerLookingAt(Material.WHEAT);
        RecordingDiagnostic first = new RecordingDiagnostic(false, "first");
        RecordingDiagnostic second = new RecordingDiagnostic(true, "second");
        RecordingDiagnostic third = new RecordingDiagnostic(true, "third");
        var diagnostics = new BlockInspectionDiagnostics(List.of(first.route(), second.route(), third.route()));
        DynamicBiomesInspectCommandExecutor command = sender.command(diagnostics);

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "inspect" }
        );

        assertTrue(handled);
        assertEquals(List.of("Target block: WHEAT", "second"), sender.messages);
        assertEquals(Optional.of(Component.text("second")), diagnostics.hudSummary(RecordingSender.block(Material.WHEAT)));
        assertEquals(2, first.supportChecks);
        assertEquals(2, second.supportChecks);
        assertEquals(0, third.supportChecks);
        assertEquals(0, first.chatCalls);
        assertEquals(1, second.chatCalls);
        assertEquals(0, third.chatCalls);
        assertEquals(0, first.hudCalls);
        assertEquals(1, second.hudCalls);
        assertEquals(0, third.hudCalls);
    }

    @Test
    void identifiesSupportedTargetsWhenNoDiagnosticApplies() {
        RecordingSender sender = RecordingSender.playerLookingAt(Material.STONE);
        DynamicBiomesInspectCommandExecutor command =
            sender.command(List.of(new RecordingDiagnostic(false, "ignored").route()));

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "inspect" }
        );

        assertTrue(handled);
        assertEquals(
            List.of(
                "Target block: STONE",
                "Inspection: target must be a supported ore, crop, or farm animal"
            ),
            sender.messages
        );
    }

    @Test
    void identifiesSupportedTargetsWhenLookingAtEmptySpace() {
        RecordingSender sender = RecordingSender.playerLookingAt(null);
        RecordingDiagnostic diagnostic = new RecordingDiagnostic(true, "handled");
        DynamicBiomesInspectCommandExecutor command =
            sender.command(List.of(diagnostic.route()));

        assertTrue(command.onCommand(sender.commandSender(), null, "db", new String[] { "inspect" }));
        assertEquals(
            List.of("Target block: none", "Inspection: target must be a supported ore, crop, or farm animal"),
            sender.messages
        );
        assertEquals(0, diagnostic.chatCalls);
        assertTrue(sender.animals.isEmpty());
    }

    @Test
    void rejectsConsoleSendersWithoutInspecting() {
        RecordingSender sender = RecordingSender.console();
        RecordingDiagnostic diagnostic = new RecordingDiagnostic(true, "handled");
        DynamicBiomesInspectCommandExecutor command =
            sender.command(List.of(diagnostic.route()));

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "inspect" }
        );

        assertTrue(handled);
        assertEquals(
            List.of("This command can only be used by a player."),
            sender.messages
        );
        assertEquals(0, diagnostic.chatCalls);
        assertTrue(sender.animals.isEmpty());
    }

    @Test
    void recordsInspectedAndUnavailableTargetsForValidPlayerRequests() {
        var clock = new AtomicLong();
        var telemetry = new Telemetry(clock::incrementAndGet, Logger.getAnonymousLogger());
        telemetry.configure(true, false);
        var block = new BlockInspectionDiagnostics.Diagnostic(material -> material == Material.WHEAT,
            (sender, target) -> sender.sendMessage("crop"), target -> Optional.empty());
        var diagnostics = new BlockInspectionDiagnostics(List.of(block));

        for (RecordingSender sender : List.of(RecordingSender.playerLookingAt(Material.WHEAT),
            RecordingSender.playerLookingAt(Material.STONE), RecordingSender.playerLookingAt(null),
            RecordingSender.console())) {
            var command = sender.command(diagnostics, telemetry);
            assertTrue(command.onCommand(sender.commandSender(), null, "db", new String[] {"inspect"}));
        }

        var inspection = telemetry.snapshot().measurements().stream()
            .filter(measurement -> measurement.operation() == Operation.INSPECT_COMMAND).findFirst().orElseThrow();
        assertEquals(3, inspection.total());
        assertEquals(1L, inspection.outcomes().get(Outcome.OBSERVED));
        assertEquals(2L, inspection.outcomes().get(Outcome.UNAVAILABLE));
        assertEquals(1, inspection.timingSamples());
    }

    @Test
    void recordsAndPropagatesAnUnexpectedDiagnosticFailure() {
        var telemetry = new Telemetry(() -> 0L, Logger.getAnonymousLogger());
        telemetry.configure(true, false);
        var failure = new IllegalStateException("diagnostic failed");
        var block = new BlockInspectionDiagnostics.Diagnostic(material -> true, (sender, target) -> {
            throw failure;
        }, target -> Optional.empty());
        var sender = RecordingSender.playerLookingAt(Material.WHEAT);
        var command = sender.command(new BlockInspectionDiagnostics(List.of(block)), telemetry);

        assertSame(failure, assertThrows(IllegalStateException.class,
            () -> command.onCommand(sender.commandSender(), null, "db", new String[] {"inspect"})));
        var inspection = telemetry.snapshot().measurements().stream()
            .filter(measurement -> measurement.operation() == Operation.INSPECT_COMMAND).findFirst().orElseThrow();
        assertEquals(1L, inspection.outcomes().get(Outcome.FAILED));
    }

    @ParameterizedTest
    @EnumSource(value = EntityType.class, names = {"COW", "SHEEP", "PIG", "CHICKEN"})
    void animalInFrontOfCropWinsAndOtherEntitiesAreIgnored(EntityType species) {
        RecordingSender sender = RecordingSender.playerLookingAt(
            Material.WHEAT, 4, new EntityHit(EntityType.ZOMBIE, 1), new EntityHit(species, 3)
        );
        RecordingDiagnostic block = new RecordingDiagnostic(true, "crop");

        assertTrue(sender.command(List.of(block.route())).onCommand(
            sender.commandSender(), null, "db", new String[] {"inspect"}
        ));

        assertEquals(List.of(species), sender.animals);
        assertEquals(0, block.chatCalls);
    }

    @ParameterizedTest
    @ValueSource(doubles = {3.0, 4.0})
    void firstBlockOccludesAnAnimalAtTheSameDistanceOrFarther(double distance) {
        RecordingSender sender = RecordingSender.playerLookingAt(
            Material.STONE, 3, new EntityHit(EntityType.COW, distance)
        );
        assertTrue(sender.command(List.of()).onCommand(
            sender.commandSender(), null, "db", new String[] {"inspect"}
        ));

        assertEquals("Target block: STONE", sender.messages.getFirst());
        assertTrue(sender.animals.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(doubles = {5.0, 5.01})
    void animalHitMustBeWithinFiveBlocks(double distance) {
        RecordingSender sender = RecordingSender.playerLookingAt(
            null, 0, new EntityHit(EntityType.COW, distance)
        );
        assertTrue(sender.command(List.of()).onCommand(
            sender.commandSender(), null, "db", new String[] {"inspect"}
        ));

        assertEquals(distance <= 5 ? List.of(EntityType.COW) : List.of(), sender.animals);
    }

    @ParameterizedTest
    @EnumSource(value = Material.class, names = {"WHEAT", "CARROTS", "POTATOES", "BEETROOTS", "IRON_ORE"})
    void blockDiagnosticsStillReceiveTargetsThroughIgnoredEntities(Material material) {
        RecordingSender sender = RecordingSender.playerLookingAt(
            material, 4, new EntityHit(EntityType.ARMOR_STAND, 2)
        );
        var diagnostic = new BlockInspectionDiagnostics.Diagnostic(
            type -> type == material,
            (recipient, block) -> {
                assertEquals(material, block.getType());
                recipient.sendMessage("diagnostic");
            },
            block -> Optional.of(Component.text("diagnostic"))
        );
        assertTrue(sender.command(List.of(diagnostic)).onCommand(
            sender.commandSender(), null, "db", new String[] {"inspect"}
        ));

        assertEquals(List.of("Target block: " + material, "diagnostic"), sender.messages);
        assertTrue(sender.animals.isEmpty());
    }

    private record EntityHit(EntityType type, double distance) {
        private RayTraceResult result(Vector eye) {
            Entity entity = (Entity) Proxy.newProxyInstance(
                Entity.class.getClassLoader(), new Class<?>[] {Entity.class},
                (proxy, method, arguments) -> method.getName().equals("getType") ? type : null
            );
            return new RayTraceResult(eye.clone().add(new Vector(0, 0, distance)), entity);
        }
    }

    private static final class RecordingDiagnostic {
        private final boolean supported;
        private final String message;
        private int supportChecks;
        private int chatCalls;
        private int hudCalls;

        private RecordingDiagnostic(boolean supported, String message) {
            this.supported = supported;
            this.message = message;
        }

        private BlockInspectionDiagnostics.Diagnostic route() {
            return new BlockInspectionDiagnostics.Diagnostic(material -> {
                supportChecks++;
                return supported;
            }, (sender, block) -> {
                chatCalls++;
                sender.sendMessage(message);
            }, block -> {
                hudCalls++;
                return Optional.of(Component.text(message));
            });
        }
    }

    private static final class RecordingSender {
        private final List<String> messages = new ArrayList<>();
        private final List<EntityType> animals = new ArrayList<>();
        private CommandSender commandSender;

        private DynamicBiomesInspectCommandExecutor command(
            List<BlockInspectionDiagnostics.Diagnostic> blockDiagnostics
        ) {
            return command(new BlockInspectionDiagnostics(blockDiagnostics));
        }

        private DynamicBiomesInspectCommandExecutor command(BlockInspectionDiagnostics blockDiagnostics) {
            return command(blockDiagnostics, Telemetry.disabled());
        }

        private DynamicBiomesInspectCommandExecutor command(BlockInspectionDiagnostics blockDiagnostics, Telemetry telemetry) {
            return new DynamicBiomesInspectCommandExecutor(
                new InspectionTargetSelector(entity -> PaperAnimalMapper.kind(entity.getType()) != null),
                blockDiagnostics, (sender, animal) -> animals.add(animal.getType()), telemetry
            );
        }

        private static RecordingSender playerLookingAt(Material material) {
            return playerLookingAt(material, 4);
        }

        private static RecordingSender playerLookingAt(Material material, double blockDistance, EntityHit... hits) {
            RecordingSender sender = new RecordingSender();
            Vector eye = new Vector(20, 65.6, 40);
            Block block = material == null ? null : block(material);
            World world = (World) Proxy.newProxyInstance(
                World.class.getClassLoader(), new Class<?>[] {World.class},
                (proxy, method, arguments) -> {
                    if (!method.getName().equals("rayTraceEntities")) {
                        return defaultValue(method.getReturnType());
                    }
                    assertEquals(eye, ((Location) arguments[0]).toVector());
                    assertEquals(new Vector(0, 0, 1), arguments[1]);
                    assertEquals(5.0, arguments[2]);
                    assertEquals(0.0, arguments[3]);
                    @SuppressWarnings("unchecked")
                    Predicate<Entity> filter = (Predicate<Entity>) arguments[4];
                    return Arrays.stream(hits)
                        .filter(hit -> hit.distance() <= (double) arguments[2])
                        .sorted(Comparator.comparingDouble(EntityHit::distance))
                        .map(hit -> hit.result(eye))
                        .filter(hit -> filter.test(hit.getHitEntity()))
                        .findFirst().orElse(null);
                }
            );
            Player player = (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[] { Player.class },
                (proxy, method, arguments) -> {
                    if (method.getName().equals("sendMessage")) {
                        sender.recordMessages(arguments);
                    }
                    if (method.getName().equals("getEyeLocation")) {
                        return eye.toLocation(world);
                    }
                    if (method.getName().equals("getWorld")) {
                        return world;
                    }
                    if (method.getName().equals("rayTraceBlocks")) {
                        assertEquals(5.0, ((Number) arguments[0]).doubleValue());
                        assertEquals(FluidCollisionMode.NEVER, arguments[1]);
                        return block == null ? null : new RayTraceResult(
                            eye.clone().add(new Vector(0, 0, blockDistance)), block, BlockFace.NORTH
                        );
                    }
                    return defaultValue(method.getReturnType());
                }
            );
            sender.commandSender = player;
            return sender;
        }

        private static RecordingSender console() {
            RecordingSender sender = new RecordingSender();
            sender.commandSender = (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(),
                new Class<?>[] { CommandSender.class },
                (proxy, method, arguments) -> {
                    if (method.getName().equals("sendMessage")) {
                        sender.recordMessages(arguments);
                    }
                    return defaultValue(method.getReturnType());
                }
            );
            return sender;
        }

        CommandSender commandSender() {
            return commandSender;
        }

        private void recordMessages(Object[] arguments) {
            if (arguments == null) {
                return;
            }
            for (Object argument : arguments) {
                if (argument instanceof String message) {
                    messages.add(message);
                } else if (argument instanceof String[] messageArray) {
                    messages.addAll(List.of(messageArray));
                }
            }
        }

        private static Block block(Material material) {
            return (Block) Proxy.newProxyInstance(
                Block.class.getClassLoader(),
                new Class<?>[] { Block.class },
                (proxy, method, arguments) -> {
                    if (method.getName().equals("getType")) {
                        return material;
                    }
                    return defaultValue(method.getReturnType());
                }
            );
        }

        private static Object defaultValue(Class<?> returnType) {
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == int.class) {
                return 0;
            }
            return null;
        }
    }
}
