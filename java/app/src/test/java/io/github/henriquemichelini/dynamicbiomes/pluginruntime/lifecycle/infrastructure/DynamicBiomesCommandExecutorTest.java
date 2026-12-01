package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.junit.jupiter.api.Test;

class DynamicBiomesCommandExecutorTest {
    @Test
    void routesSeasonSubcommandToSeasonExecutor() {
        RecordingSender sender = new RecordingSender();
        RecordingCommandExecutor seasonExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor biomeExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor inspectExecutor = new RecordingCommandExecutor();
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            seasonExecutor,
            biomeExecutor,
            inspectExecutor,
            new RecordingCommandExecutor(),
            new RecordingCommandExecutor(),
            () -> true
        );

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "season" }
        );

        assertTrue(handled);
        assertEquals(1, seasonExecutor.callCount);
        assertEquals(0, biomeExecutor.callCount);
        assertEquals(0, inspectExecutor.callCount);
        assertEquals(List.of("season"), List.of(seasonExecutor.args));
    }

    @Test
    void routesBiomeSubcommandToBiomeExecutor() {
        RecordingSender sender = new RecordingSender();
        RecordingCommandExecutor seasonExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor biomeExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor inspectExecutor = new RecordingCommandExecutor();
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            seasonExecutor,
            biomeExecutor,
            inspectExecutor,
            new RecordingCommandExecutor(),
            new RecordingCommandExecutor(),
            () -> true
        );

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "biome" }
        );

        assertTrue(handled);
        assertEquals(0, seasonExecutor.callCount);
        assertEquals(1, biomeExecutor.callCount);
        assertEquals(0, inspectExecutor.callCount);
        assertEquals(List.of("biome"), List.of(biomeExecutor.args));
    }

    @Test
    void routesInspectSubcommandToInspectExecutor() {
        RecordingSender sender = new RecordingSender();
        RecordingCommandExecutor seasonExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor biomeExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor inspectExecutor = new RecordingCommandExecutor();
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            seasonExecutor,
            biomeExecutor,
            inspectExecutor,
            new RecordingCommandExecutor(),
            new RecordingCommandExecutor(),
            () -> true
        );

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "inspect" }
        );

        assertTrue(handled);
        assertEquals(0, seasonExecutor.callCount);
        assertEquals(0, biomeExecutor.callCount);
        assertEquals(1, inspectExecutor.callCount);
        assertEquals(List.of("inspect"), List.of(inspectExecutor.args));
    }

    @Test
    void sendsUsageForUnknownSubcommands() {
        RecordingSender sender = new RecordingSender();
        RecordingCommandExecutor seasonExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor biomeExecutor = new RecordingCommandExecutor();
        RecordingCommandExecutor inspectExecutor = new RecordingCommandExecutor();
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            seasonExecutor,
            biomeExecutor,
            inspectExecutor,
            new RecordingCommandExecutor(),
            new RecordingCommandExecutor(),
            () -> true
        );

        boolean handled = command.onCommand(
            sender.commandSender(),
            null,
            "dynamicbiomes",
            new String[] { "help" }
        );

        assertTrue(handled);
        assertEquals(
            List.of("Usage: /dynamicbiomes <season|biome|inspect>"),
            sender.messages
        );
        assertEquals(0, seasonExecutor.callCount);
        assertEquals(0, biomeExecutor.callCount);
        assertEquals(0, inspectExecutor.callCount);
    }

    @Test
    void onlyAuthorizedReloadWithoutExtraArgumentsInvokesTheAction() {
        RecordingSender player = new RecordingSender();
        RecordingSender operator = new RecordingSender();
        operator.mayReload = true;
        RecordingCommandExecutor handler = new RecordingCommandExecutor();
        AtomicInteger reloads = new AtomicInteger();
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            handler,
            handler,
            handler,
            handler,
            handler,
            () -> reloads.incrementAndGet() == 1
        );

        command.onCommand(player.commandSender(), null, "db", new String[] { "reload" });
        command.onCommand(operator.commandSender(), null, "db", new String[] { "reload", "extra" });
        command.onCommand(operator.commandSender(), null, "db", new String[] { "RELOAD" });
        command.onCommand(operator.commandSender(), null, "db", new String[] { "reload" });

        assertEquals(2, reloads.get());
        assertEquals(0, handler.callCount);
        assertEquals(List.of("You do not have permission to reload DynamicBiomes."), player.messages);
        assertEquals(
            List.of(
                "Usage: /dynamicbiomes reload",
                "DynamicBiomes configuration reloaded.",
                "DynamicBiomes reload failed. See the server log for details."
            ),
            operator.messages
        );
    }

    @Test
    void diagnosticsRequireTheirOwnPermissionAndAcceptNoExtraArguments() {
        RecordingSender reloadAdmin = new RecordingSender();
        reloadAdmin.mayReload = true;
        RecordingSender diagnosticsAdmin = new RecordingSender();
        diagnosticsAdmin.mayDiagnose = true;
        RecordingCommandExecutor handler = new RecordingCommandExecutor();
        RecordingCommandExecutor diagnostics = new RecordingCommandExecutor();
        DynamicBiomesCommandExecutor command = new DynamicBiomesCommandExecutor(
            handler, handler, handler, handler, diagnostics, () -> true
        );

        command.onCommand(reloadAdmin.commandSender(), null, "db", new String[] { "diagnostics" });
        command.onCommand(diagnosticsAdmin.commandSender(), null, "db", new String[] { "diagnostics", "extra" });
        command.onCommand(diagnosticsAdmin.commandSender(), null, "db", new String[] { "DIAGNOSTICS" });

        assertEquals(1, diagnostics.callCount);
        assertEquals(0, handler.callCount);
        assertEquals(
            List.of("You do not have permission to view DynamicBiomes diagnostics."),
            reloadAdmin.messages
        );
        assertEquals(List.of("Usage: /dynamicbiomes diagnostics"), diagnosticsAdmin.messages);
    }

    private static final class RecordingCommandExecutor implements TabExecutor {
        private int callCount;
        private String[] args;

        @Override
        public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
        ) {
            callCount++;
            this.args = args;
            return true;
        }

        @Override
        public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
            return List.of();
        }
    }

    private static final class RecordingSender {
        private final List<String> messages = new ArrayList<>();
        private boolean mayReload;
        private boolean mayDiagnose;

        CommandSender commandSender() {
            return (CommandSender) Proxy.newProxyInstance(
                CommandSender.class.getClassLoader(),
                new Class<?>[] { CommandSender.class },
                (proxy, method, arguments) -> {
                    if (method.getName().equals("hasPermission")) {
                        return (mayReload && "dynamicbiomes.admin.reload".equals(arguments[0]))
                            || (mayDiagnose && "dynamicbiomes.admin.diagnostics".equals(arguments[0]));
                    }
                    if (method.getName().equals("sendMessage")) {
                        recordMessages(arguments);
                    }
                    return defaultValue(method.getReturnType());
                }
            );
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
