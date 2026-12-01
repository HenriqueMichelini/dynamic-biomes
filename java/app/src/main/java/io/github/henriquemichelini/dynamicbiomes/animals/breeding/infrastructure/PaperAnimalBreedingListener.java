package io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.application.AnimalBreedingService;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityBreedEvent;

public final class PaperAnimalBreedingListener implements Listener {
    private final AnimalBreedingService breedingService;
    private final Consumer<Runnable> nextTick;

    public PaperAnimalBreedingListener(AnimalBreedingService breedingService, Consumer<Runnable> nextTick) {
        this.breedingService = Objects.requireNonNull(breedingService);
        this.nextTick = Objects.requireNonNull(nextTick);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityBreed(EntityBreedEvent event) {
        if (event.isCancelled()) {
            return;
        }

        EntityType childType = event.getEntityType();
        if (event.getMother().getType() != childType || event.getFather().getType() != childType) {
            return;
        }

        AnimalKind animal = PaperAnimalMapper.kind(childType);
        if (animal == null || !wasPlayerFed(event)) {
            return;
        }

        int offspring = breedingService.offspringCount(animal, PaperAnimalMapper.position(event.getMother()));
        if (offspring == 0) {
            event.setCancelled(true);
        } else if (offspring == 2) {
            // The vanilla child enters the world after the breed event finishes.
            nextTick.accept(() -> spawnTwinAfterVanillaBirth(event, childType));
        }
    }

    private static void spawnTwinAfterVanillaBirth(EntityBreedEvent event, EntityType type) {
        LivingEntity child = event.getEntity();
        if (event.isCancelled() || !child.isValid() || child.isDead()) {
            return;
        }

        Location location = child.getLocation();
        child.getWorld().spawnEntity(location, type, SpawnReason.BREEDING, sibling -> {
            ((Ageable) sibling).setBaby();
            if (child instanceof Sheep original && sibling instanceof Sheep twin) {
                twin.setColor(original.getColor());
            }
        });
    }

    private static boolean wasPlayerFed(EntityBreedEvent event) {
        LivingEntity breeder = event.getBreeder();
        if (breeder != null && !(breeder instanceof Player)) {
            return false;
        }

        return (breeder != null && event.getBredWith() != null)
            || hasStoredFeeder(event.getMother()) || hasStoredFeeder(event.getFather());
    }

    private static boolean hasStoredFeeder(LivingEntity parent) {
        // Paper retains the feeder UUID when the player or breeding item is unavailable.
        return parent instanceof Animals animal && animal.getBreedCause() != null;
    }
}
