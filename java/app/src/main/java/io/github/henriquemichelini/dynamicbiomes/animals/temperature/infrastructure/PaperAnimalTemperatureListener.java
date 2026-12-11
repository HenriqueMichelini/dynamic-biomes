package io.github.henriquemichelini.dynamicbiomes.animals.temperature.infrastructure;

import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ANIMAL_TEMPERATURE_BATCH;
import static io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Operation.ANIMAL_TEMPERATURE_CHECK;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.application.AnimalTemperatureStressService;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.application.AnimalTemperatureStressService.Sample;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry;
import io.github.henriquemichelini.dynamicbiomes.telemetry.Telemetry.Outcome;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.function.Consumer;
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
    private final Telemetry telemetry;
    private final Queue<Animals> pendingAnimals = new ArrayDeque<>();
    private int ticksRemaining = SWEEP_INTERVAL_TICKS;

    public PaperAnimalTemperatureListener(Supplier<List<World>> worlds, AnimalTemperatureStressService stressService) {
        this(worlds, stressService, Telemetry.disabled());
    }

    public PaperAnimalTemperatureListener(
        Supplier<List<World>> worlds, AnimalTemperatureStressService stressService, Telemetry telemetry
    ) {
        this.worlds = Objects.requireNonNull(worlds);
        this.stressService = Objects.requireNonNull(stressService);
        this.telemetry = Objects.requireNonNull(telemetry);
    }

    @EventHandler
    public void onTickEnd(ServerTickEndEvent event) {
        boolean startSweep = false;
        if (--ticksRemaining == 0) {
            ticksRemaining = SWEEP_INTERVAL_TICKS;
            startSweep = pendingAnimals.isEmpty();
        }
        if (!startSweep && pendingAnimals.isEmpty()) return;

        long started = telemetry.start(ANIMAL_TEMPERATURE_BATCH);
        boolean sampleBatch = telemetry.shouldLog(ANIMAL_TEMPERATURE_BATCH);
        Sample[] sample = telemetry.sampleDue(ANIMAL_TEMPERATURE_CHECK) ? new Sample[1] : null;
        Consumer<Sample> capture = sample == null ? null : value -> sample[0] = value;
        int processed = 0;
        Outcome outcome = Outcome.FAILED;
        telemetry.beginBatch();
        try {
            if (startSweep) {
                for (World world : worlds.get()) {
                    pendingAnimals.addAll(world.getEntitiesByClass(Animals.class));
                }
            }
            for (; processed < ANIMALS_PER_TICK && !pendingAnimals.isEmpty(); processed++) {
                check(pendingAnimals.remove(), capture);
                if (capture != null && sample[0] != null) capture = null;
            }
            outcome = Outcome.OBSERVED;
        } finally {
            telemetry.endBatch();
            telemetry.finish(ANIMAL_TEMPERATURE_BATCH, started, outcome);
        }
        if (sampleBatch) {
            telemetry.logSample(ANIMAL_TEMPERATURE_BATCH, outcome,
                "candidates=" + processed + " queued=" + pendingAnimals.size());
        }
        if (sample != null && sample[0] != null && telemetry.shouldLog(ANIMAL_TEMPERATURE_CHECK)) {
            logCheck(sample[0]);
        }
    }

    private void check(Animals animal, Consumer<Sample> capture) {
        if (PaperAnimalMapper.kind(animal.getType()) == null
            || !animal.isTicking() || !animal.isValid() || animal.isDead()) {
            return;
        }

        stressService.assess(PaperAnimalMapper.position(animal), capture)
            .ifPresent(stress -> applyDamage(animal, stress));
    }

    private void logCheck(Sample sample) {
        double damage = sample.result().map(AnimalTemperatureStress::damage).orElse(0.0);
        var risk = sample.risk().orElse(null);
        telemetry.logSample(ANIMAL_TEMPERATURE_CHECK,
            sample.result().isPresent() ? Outcome.DAMAGE_REQUESTED : Outcome.UNCHANGED,
            "temperature=" + sample.temperature() + " stress=" + (risk == null ? "none" : risk.kind())
                + " damageChance=" + (risk == null ? 0.0 : risk.chance())
                + " damageIfTriggered=" + (risk == null ? 0.0 : risk.damage()) + " requestedDamage=" + damage);
    }

    private static void applyDamage(Animals animal, AnimalTemperatureStress stress) {
        DamageType type = switch (stress.kind()) {
            case COLD -> DamageType.FREEZE;
            case HEAT -> DamageType.DRY_OUT;
        };
        animal.damage(stress.damage(), DamageSource.builder(type).build());
    }
}
