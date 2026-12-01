package io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain;

public final class InvalidAnimalBreedingPolicyException extends IllegalArgumentException {
    public InvalidAnimalBreedingPolicyException(String message) {
        super(message);
    }

    public InvalidAnimalBreedingPolicyException(String message, Throwable cause) {
        super(message, cause);
    }
}
