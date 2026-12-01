package io.github.henriquemichelini.dynamicbiomes.animals.temperature.infrastructure;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.application.AnimalTemperatureStressService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.function.Supplier;
import org.bukkit.World;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Animals;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class PaperAnimalTemperatureListener implements Listener {
    private static final int SWEEP_INTERVAL_TICKS = 600;
    private static final int ANIMALS_PER_TICK = 128;

    private final Supplier<List<World>> worlds;
    private final AnimalTemperatureStressService stressService;
    private final Queue<Animals> pendingAnimals = new ArrayDeque<>();
    private int ticksRemaining = SWEEP_INTERVAL_TICKS;

    public PaperAnimalTemperatureListener(Supplier<List<World>> worlds, AnimalTemperatureStressService stressService) {
        this.worlds = Objects.requireNonNull(worlds);
        this.stressService = Objects.requireNonNull(stressService);
    }

    @EventHandler
    public void onTickEnd(ServerTickEndEvent event) {
        if (--ticksRemaining == 0) {
            ticksRemaining = SWEEP_INTERVAL_TICKS;
            if (pendingAnimals.isEmpty()) {
                for (World world : worlds.get()) {
                    pendingAnimals.addAll(world.getEntitiesByClass(Animals.class));
                }
            }
        }

        for (int processed = 0; processed < ANIMALS_PER_TICK && !pendingAnimals.isEmpty(); processed++) {
            check(pendingAnimals.remove());
        }
    }

    private void check(Animals animal) {
        if (PaperAnimalMapper.kind(animal.getType()) == null
            || !animal.isTicking() || !animal.isValid() || animal.isDead()) {
            return;
        }

        stressService.assess(PaperAnimalMapper.position(animal))
            .ifPresent(stress -> applyDamage(animal, stress));
    }

    private static void applyDamage(Animals animal, AnimalTemperatureStress stress) {
        DamageType type = switch (stress.kind()) {
            case COLD -> DamageType.FREEZE;
            case HEAT -> DamageType.DRY_OUT;
        };
        animal.damage(stress.damage(), DamageSource.builder(type).build());
    }
}
