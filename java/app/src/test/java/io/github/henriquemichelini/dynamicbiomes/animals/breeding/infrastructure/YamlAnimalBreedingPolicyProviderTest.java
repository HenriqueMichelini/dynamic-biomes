package io.github.henriquemichelini.dynamicbiomes.animals.breeding.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.henriquemichelini.dynamicbiomes.animals.breeding.domain.InvalidAnimalBreedingPolicyException;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.error.MarkedYAMLException;

class YamlAnimalBreedingPolicyProviderTest {
    @TempDir
    Path tempDirectory;

    @Test
    void loadsExplicitAnimalAndSeasonPolicies() throws IOException {
        YamlAnimalBreedingPolicyProvider provider = load("""
            cow:
              minecraft:winter: 0.4
              server:dry-season: 0
            chicken:
              minecraft:winter: 0.8
            """);

        SeasonId winter = new SeasonId("minecraft:winter");
        var cowPolicy = provider.policyFor(AnimalKind.COW).orElseThrow();

        assertEquals(0, cowPolicy.offspringCount(winter, 1.0, () -> 0.5));
        assertEquals(0, cowPolicy.offspringCount(new SeasonId("server:dry-season"), 1.0, () -> 0.0));
        assertEquals(1, cowPolicy.offspringCount(new SeasonId("minecraft:spring"), 1.0, () -> 0.5));
        assertEquals(1, provider.policyFor(AnimalKind.CHICKEN).orElseThrow().offspringCount(winter, 1.0, () -> 0.5));
        assertTrue(provider.policyFor(AnimalKind.SHEEP).isEmpty());
    }

    @Test
    void loadsAnEmptyPolicyAsNeutral() throws IOException {
        YamlAnimalBreedingPolicyProvider provider = load("{}");

        for (AnimalKind animal : AnimalKind.values()) {
            assertTrue(provider.policyFor(animal).isEmpty());
        }
    }

