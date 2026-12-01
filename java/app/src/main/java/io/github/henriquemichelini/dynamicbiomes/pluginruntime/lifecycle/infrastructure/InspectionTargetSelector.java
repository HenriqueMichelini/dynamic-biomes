package io.github.henriquemichelini.dynamicbiomes.pluginruntime.lifecycle.infrastructure;

import java.util.Optional;
import java.util.function.Predicate;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

final class InspectionTargetSelector {
    private static final double MAX_DISTANCE = 5.0;
    private final Predicate<Entity> supportedAnimal;

    InspectionTargetSelector(Predicate<Entity> supportedAnimal) {
        this.supportedAnimal = supportedAnimal;
    }

    Optional<Target> select(Player player) {
        Location eye = player.getEyeLocation();
        Vector origin = eye.toVector();
        RayTraceResult block = player.rayTraceBlocks(MAX_DISTANCE, FluidCollisionMode.NEVER);
        RayTraceResult animal = eye.getWorld().rayTraceEntities(
            eye, eye.getDirection(), MAX_DISTANCE, 0.0, supportedAnimal
        );
        if (animal != null && (block == null
            || animal.getHitPosition().distanceSquared(origin) < block.getHitPosition().distanceSquared(origin))) {
            return Optional.of(new AnimalTarget(animal.getHitEntity()));
        }
        if (block != null) {
            return Optional.of(new BlockTarget(block.getHitBlock()));
        }
        return Optional.empty();
    }

    sealed interface Target permits BlockTarget, AnimalTarget {}

    record BlockTarget(Block block) implements Target {}

    record AnimalTarget(Entity entity) implements Target {}
}
