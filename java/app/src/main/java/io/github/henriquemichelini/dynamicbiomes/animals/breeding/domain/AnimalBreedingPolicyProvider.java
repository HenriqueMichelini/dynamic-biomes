package io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain;

import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import java.util.Optional;

public interface AnimalBreedingPolicyProvider {
    Optional<AnimalBreedingPolicy> policyFor(AnimalKind animal);
}
