# Animal domain handoff

This handoff records the original seasonal breeding implementation and its
Paper trials. The current animal domain adds local biome climate to breeding,
bonus offspring, temperature damage, and death drops. See [Architecture §18.5](../ARCHITECTURE.md#185-trees-and-animals)
for the current rules.

Reviewed on 2026-12-01 at `main` commit `6bda30d222de123cfcec8a5caf050f3fe57ecf08`.
The documented animal feature is already implemented and wired into Paper.
Operators can configure seasonal breeding chances for player-fed cows, sheep,
pigs, and chickens. The bundled configuration leaves breeding vanilla.
The architecture and checked-in goal cards specify no further animal capability,
and the GitHub open-issue query returned no results.
[Architecture §18.5](../ARCHITECTURE.md#185-trees-and-animals) ·
[Goal cards](implementation/) ·
[Project issues](https://github.com/HenriqueMichelini/dynamic-biomes/issues)

## Original seasonal breeding implementation

- **Animal identity and policy.** `AnimalKind` supports the exact YAML keys
  `cow`, `sheep`, `pig`, and `chicken`. `AnimalBreedingPolicy` stores immutable
  chances by `SeasonId` and accepts finite numbers from 0 to 1. An omitted season
  or a chance of 1 allows the Paper event to continue. A chance of 0 always
  denies it. Intermediate chances allow it when the supplied roll is strictly
  below the chance. Only intermediate chances draw a roll.
  [AnimalKind](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/animals/identity/domain/AnimalKind.java#L5) ·
  [AnimalBreedingPolicy](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/domain/AnimalBreedingPolicy.java#L7)
- **Use-case orchestration.** `AnimalBreedingService` looks up the animal policy
  through the typed `AnimalBreedingPolicyProvider` port. An absent policy allows
  breeding without querying the season or drawing a roll. A present policy
  uses the current shared season at event time. The service has no position or
  world input, so a configured animal-season rule applies across worlds and
  biomes.
  [AnimalBreedingPolicyProvider](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/domain/AnimalBreedingPolicyProvider.java#L5) ·
  [AnimalBreedingService](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/application/AnimalBreedingService.java#L25)
- **Paper eligibility and effect.** The listener handles uncancelled
  `EntityBreedEvent` events with a player breeder and a non-null breeding item.
  Both parents must match the child's supported type. A denial cancels the
  event. On allowance the listener leaves the event alone, including its
  experience value. On local Paper build `1.21.4-232-12d8fe0`,
  `Animal.mobInteract` uses the food before entering love mode, and
  `Animal.spawnChildFromBreeding` handles event cancellation by resetting love
  on both parents and returning before the offspring and experience spawn.
  This follows from inspecting the server bytecode.
  [PaperAnimalBreedingListener](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/infrastructure/PaperAnimalBreedingListener.java#L19) ·
  [Architecture §18.5](../ARCHITECTURE.md#185-trees-and-animals)
- **YAML configuration.** `animal-breeding.yml` is an animal-to-season-to-chance
  mapping and ships as `{}`. The provider rejects unsupported species, malformed
  mappings, duplicate keys, invalid namespaced season IDs, and invalid chances.
  For out-of-range or non-finite numeric chances, the startup or reload log
  identifies the file path, animal key, season, and allowed range. The YAML
  adapter retains the original domain exception as the cause. Custom
  namespaces work. An empty mapping is valid.
  [Bundled YAML](../java/app/src/main/resources/animal-breeding.yml) ·
  [YamlAnimalBreedingPolicyProvider](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/infrastructure/YamlAnimalBreedingPolicyProvider.java#L20)
- **Runtime lifecycle.** Startup copies the bundled file if it is missing.
  Startup and `/db reload` build a typed provider and register the listener with
  the shared live season query and `Math::random`. A reload that fails animal
  YAML validation leaves the active configuration in service. Animal breeding
  owns no persistent state or scheduled task.
  [Startup and reload](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/pluginruntime/lifecycle/infrastructure/DynamicBiomes.java#L107) ·
  [Provider construction](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/pluginruntime/lifecycle/infrastructure/DynamicBiomes.java#L184) ·
  [Listener composition](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/pluginruntime/lifecycle/infrastructure/DynamicBiomes.java#L262)

## Verification

### Breeding chance diagnostics

This slice builds on `ede7f26`. Both new tests first failed because the existing
exception reported the season and range but omitted the file and animal. The
YAML adapter test now verifies the typed exception and its cause. The packaged
plugin test installs a valid config, then confirms that `/db reload` rejects an
invalid chance, logs the rule, and retains the active listeners.
[YAML regression](../java/app/src/test/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/infrastructure/YamlAnimalBreedingPolicyProviderTest.java#L73) ·
[Packaged reload regression](../java/app/src/pluginTest/java/io/github/henriquemichelini/dynamicbiomes/pluginruntime/DynamicBiomesPluginTest.java#L636)

With Java `21.0.13.1`, `cd java && ./gradlew test build --no-daemon` passed all
561 `test` cases, including 34 animal cases, and all 25 `pluginTest` cases.
`./gradlew build --no-daemon` and the JAR inventory check passed. The JAR
contains the breeding classes and `animal-breeding.yml`. `git diff --check`
and the architecture audit passed. The live Paper trials below verify the
earlier baseline artifact. This slice was verified with Gradle and MockBukkit.

### Baseline automated verification

The Java 21 Gradle wrapper passed a fresh `test build --no-daemon --offline
--rerun-tasks` run with a writable temporary Gradle cache. All 560 `test`
cases passed, including 33 animal cases, and all 24 `pluginTest` cases passed.
The resulting JAR contains the breeding classes and `animal-breeding.yml`.

### Live Paper breeding and reload

On 2026-12-01, all 20 live trials passed, five each for cows, sheep, pigs, and
chickens. Two disposable loopback servers ran Paper
`1.21.4-232-ver/1.21.4@12d8fe0` with Java `21.0.11`. Both loaded
`dynamic-biomes-1.0.0.jar` with SHA-256
`08abdb83f1dc14d1625ac58077f925793a8247aaa84ae2d44ea6aa707c2054bf`.
A headless Minecraft 1.21.4 client fed two fresh adults per trial in Survival.
The console confirmed the season and measured food counts, entity counts, and
parent and offspring state. Both fixtures used `/db season set` and
`/db reload` without restarting during their trials.
[Server commands](../README.md#commands)

| Trial | Winter / spring in `animal-breeding.yml` | Season tested | Calves | Lambs | Piglets | Chicks |
| --- | --- | --- | ---: | ---: | ---: | ---: |
| Startup rule | `0.0` / `1.0` | Winter | 0 | 0 | 0 | 0 |
| Startup rule | `0.0` / `1.0` | Spring | 1 | 1 | 1 | 1 |
| Valid reload | `1.0` / `0.0` | Same winter | 1 | 1 | 1 | 1 |
| Rejected reload | `0.0` / `1.1` | Same winter | 1 | 1 | 1 | 1 |
| After rejected reload | `0.0` / `1.1` | Spring | 0 | 0 | 0 | 0 |

The cow fixture reloaded the cow rule. The second fixture reloaded the sheep,
pig, and chicken rules together. Each valid edit returned
`DynamicBiomes configuration reloaded.` Each invalid edit changed only the
species under test on disk and returned
`DynamicBiomes reload failed. See the server log for details.` All four
rejections logged `InvalidAnimalBreedingPolicyException` for the spring chance
outside `[0.0, 1.0]`. Winter success and spring denial after each rejection
confirmed that the prior two-season policy remained active.

Every trial consumed two food items. Cows and sheep used wheat, pigs used
carrots, and chickens used wheat seeds. Both parents entered love mode after
feeding and left it after each attempt. Allowed trials produced offspring
with a negative `Age` and gave both parents a breeding cooldown. Denied
trials left both parents at `Age: 0`. Both servers stopped cleanly.

### Automated coverage

- Existing tests cover probability bounds, intermediate chances, fallback,
  per-animal and live season lookup, YAML validation, and direct listener
  behavior for all four supported species. The packaged-plugin tests cover JAR
  inclusion, copying the default file, and listener registration.
  [Domain test](../java/app/src/test/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/domain/AnimalBreedingPolicyTest.java) ·
  [Service test](../java/app/src/test/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/application/AnimalBreedingServiceTest.java) ·
  [YAML test](../java/app/src/test/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/infrastructure/YamlAnimalBreedingPolicyProviderTest.java) ·
  [Listener test](../java/app/src/test/java/io/github/henriquemichelini/dynamicbiomes/animals/breeding/infrastructure/PaperAnimalBreedingListenerTest.java) ·
  [Packaged-plugin tests](../java/app/src/pluginTest/java/io/github/henriquemichelini/dynamicbiomes/pluginruntime/DynamicBiomesPluginTest.java#L100)

## Open decisions from the original handoff

| Area | Current limit and decision needed before implementation |
| --- | --- |
| Biome and climate effects | Breeding reads only the animal kind and current season ID. There are no biome, temperature, humidity, weather, or day-phase inputs. A location-aware feature needs a rule for which position governs a pair near a biome boundary, how new inputs combine with configured seasonal chances, and what to do when a profile is missing. |
| Additional species and breeding paths | The YAML keys and Paper mapping are both limited to four species. Villagers, other mobs, mixed-parent events, breeding without player and item metadata, and spawns outside the breeding event go through vanilla behavior. Any expansion needs named species and event eligibility. |
| Growth, survival, and production | There is no plugin animal capability for maturation, health, mortality, population, natural spawning, drops, milk, wool, or eggs. Any of these needs its own gameplay rule and acceptance criteria. |
| Feedback and inspection | A breeding denial sets the cancellation flag without sending a message. `/db inspect` targets blocks and currently routes to crop and ore diagnostics. Animal inspection would need an explicit targeting and output contract. |
| Season configuration validation | An animal policy accepts any syntactically valid season ID, even one outside the active calendar. Such an entry has no effect while that ID is absent from the calendar. Decide whether to allow preconfigured seasons or reject dead keys before changing validation. |

For a new gameplay rule, select one slice and define its inputs and vanilla
fallback first. Use the published `BiomeClimateQuery` for local climate,
including storm intensity, or `BiomeResolver` for biome-only resolution.
Both return a `BiomeContext` with available weather and clock observations.
Use the published season contracts for seasonal inputs. Keep interpretation
and tuning under `animals`, Paper event translation in infrastructure, and
runtime registration in `pluginruntime`.
[Published language](../ARCHITECTURE.md#4-published-language) ·
[Biome observations](../ARCHITECTURE.md#182-biomes-and-seasons) ·
[Tree growth location example](../java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/trees/growth/infrastructure/PaperTreeGrowthListener.java#L30)
