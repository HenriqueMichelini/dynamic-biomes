package io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

public final class PaperAnimalMapper {
    private PaperAnimalMapper() {}

    public static AnimalKind kind(EntityType type) {
        return switch (type) {
            case COW -> AnimalKind.COW;
            case SHEEP -> AnimalKind.SHEEP;
            case PIG -> AnimalKind.PIG;
            case CHICKEN -> AnimalKind.CHICKEN;
            default -> null;
        };
    }

    public static BlockPosition position(Entity entity) {
        Location location = entity.getLocation();
        return new BlockPosition(
            new WorldReference(entity.getWorld().getUID()),
            location.getBlockX(),
            location.getBlockY(),
            location.getBlockZ()
        );
    }
}