    @Test
    void loadsCanonicalChancesAndReportsConfiguredSeasons() throws IOException {
        Path policyFile = Files.writeString(tempDirectory.resolve("animal-breeding.yml"), """
            animals:
              cow:
                seasonal-chances:
                  minecraft:winter: 0.4
              sheep:
                seasonal-chances: {}
            """);
        var configuredSeasons = new ArrayList<SeasonId>();
        var provider = new YamlAnimalBreedingPolicyProvider(policyFile, configuredSeasons::add);
        SeasonId winter = new SeasonId("minecraft:winter");
        SeasonId spring = new SeasonId("minecraft:spring");

        assertEquals(List.of(winter), configuredSeasons);
        assertEquals(0.4, provider.policyFor(AnimalKind.COW).orElseThrow().seasonalChances().get(winter));
        assertEquals(1, provider.policyFor(AnimalKind.COW).orElseThrow().offspringCount(spring, 1.0, () -> 0.5));
        assertEquals(1, provider.policyFor(AnimalKind.SHEEP).orElseThrow().offspringCount(winter, 1.0, () -> 0.5));
        assertTrue(provider.policyFor(AnimalKind.PIG).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
        "COW,     1.00, 0.96, 1.00, 0.98",
        "SHEEP,   0.92, 0.90, 1.00, 0.98",
        "PIG,     1.00, 0.95, 0.97, 1.00",
        "CHICKEN, 1.00, 1.00, 0.97, 0.92"
    })
    void bundledPolicyDefinesAllFourSeasonalChances(
        AnimalKind animal, double spring, double summer, double autumn, double winter
    ) throws Exception {
        var resource = getClass().getClassLoader().getResource("animal-breeding.yml");
        assertNotNull(resource);
        var provider = new YamlAnimalBreedingPolicyProvider(Path.of(resource.toURI()));

        assertEquals(Map.of(
            new SeasonId("minecraft:spring"), spring,
            new SeasonId("minecraft:summer"), summer,
            new SeasonId("minecraft:autumn"), autumn,
            new SeasonId("minecraft:winter"), winter
        ), provider.policyFor(animal).orElseThrow().seasonalChances());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "animals: {}\ncow: {}",
        "animals: []",
        "animals: {cow: {minecraft:winter: 0.5}}",
        "animals: {cow: {seasonal-chances: {}, minecraft:winter: 0.5}}",
        "animals: {cow: {seasonal-chances: null}}",
        "animals: {cow: {seasonal-chances: {minecraft:winter: '0.5'}}}",
        "animals: {cow: {seasonal-chances: {minecraft:winter: 0.5, minecraft:winter: 0.7}}}",
        "animals: {villager: {seasonal-chances: {}}}"
    })
    void rejectsInvalidCanonicalPolicies(String yaml) throws IOException {
        assertThrows(IllegalArgumentException.class, () -> load(yaml));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "[]",
        "villager: {minecraft:winter: 0.5}",
        "cow: 0.5",
        "cow: {winter: 0.5}",
        "cow: {minecraft:winter: '0.5'}",
        "cow: {minecraft:winter: 1.1}",
        "cow: {minecraft:winter: .nan}",
        "cow: {minecraft:winter: null}",
        "cow: {}\ncow: {}",
        "cow:\n  minecraft:winter: 0.5\n  minecraft:winter: 0.7"
    })
    void rejectsInvalidPoliciesAtConstruction(String yaml) throws IOException {
        Path policyFile = Files.writeString(tempDirectory.resolve("animal-breeding.yml"), yaml);

        assertThrows(IllegalArgumentException.class, () -> new YamlAnimalBreedingPolicyProvider(policyFile));
    }

    @Test
    void identifiesTheFileAndAnimalWhenASeasonChanceIsOutOfRange() throws IOException {
        Path policyFile = Files.writeString(tempDirectory.resolve("animal-breeding.yml"), """
            cow: {minecraft:spring: 1.0}
            chicken: {minecraft:spring: 1.1}
            """);

        var exception = assertThrows(
            InvalidAnimalBreedingPolicyException.class, () -> new YamlAnimalBreedingPolicyProvider(policyFile)
        );

        String reason = "Breeding chance for minecraft:spring must be within [0.0, 1.0]";
        var cause = assertInstanceOf(InvalidAnimalBreedingPolicyException.class, exception.getCause());
        assertEquals("Invalid breeding policy for chicken in " + policyFile + ": " + reason, exception.getMessage());
        assertEquals(reason, cause.getMessage());
    }

    @Test
    void identifiesTheFileAndAnimalAndSeasonWhenAChanceIsNotNumeric() throws IOException {
        Path policyFile = Files.writeString(tempDirectory.resolve("animal-breeding.yml"), """
            chicken:
              minecraft:spring: 1.0
              minecraft:winter: high
            """);

        var exception = assertThrows(IllegalArgumentException.class, () -> new YamlAnimalBreedingPolicyProvider(policyFile));

        assertEquals("Invalid breeding policy for chicken in " + policyFile
            + ": Breeding chance for minecraft:winter must be a number", exception.getMessage());
    }

    @Test
    void reportsTheParserLocationForMalformedYaml() throws IOException {
        Path policyFile = Files.writeString(tempDirectory.resolve("animal-breeding.yml"), "cow: [");

        var exception = assertThrows(IllegalArgumentException.class, () -> new YamlAnimalBreedingPolicyProvider(policyFile));

        assertTrue(exception.getMessage().contains(policyFile.toString()));
        assertTrue(exception.getMessage().contains("line 1, column"));
        assertInstanceOf(MarkedYAMLException.class, exception.getCause());
    }

    private YamlAnimalBreedingPolicyProvider load(String yaml) throws IOException {
        Path policyFile = Files.writeString(tempDirectory.resolve("animal-breeding.yml"), yaml);
        return new YamlAnimalBreedingPolicyProvider(policyFile);
    }
}
