package io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicy;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.AnimalBreedingPolicyProvider;
import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.InvalidAnimalBreedingPolicyException;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

public final class YamlAnimalBreedingPolicyProvider implements AnimalBreedingPolicyProvider {
    private static final String ANIMALS_KEY = "animals";
    private static final String SEASONAL_CHANCES_KEY = "seasonal-chances";

    private final Map<AnimalKind, AnimalBreedingPolicy> policies;

    public YamlAnimalBreedingPolicyProvider(Path policyFile) {
        this(policyFile, seasonId -> {});
    }

    public YamlAnimalBreedingPolicyProvider(Path policyFile, Consumer<SeasonId> configuredSeason) {
        Map<?, ?> root = loadRoot(policyFile);
        boolean wrappedAnimals = root.containsKey(ANIMALS_KEY);
        Map<?, ?> animals = root;
        if (wrappedAnimals) {
            if (root.size() != 1) {
                throw new IllegalArgumentException("Only 'animals' is allowed at the root of " + policyFile
                    + " when using the animals mapping");
            }
            animals = requiredMap(root.get(ANIMALS_KEY), "animals in " + policyFile);
        }

        Map<AnimalKind, AnimalBreedingPolicy> loadedPolicies = new EnumMap<>(AnimalKind.class);
        for (Map.Entry<?, ?> entry : animals.entrySet()) {
            if (!(entry.getKey() instanceof String animalKey)) {
                throw new IllegalArgumentException("Animal breeding policy keys must be animal names");
            }
            AnimalKind animal = AnimalKind.fromPolicyKey(animalKey).orElseThrow(() ->
                new IllegalArgumentException("Unsupported animal breeding policy key: " + animalKey)
            );
            String context = "Invalid breeding policy for " + animalKey + " in " + policyFile + ": ";
            try {
                AnimalBreedingPolicy policy = parsePolicy(entry.getValue(), wrappedAnimals);
                policy.seasonalChances().keySet().forEach(configuredSeason);
                loadedPolicies.put(animal, policy);
            } catch (InvalidAnimalBreedingPolicyException exception) {
                throw new InvalidAnimalBreedingPolicyException(context + exception.getMessage(), exception);
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(context + exception.getMessage(), exception);
            }
        }
        this.policies = Map.copyOf(loadedPolicies);
    }

    @Override
    public Optional<AnimalBreedingPolicy> policyFor(AnimalKind animal) {
        return Optional.ofNullable(policies.get(animal));
    }

    private static AnimalBreedingPolicy parsePolicy(Object value, boolean wrappedAnimals) {
        Map<?, ?> seasonEntries = requiredMap(value, "Breeding policy");
        if (wrappedAnimals) {
            if (!seasonEntries.keySet().equals(Set.of(SEASONAL_CHANCES_KEY))) {
                throw new IllegalArgumentException("Breeding policy requires only 'seasonal-chances'. Found "
                    + seasonEntries.keySet());
            }
            seasonEntries = requiredMap(seasonEntries.get(SEASONAL_CHANCES_KEY), SEASONAL_CHANCES_KEY);
        }
        Map<SeasonId, Double> chances = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : seasonEntries.entrySet()) {
            if (!(entry.getKey() instanceof String seasonKey)) {
                throw new IllegalArgumentException("Breeding policy requires namespaced season keys");
            }
            if (!(entry.getValue() instanceof Number chance)) {
                throw new IllegalArgumentException("Breeding chance for " + seasonKey + " must be a number");
            }
            chances.put(new SeasonId(seasonKey), chance.doubleValue());
        }
        return new AnimalBreedingPolicy(chances);
    }

    private static Map<?, ?> requiredMap(Object value, String description) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException(description + " must be a mapping");
        }
        return map;
    }

    private static Map<?, ?> loadRoot(Path policyFile) {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (Reader reader = Files.newBufferedReader(policyFile)) {
            if (yaml.load(reader) instanceof Map<?, ?> root) {
                return root;
            }
            throw new IllegalArgumentException("Animal breeding policy must be a mapping: " + policyFile);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Unable to read animal breeding policy: " + policyFile, exception);
        } catch (YAMLException exception) {
            throw new IllegalArgumentException(
                "Invalid animal breeding policy YAML " + policyFile + ": " + exception.getMessage(), exception
            );
        }
    }
}
