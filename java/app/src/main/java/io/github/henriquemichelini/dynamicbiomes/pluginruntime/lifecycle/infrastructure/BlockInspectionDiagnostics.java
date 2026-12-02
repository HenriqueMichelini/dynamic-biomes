package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;

record BlockInspectionDiagnostics(List<Diagnostic> entries) {
    BlockInspectionDiagnostics {
        entries = List.copyOf(entries);
    }

    Optional<Diagnostic> firstMatch(Material material) {
        for (Diagnostic diagnostic : entries) {
            if (diagnostic.supports().test(material)) {
                return Optional.of(diagnostic);
            }
        }
        return Optional.empty();
    }

    Optional<Component> hudSummary(Block block) {
        return firstMatch(block.getType()).flatMap(diagnostic -> diagnostic.hud().apply(block));
    }

    record Diagnostic(
        Predicate<Material> supports,
        BiConsumer<CommandSender, Block> chat,
        Function<Block, Optional<Component>> hud
    ) {}
}
