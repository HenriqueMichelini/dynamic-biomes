# DynamicBiomes — Architecture

## 1. Goal

Improve isolation, cognitive locality, and dependency hygiene across the plugin.
This document is design-only: no feature implementation, no runtime behavior changes.

## 2. Layout Principle

DDD-inspired modular monolith:

```text
root package
└── bounded context
    └── capability
        └── architectural layer
```

Layers are used only when a capability needs them. **Do not create empty layer packages preemptively.**

## 3. Dependency Direction

```text
                 ┌─────────────────────────────────────┐
                 │          COMPOSITION ROOT            │
                 │          pluginruntime               │
                 │ wires startup and root command routes │
                 └──────────────┬──────────────────────┘
                                │ depends on
                                ▼
                 ┌─────────────────────────────────────┐
                 │    DOWNSTREAM FEATURE CONTEXTS       │
                 │   ore, crops, trees, animals, player  │
                 │ interpret environmental conditions   │
                 └──────────────┬──────────────────────┘
                                │ depend on
                                ▼
                 ┌─────────────────────────────────────┐
                 │   UPSTREAM ENVIRONMENTAL CONTEXTS    │
                 │   biome, seasons                     │
                 │ describe environmental conditions    │
                 └─────────────────────────────────────┘
```

Rules:

- `pluginruntime` may import all modules, but **only for composition/startup**
  and thin root command routing.
- **No module imports `pluginruntime`.**
- **`biome` and `seasons` must not import feature domains.**
- Feature domains may import upstream vocabulary/ports, but **never upstream infrastructure**.
- Upstream contexts do not depend on downstream contexts.
- Application and infrastructure adapters may use the plain Java `telemetry`
  package. The composition root supplies the recorder and logger. Telemetry
  has no dependencies on gameplay packages or Paper, and domain calculations
  keep their inputs and decisions independent of the recorder.

## 4. Published Language

Downstream feature contexts must consume only explicitly published upstream contracts. Feature domains must not import arbitrary internal packages from `biome` or `seasons`.

### 4.1 What Is Published

- **Biome identity and resolution**: `BiomeId`, `BiomeContext`, `BiomeResolver` port, `UnsupportedBiomeException`.
- **Biome static profile**: `BiomeProfile`, `BiomeProfileProvider` port, `ClimateProfile`, `Humidity`, `Temperature`, `Fertility`.
- **Biome ecological observations**: `EcologicalRegionState`, `SkyWeather`, and `DayPhase`.
- **Local climate resolution**: `BiomeClimateQuery` port, `StormIntensity`,
  `TerrainClimate` and its observation state, available in the returned `BiomeContext`.
- **Season identity and profile**: `SeasonId`, `CurrentSeasonQuery` port, `SeasonProfile`, `SeasonClimateAdjustment`, `SeasonalAdjustment`, `SeasonProfileProvider` port, `MissingSeasonProfileException`.
- **Ore drops safety contract**: `UnsupportedOreDropConfigurationException` (thrown when a biome has no ore drop policy or an `OreKind` has no configured rule; caught by `ore/drops/application` to preserve vanilla drops).
- **Spatial vocabulary**: `WorldReference`, `BlockPosition`, `EcologicalRegionId`.

These upstream contracts describe environmental conditions and identity only.
`biome`, `seasons`, and future weather capabilities must not publish
crop-specific growth, yield, quality, or performance rule vocabulary.

### 4.2 What Is Not Published

- Internal infrastructure packages: `biome/*/infrastructure`, `seasons/*/infrastructure`.
- Internal repository implementations: `BukkitBiomeResolver`.
- Internal configuration parsing details.
- Any package not listed in the published vocabulary above.

### 4.3 Consumption Rules

- Downstream domains may import from `biome/*/domain` and `seasons/*/domain` only for types explicitly listed above.
- Downstream domains must not depend on how `biome` or `seasons` persist or resolve their data.
- If a downstream domain needs a new upstream concept, it must be explicitly added to the published language rather than reaching into internal packages.

## 5. Layer Responsibilities

### 5.1 `domain/`

- Value objects, entities, and aggregates.
- Domain services that encode business rules and invariants.
- Domain events.
- Repository and provider **ports** (interfaces).
- Business rules and invariants live here.

Rules:

- No Bukkit/Paper imports.
- No YAML, file I/O, or database implementation details.
- No runtime framework annotations.
- Production domain classes must not depend on any project `infrastructure`
  package, in their own bounded context or in another context.
- Lombok compile-time annotations are allowed only for boilerplate reduction and
  invariant enforcement, such as null checks. Domain behavior and invariants
  must remain explicit in the domain model.

### 5.2 `application/`

- Use-case orchestration only.
- Loads inputs, calls domain behavior, saves results, coordinates ports.
- Transactional boundaries (if any) live here.

Rules:

- Must not contain domain rules or invariants.
- Must not import Bukkit events or listeners.
- May import domain types and port interfaces.

### 5.3 `infrastructure/`

- Bukkit/Paper adapters (listeners, tasks, world access).
- YAML parsing, file I/O, persistence adapters.
- Framework-specific configuration loading.
- Translation between framework types and domain value objects at boundaries.

Rules:

- Implements domain ports; does not define them.
- May import Bukkit, Paper, SnakeYAML, and file I/O libraries.

### 5.4 `presentation/` (optional)

- Commands, admin UI, menus, user-facing adapters.
- Use only when a capability has player-facing interaction.

Rules:

- Do not create empty `presentation/` packages.
- Must not contain domain logic.

## 6. Shared Kernel: Spatial

`spatial` is **not** a full bounded context. It is a Shared Kernel containing pure, reusable spatial vocabulary.

Responsibilities:

- Owns value objects: `WorldReference`, `BlockPosition`, and `EcologicalRegionId`.
- Must own **no gameplay behavior**.
- Must own **no persistence decisions**.
- Must import **no Bukkit types**.
- Must not depend on other project packages.
- May use Lombok compile-time annotations under the same restrictions as domain
  packages.

Bukkit `Location` is translated into these value objects at infrastructure boundaries. Other contexts may freely import from `spatial` because it is a shared kernel, not a downstream dependency.

## 7. Anti-Coupling Rules

- `biome` must not contain ore, crop, tree, or animal vocabulary.
- `seasons` must not reference `biome`.
- Feature domains combine `biome` + `seasons` + feature-specific policy at calculation time.
- Dynamic biome/ecological state must describe **environmental conditions**, not feature-specific behavior.

Forbidden inside `biome/dynamics` or `biome/profile`:

```java
// Forbidden
oreMultiplier
cropGrowthSpeed
animalDeathChance
treeSpreadChance
```

Acceptable inside `biome/profile`:

```java
// Acceptable
ClimateProfile
Humidity
Temperature
Fertility
```

Do **not** introduce `BiomeEffect`, `EffectType`, or any biome-owned rule vocabulary such as `ORE_DROP_MULTIPLIER`.

Configuration files must be split by ownership:

- `biome-profiles.yml` belongs to `biome/profile`
- `season-profiles.yml` belongs to `seasons/profile`
- `ore-drops.yml` belongs to `ore/drops`
- `crop-growth.yml` belongs to `crops/growth`
- `crop-yields.yml` belongs to `crops/yield`
- `crop-profiles.yml` belongs to `crops/performance`
- `season-cycle.yml` belongs to `seasons/cycle`
- `tree-growth.yml` belongs to `trees/growth`
- `animal-breeding.yml` belongs to `animals/breeding`
- `config.yml` sections `ore-origin-writer`, `player-heat-stress`, and
  `crop-catch-up` belong to `ore/origin`, `player/heatstress`, and `crops/growth`
  respectively

Raw YAML must not leak into domain. Bukkit types must not leak into domain.

Feature-owned configuration may be keyed by published upstream identity types
when the feature owns the policy semantics. For example, `ore-drops.yml` may
contain ore-specific drop policy keyed by `BiomeId`, and `crop-yields.yml` may
contain crop-specific yield policy keyed by `BiomeId`, because those files
belong to `ore/drops` and `crops/yield`. Existing biome-specific crop rules
can override crop-wide defaults. Crop environmental interpretation belongs in
`crops/performance` and uses crop-owned profile and preference data.

Feature-specific behavior remains forbidden in upstream environmental profiles.
`biome-profiles.yml` must not contain fields such as `cropYieldMultiplier` or
`oreDropMultiplier`, and `biome/profile` must not own crop-specific or
ore-specific behavior. Feature contexts interpret published environmental
contracts and identities into their own behavior.

`crop-growth.yml` and `crop-yields.yml` own base gameplay tuning and optional
season factors. `crop-profiles.yml` owns environmental preferences under
`crops/performance`.

## 8. Target Structure

```text
io.github.henriquemichelini.dynamicbiomes/
├── spatial/
│   └── domain/
│       ├── WorldReference.java
│       ├── BlockPosition.java
│       └── EcologicalRegionId.java
│
├── biome/
│   ├── identity/
│   │   └── domain/
│   │       └── BiomeId.java
│   ├── resolution/
│   │   ├── domain/
│   │   │   ├── BiomeClimateQuery.java
│   │   │   ├── BiomeResolver.java
│   │   │   ├── BiomeContext.java
│   │   │   ├── TerrainClimate.java
│   │   │   └── UnsupportedBiomeException.java
│   │   ├── infrastructure/
│   │   │   ├── BukkitBiomeResolver.java
│   │   │   └── PaperTerrainClimate.java
│   │   └── presentation/
│   │       └── BiomeCommandExecutor.java
│   ├── dynamics/
│   │   ├── domain/
│   │   │   ├── EcologicalRegionState.java
│   │   │   └── StormIntensity.java
│   │   └── infrastructure/PaperStormClimate.java
│   └── profile/
│       ├── domain/
│       │   ├── BiomeProfile.java
│       │   ├── ClimateProfile.java
│       │   ├── BiomeProfileProvider.java
│       │   ├── Humidity.java
│       │   ├── Temperature.java
│       │   └── Fertility.java
│       └── infrastructure/
│           └── YamlBiomeProfileProvider.java
│
├── seasons/
│   ├── identity/
│   │   └── domain/
│   │       └── SeasonId.java
│   ├── cycle/
│   │   ├── domain/
│   │   │   ├── SeasonCalendar.java
│   │   │   ├── SeasonStateRepository.java
│   │   │   ├── CurrentSeasonQuery.java
│   │   │   └── SeasonCycleSettings.java
│   │   ├── application/
│   │   │   ├── SeasonInitializationService.java
│   │   │   ├── SeasonAdvancementService.java
│   │   │   └── CachedCurrentSeasonQuery.java
│   │   ├── infrastructure/
│   │   │   ├── YamlSeasonStateRepository.java
│   │   │   ├── YamlSeasonCycleSettingsProvider.java
│   │   │   └── PaperSeasonAdvancementListener.java
│   │   └── presentation/
│   │       └── SeasonCommandExecutor.java
│   └── profile/
│       ├── domain/
│       │   ├── SeasonProfile.java
│       │   ├── SeasonClimateAdjustment.java
│       │   ├── SeasonalAdjustment.java
│       │   └── SeasonProfileProvider.java
│       └── infrastructure/
│           └── YamlSeasonProfileProvider.java
│
├── ore/
│   ├── identity/
│   │   ├── domain/
│   │   │   └── OreKind.java
│   │   └── infrastructure/
│   │       └── PaperOreMaterialMapper.java
│   ├── origin/
│   │   ├── domain/
│   │   │   ├── OreOriginChange.java
│   │   │   ├── OreOriginQuery.java
│   │   │   ├── OreOriginRepository.java
│   │   │   └── OreOriginType.java
│   │   ├── application/
│   │   │   └── OreOriginTrackingService.java
│   │   ├── infrastructure/
│   │   │   ├── PaperOrePlaceListener.java
│   │   │   ├── PaperOreMovementListener.java
│   │   │   ├── PaperOreRemovalListener.java
│   │   │   ├── PaperOreBreakCleanup.java
│   │   │   ├── BufferedOreOriginRepository.java
│   │   │   ├── LegacyOreOriginReader.java
│   │   │   ├── OreOriginWriter.java
│   │   │   ├── OreOriginWriterSettings.java
│   │   │   ├── OreOriginWriteHistogram.java
│   │   │   └── SqliteOreOriginRepository.java
│   │   └── presentation/
│   │       └── OreOriginDiagnosticsCommandExecutor.java
│   └── drops/
│       ├── domain/
│       │   ├── OreDropMultiplierCalculator.java
│       │   ├── OreDropMultiplierRange.java
│       │   ├── OreDropMultiplierVariationSource.java
│       │   ├── OreDropOreRule.java
│       │   ├── OreDropPolicy.java
│       │   ├── OreDropPolicyProvider.java
│       │   ├── OreDropQuantityCalculator.java
│       │   ├── OreDropQuantityVariationSource.java
│       │   ├── OreDropSeasonalAdjustment.java
│       │   └── UnsupportedOreDropConfigurationException.java
│       ├── application/
│       │   ├── OreDropService.java
│       │   └── OreInspectionService.java
│       ├── infrastructure/
│       │   ├── PaperOreBreakListener.java
│       │   ├── PaperOreDropDeltaNotifier.java
│       │   ├── PaperVanillaDropScanner.java
│       │   └── YamlOreDropPolicyProvider.java
│       └── presentation/
│           └── OreInspectDiagnostic.java
│
├── crops/
│   ├── identity/
│   │   ├── domain/
│   │   │   └── CropKind.java
│   │   └── infrastructure/
│   │       └── PaperCropMaterialMapper.java
│   ├── performance/
│   │   ├── application/
│   │   │   ├── CropEnvironmentalStateComposer.java
│   │   │   ├── CropPerformanceQuery.java
│   │   │   ├── EnvironmentalStateComposer.java
│   │   │   └── CropPerformanceService.java
│   │   ├── domain/
│   │   │   ├── CropEnvironmentalState.java
│   │   │   ├── CropPerformanceCalculator.java
│   │   │   ├── CropPerformanceProfile.java
│   │   │   ├── CropPerformanceProfileProvider.java
│   │   │   └── CropPerformanceResult.java
│   │   └── infrastructure/
│   │       └── YamlCropPerformanceProfileProvider.java
│   ├── growth/
│   │   ├── application/
│   │   │   ├── CropGrowthService.java
│   │   │   └── CropInspectionService.java
│   │   ├── domain/
│   │   │   ├── UnsupportedCropGrowthPolicyException.java
│   │   │   ├── CropCatchUpClock.java
│   │   │   ├── CropCatchUpGrowth.java
│   │   │   ├── CropGrowthChance.java
│   │   │   ├── CropGrowthPolicy.java
│   │   │   ├── CropGrowthPolicyProvider.java
│   │   │   ├── CropGrowthSeasonalFactor.java
│   │   │   ├── CropGrowthChanceVariationSource.java
│   │   │   └── CropGrowthDecision.java
│   │   ├── infrastructure/
│   │   │   ├── CropCatchUpGrowEvent.java
│   │   │   ├── PaperCropCatchUp.java
│   │   │   ├── PaperCropDiscovery.java
│   │   │   ├── PaperCropGrowingConditions.java
│   │   │   ├── PaperCropGrowthListener.java
│   │   │   ├── YamlCropCatchUpSettings.java
│   │   │   └── YamlCropGrowthPolicyProvider.java
│   │   └── presentation/
│   │       └── CropGrowthInspectDiagnostic.java
│   └── yield/
│       ├── application/
│       │   └── CropYieldService.java
│       ├── domain/
│       │   ├── UnsupportedCropYieldPolicyException.java
│       │   ├── CropYieldCropRule.java
│       │   ├── CropYieldMultiplierCalculator.java
│       │   ├── CropYieldMultiplierRange.java
│       │   ├── CropYieldMultiplierVariationSource.java
│       │   ├── CropYieldPolicy.java
│       │   ├── CropYieldPolicyProvider.java
│       │   ├── CropYieldQuantityCalculator.java
│       │   ├── CropYieldQuantityVariationSource.java
│       │   └── CropYieldSeasonalFactor.java
│       └── infrastructure/
│           ├── PaperCropHarvestListener.java
│           └── YamlCropYieldPolicyProvider.java
│
├── trees/
│   └── growth/
│       ├── application/TreeGrowthService.java
│       ├── domain/
│       │   ├── TreeGrowthPolicy.java
│       │   ├── TreeGrowthPolicyProvider.java
│       │   ├── TreeGrowthChance.java
│       │   ├── TreeGrowthSeasonalFactor.java
│       │   ├── TreeGrowthChanceVariationSource.java
│       │   ├── TreeGrowthDecision.java
│       │   └── UnsupportedTreeGrowthPolicyException.java
│       └── infrastructure/
│           ├── PaperTreeGrowthListener.java
│           └── YamlTreeGrowthPolicyProvider.java
│
├── animals/
│   ├── identity/
│   │   ├── domain/AnimalKind.java
│   │   └── infrastructure/PaperAnimalMapper.java
│   ├── climate/
│   │   ├── application/AnimalClimateService.java
│   │   └── domain/AnimalClimate.java
│   ├── breeding/
│   │   ├── application/AnimalBreedingService.java
│   │   ├── domain/
│   │   │   ├── AnimalBreedingPolicy.java
│   │   │   ├── AnimalBreedingPolicyProvider.java
│   │   │   └── InvalidAnimalBreedingPolicyException.java
│   │   └── infrastructure/
│   │       ├── PaperAnimalBreedingListener.java
│   │       └── YamlAnimalBreedingPolicyProvider.java
│   ├── drops/
│   │   ├── application/AnimalDropService.java
│   │   ├── domain/AnimalDropQuantity.java
│   │   └── infrastructure/PaperAnimalDropListener.java
│   ├── temperature/
│   │   ├── application/AnimalTemperatureStressService.java
│   │   ├── domain/AnimalTemperatureStress.java
│   │   └── infrastructure/PaperAnimalTemperatureListener.java
│   └── inspection/
│       ├── application/AnimalInspectionService.java
│       └── presentation/AnimalInspectDiagnostic.java
│
├── player/
│   └── heatstress/
│       ├── application/PlayerHeatStressService.java
│       ├── domain/PlayerHeatStress.java
│       └── infrastructure/
│           ├── PaperPlayerHeatStress.java
│           └── YamlPlayerHeatStressSettings.java
│
└── pluginruntime/
    └── lifecycle/
        └── infrastructure/
            ├── DynamicBiomes.java
            ├── DynamicBiomesCommandExecutor.java
            ├── DynamicBiomesInspectCommandExecutor.java
            ├── GameplayConfigurationLoader.java
            ├── InspectionHudCommandExecutor.java
            ├── InspectionTargetSelector.java
            └── PaperInspectionHud.java
```

### 8.1 Spatial Value Objects

Replace generic `WorldPosition` with explicit spatial value objects:

- `WorldReference` — pure Java representation of a world; prefer UUID for identity; may carry name for diagnostics.
- `BlockPosition` — world + int x + int y + int z, used for block events and biome resolution.
- `EcologicalRegionId` — world UUID and horizontal indices in a fixed 128-by-128 block grid. Floor division gives negative coordinates their own regions.

Bukkit `Location` is translated into spatial value objects at infrastructure boundaries.

### 8.2 Biome Read Model

`BiomeContext` is the single read model for resolved biome/environment information.

It combines:

- `BiomeId` — the identity of the resolved biome.
- `BiomeProfile` — static or configured ecological properties for that biome type.
- Optional `EcologicalRegionState` — current world sky weather and clock phase
  for the target region. Climate resolution includes this observation in
  custom worlds with skylight as well as normal worlds.
- Optional `StormIntensity` — the local intensity for an exposed target during
  a world storm.
- Optional `TerrainClimate` — exact block elevation from world sea level,
  observed burial depth, and the open, sheltered, cave, pending, or unknown
  terrain state.

Both ports return `BiomeContext` and report a missing static profile with
`UnsupportedBiomeException`. The Paper adapter `BukkitBiomeResolver` implements
both ports. Crop growth, yield, and inspection, animal climate, player heat
checks, and `/db biome` use `BiomeClimateQuery` for local weather and terrain.
Ore and tree growth use `BiomeResolver.resolve`, which supplies the profile and
normal-world observations and skips local weather and terrain lookups.

Dynamic state must not contain ore, crop, or animal rule results.

### 8.3 Ore Origin Separate from Ore Drops

- `ore/origin` owns player-placed position markers and their persistence through
  `OreOriginRepository`.
- Paper listeners for ore placement, movement, and removal live in `ore/origin/infrastructure`.
- `ore/drops` reads origin through the `OreOriginQuery` port. The query resolves
  unmarked positions as `NATURAL`.
- `OreOriginChange` describes immutable sets of player-placed marker removals and
  additions. The Paper adapter owns event admission and the repository adapter
  owns the live index and ordered persistence.

### 8.4 Crop Performance Owns Crop Environmental Interpretation

`crops/performance` is the crop-owned environmental interpretation capability.
It consumes published upstream environmental contracts and turns them into
crop-specific performance factors. Upstream contexts contribute conditions;
they do not know which crops prefer those conditions.

Responsibilities:

- `biome`, `seasons`, and future weather capabilities describe environmental
  contributors such as climate, season adjustments, and weather state.
- `crops/performance` composes a crop-side `CropEnvironmentalState` read model
  from those contributors.
- `CropEnvironmentalState` stores normalized `0.0..1.0` variables for wind
  speed, rain strength, humidity, temperature, solar incidence, and soil
  fertility.
- Crop environmental state uses the same effective humidity and temperature
  as animal gameplay, player heat stress, and `/db biome`. `BiomeContext`
  calculates the season baseline and applies the local adjustments:

  ```text
  seasonBaseline = clamp01(biomeVariable * seasonVariableFactor)
  effectiveVariable = clamp01(seasonBaseline + signedStormAdjustment + signedTerrainAdjustment)
  ```

- Soil fertility comes only from `BiomeProfile.Fertility`. Do not apply
  season or weather factors to soil fertility.
- Wind speed and solar incidence use neutral defaults. Rain strength uses
  the resolved storm intensity when present and `0.50` otherwise.
- `crop-profiles.yml` is the crop-owned preference/profile source for crop
  performance.
- Crop performance output may expose crop behavior factors such as growth speed,
  growth chance, and harvest quantity factors.

Forbidden:

- Do not add crop-specific vocabulary to `biome`, `seasons`, or future weather
  contributors.
- Do not add quality tier, quality probability, quality roll, item quality,
  quality diagnostics, or `/dynamicbiomes inspect` quality output.

## 9. Value Object Rules

- **No empty wrappers.** A value object must carry meaningful, validated data.
- **Validate construction invariants.** IDs cannot be null or blank. Namespaced keys must be valid. Coordinate objects must use explicit integer block/chunk/region semantics.
- **Records are appropriate** for immutable value objects (`BiomeId`, `BlockPosition`, `SeasonId`, etc.).
- **Entities/aggregates should not be passive records** unless immutability and all transition methods are explicitly modeled.
- **Equality is by value** for value objects, by identity for entities.

## 10. Exception Ownership

The capability that defines a domain rule owns its exception. Invalid identities,
profile values, policies, and calendar settings use capability-specific
exceptions derived from `IllegalArgumentException`. A valid season outside the
configured calendar is reported by `SeasonNotInCalendarException`. Season
initialization wraps that exception in `InvalidPersistedSeasonException` when
the invalid selection came from persisted state.

Use the provider or resolver's explicit absence contract when deciding whether
to fall back. The `Unsupported…Exception` contracts identify missing optional
policies and profiles. Animal breeding expresses policy absence with
`Optional`. A season in the active calendar requires a profile, and
`MissingSeasonProfileException` fails validation.

Repository adapters report storage I/O failures using their port's persistence
exception and preserve the underlying cause. Malformed YAML and persistence
format errors are adapter concerns. Java exceptions still express internal
preconditions such as invalid variation sources. Presentation translates
expected failures into command feedback and lets unexpected failures propagate.

## 11. Persistence and Configuration Are Infrastructure

### 11.1 Persistence

Persistence is infrastructure, not a bounded context. The domain that owns the state owns the repository port.

State repository ports live inside the owning domain/capability:

```text
ore/origin/domain/OreOriginRepository.java
seasons/cycle/domain/SeasonStateRepository.java
```

Persistence adapters implement those ports:

```text
ore/origin/infrastructure/BufferedOreOriginRepository.java
ore/origin/infrastructure/SqliteOreOriginRepository.java
seasons/cycle/infrastructure/YamlSeasonStateRepository.java
```

Shared persistence utilities, if needed, are technical support infrastructure only. There is no generic snapshot/repository abstraction; each domain owns its own repository port.
Persistence format is an implementation detail, not a domain boundary.

### 11.2 Configuration

Configuration is infrastructure, not a bounded context. Each feature/environmental context owns its own typed configuration interpretation.

Typed providers per capability:

```text
biome/profile/infrastructure/YamlBiomeProfileProvider.java
ore/drops/infrastructure/YamlOreDropPolicyProvider.java
seasons/profile/infrastructure/YamlSeasonProfileProvider.java
```

Shared YAML loading/parsing utilities, if needed, are infrastructure support only. There is no generic `ConfigurationProvider` port in domain. Raw YAML is translated into typed domain objects at infrastructure boundaries.

## 12. Port-Adapter Naming Convention

Not every port is a repository. Use naming that reflects responsibility:

| Pattern | Use For | Example |
|---|---|---|
| **Repository** | Persisted collections of domain objects or mutable state | `OreOriginRepository` |
| **Provider** | Configured policy/profile data | `OreDropPolicyProvider`, `BiomeProfileProvider`, `SeasonProfileProvider` |
| **Resolver** | Mapping one concept to another | `BiomeResolver` maps `BlockPosition` to `BiomeContext` |
| **Query** | Read access to current conditions or state | `BiomeClimateQuery` resolves local storm conditions and `CurrentSeasonQuery` supplies the active season |

## 13. Domain Events

Domain events are allowed for cross-context reactions.

Appropriate uses:

- `SeasonTransitioned` — downstream domains react to season changes.

Rules:

- Do **not** force event-driven architecture for synchronous Minecraft actions such as block breaking or entity damage.
- Synchronous feature evaluation may still query published upstream ports directly.
- Events must be plain data objects; no Bukkit types.
- Publish from domain; subscribe in application or infrastructure layers.

## 14. Public Plugin API

Avoid a god `DynamicBiomesApi`.

- **Prefer no public API** until a real external plugin integration use case exists.
- If a central API remains under `pluginruntime/api`, it must be **thin**, contain **no domain logic**, and delegate to context-specific capabilities.
- Public API types must be stable, versioned, and part of the published language.
- Public API must not expose internal repository implementations, YAML details, or Bukkit types to consumers.

## 15. Module-Boundary Enforcement

Enforce boundaries in phases:

- **Phase 1 — Package conventions plus documented import rules.**
  - Follow the layer responsibilities in Section 5.
  - No downstream imports of upstream `infrastructure`.
  - No imports of `pluginruntime` from other modules.
  - Document exceptions explicitly.

- **Phase 2 — ArchUnit-style tests.**
  - Add tests that assert forbidden imports (e.g., `domain` must not import `org.bukkit`, downstream must not import upstream `infrastructure`).
  - Check production domain classes for dependencies on project `infrastructure` packages.
  - Run as part of the normal test suite.

- **Phase 3 — Gradle subprojects (only if the project grows).**
  - Consider Gradle subprojects with explicit `api`/`implementation` dependencies if the codebase exceeds ~50k lines or if independent release cycles are needed.
  - Do **not** require Gradle subprojects immediately.

## 16. Test Package Parity

Tests mirror source package structure:

```text
src/main/java/biome/resolution/domain/BiomeContext.java
src/test/java/biome/resolution/domain/BiomeContextTest.java
```

Rules:

- Domain tests must not require Bukkit, YAML, or file I/O.
- Use in-memory fakes/stubs for providers, repositories, resolvers, and queries.
- Example: `InMemoryBiomeProfileProvider`, `InMemoryOreOriginRepository`.
- Infrastructure tests may use Bukkit mocks or temporary files where appropriate.
- Application tests use real domain objects with stubbed ports.

## 17. Presentation Layer Is Optional

Use `presentation/` only when a capability has commands, admin GUI, public UI, or other presentation-specific adapters.

Good:

```text
ore/drops/
├── domain/
├── application/
└── infrastructure/
```

Add `presentation/` only when needed. Do not create empty layer packages preemptively.

## 18. Runtime Capabilities

### 18.1 Configuration and Administration

`DynamicBiomes` copies missing bundled configuration files on startup. Existing
gameplay YAML files stay byte-for-byte intact on startup and reload.
`GameplayConfigurationLoader` reads the gameplay files through their owning
providers and returns typed snapshots, season cycle settings, the player heat,
crop catch-up and telemetry settings, and immutable warnings. The lifecycle supplies the biome registry membership check and logs
the warnings after installing the runtime. Startup handles season initialization.
Successful startup and reload warn about feature rules whose
biome or season profile is missing and about biome profiles absent from the
Paper biome registry. Missing references keep the existing vanilla or default
behavior. Seasonal policies may refer to defined profiles outside the active
calendar, and registered custom biomes count as known. Read-only commands expose
the current season (`/db season`), the configured biome profile, effective
temperature and humidity, sea level, elevation, available burial depth,
terrain status and adjustments, and sky and local storm observations at the
player's position (`/db biome`), and targeted ore, crop, and farm animal
diagnostics (`/db inspect`).

Player-only inspection and the HUD share a target selector. It uses Paper's
exact block ray trace and a filtered entity ray trace from the player's eyes,
both limited to five blocks. A supported animal wins when its hitbox
intersection is strictly closer than the first block intersection. Blocks win
ties and occlude animals. Other entities are ignored.

`/db hud [on|off]` manages a player preference stored in Paper's persistent
player data. One synchronous task rotates through four session groups, sampling
one group per tick. A new session joins a smallest group and keeps its phase
until it ends, giving each enabled player one sample every four ticks.
A target appears after two consecutive samples, with the player's season and
Paper biome identity shown while aiming elsewhere. The idle title uses the
biome key directly, independent of profiles and weather. Chat and the HUD use
the first supported block diagnostic in the same registration order. Each
registration pairs a material check with both renderers, and capability-owned
inspection services calculate the reports. The HUD keeps one bar per
online opted-in player, clears its previous target on world change, and
removes the bar on quit, opt-out, or disable. Successful reload atomically
replaces its inspection inputs alongside the command handlers. Player sessions
and the sampling task last for the plugin lifecycle.

Paper registers `/dynamicbiomes` and its `/db` alias from `plugin.yml`. The
descriptor gives `/help dynamicbiomes` the full command syntax. The command
handlers enforce permissions for individual administrative subcommands.

`/db diagnostics` requires `dynamicbiomes.admin.diagnostics`, which defaults to
operators. The root command routes to the ore-origin presentation adapter,
which renders in-memory counts for tracked origins, pending changes, deferred
removals, and successful and failed SQLite batch attempts. It also shows the
approximate p95 batch duration and the latest failure when available. The command
also reports the active catch-up scheduler's evaluated, advanced, skipped,
queued, and capacity counts, along with the terrain sampler's read count, peak
reads, cache size, and request backlog.

The runtime telemetry collector keeps fixed operation and outcome counters
on the Paper thread. Application services and Paper adapters record outcomes
from the existing calculation or event path. The collector places one timing
sample at a rotating position in each window of 64 invocations and uses fixed
duration buckets. Work inside a scheduled batch contributes counts while the
outer boundary owns timing and logging. The diagnostics command renders
snapshots on demand.

The reloadable `telemetry.enabled` setting defaults to true and
`telemetry.calculation-logs` defaults to false. A successful reload preserves
the measurement window while collection stays enabled. Startup or re-enable
opens a fresh window. Paper logs operational events and throttles recurring
warnings by event. When enabled, calculation samples include the available
gameplay types, numeric inputs, factors and results, with one sample per
operation type per ten seconds.

`/db reload` requires `dynamicbiomes.admin.reload`. It validates a complete
candidate gameplay configuration and checks the current season against its
calendar before attempting installation on the server thread. The Paper lifecycle
rolls back candidate registrations if registration fails. A failed reload keeps
the active listeners, command handlers, HUD view, and season countdown and logs
the error. Reload keeps the current season, live ore index, writer, pending
player-break cleanups, HUD sessions, the storm seed, and cached terrain.
A successful reload starts
the enabled advancement schedule from its configured initial delay and discards
the prior catch-up scheduler's observations, credit, and queued visits.
The `ore-origin-writer` section of `config.yml` is validated on startup and
requires a plugin restart to apply edits.
`player-heat-stress.enabled` is a boolean that defaults to true when omitted.
Reload validates the setting with the rest of the gameplay configuration.
A successful change to false clears player heat exposure and suppresses
warnings and damage. Re-enabling starts a fresh grace period.

### 18.2 Biomes and Seasons

The bundled `biome-profiles.yml` contains one profile per biome in Minecraft
1.21.4's `#minecraft:is_overworld` tag. Each biome retains its own `BiomeId`
when YAML aliases share climate and soil fertility values. Profiles use
`soil-fertility` and accept the legacy `fertility` key. A profile with both
keys fails validation. `YamlBiomeProfileProvider` reads and validates the
full document during construction. The immutable snapshot returns `null`
for a biome with no profile. A new provider reads edits for a new runtime
configuration candidate. The defaults use normalized estimates informed by
climate and soil analogues. The [bundled calibration](docs/bundled-gameplay-calibration.md)
documents the observed inputs and inferred gameplay values. Biome resolution uses
Paper's stored noise biome for the target block. The computed biome used by
the client and displayed in F3 can differ at boundaries.

The biome resolver supplies a configured profile and, in normal worlds, the
current world-level sky weather and clock phase for the requested ecological
region. The region key describes the target's position, and the sky
observations are shared across regions in the same world.

`BiomeClimateQuery` includes local storm effects in worlds with skylight for
exposed targets in supported biomes, including dry and snowy biomes. The Paper
adapter reuses the current terrain observation of the target's loaded block
column for storm exposure. If terrain is unknown, the storm adapter checks
Paper's motion-blocking height map only when the chunk is loaded and the
world has skylight. A blocker strictly above the target provides cover,
including glass, leaves, and cave ceilings. The check runs on the Paper
thread.

`PaperStormClimate` stores one seed per active storm in the world's Paper
persistent data. An accepted transition to storm creates a seed, and an
accepted transition to clear removes it. World load restores the seed for an
active storm or creates one if absent. Thunder and configuration reload leave
the seed in place. Paper's normal world saves persist it across an unload or
clean restart that resumes the storm. Changes after the last world save
follow Paper's normal rollback behavior.

A stable salt from the resolved biome ID and the storm seed determines an
intensity from 0 to 1. The intensity sets a humidity boost of `0.10–0.20`, a
temperature drop of `0.07–0.15`, and rain strength of `0.60–0.90`. The first
two adjustments combine with terrain and the season-adjusted baseline.
Each final variable is clamped to 0–1.

Local terrain climate uses exact block Y and the world's sea level. Open and
sheltered locations at or below sea level have zero terrain adjustment.
Above sea level, temperature falls by 0.0015 per block up to a drop of 0.18,
including at high cave locations. Outdoor humidity has zero terrain adjustment.
Qualified caves below sea level add up to 0.30 temperature and 0.32 humidity,
linearly reaching those values 128 blocks below sea level. Cave climate keeps
the resolved biome profile and seasonal baseline.

The motion-blocking height map rejects open columns and cover less than 12
blocks above the target. Deeper columns qualify when they contain at least
eight consecutive occluding block states directly overhead. The same rule
applies to naturally generated and constructed cover. A thin roof can shelter
a location from storms without qualifying it as a cave. A column open to the
sky is open terrain even below sea level. No-skylight worlds report unknown
terrain.

`PaperTerrainClimate` checks world and chunk availability before reading
terrain on the Paper thread. Consumer queries perform a height map lookup and
use a cached cover proof for the column. Slow work shares a bounded,
deduplicated queue across all consumers. The worker samples at most eight
16-block bands per active server tick, with at most 128 block data reads.
Four work slots advance the oldest pending player check first. The oldest
request receives dedicated slots and can borrow unused player capacity.
The remaining slots rotate across queued requests. A partial scan retains
its position across ticks while its oldest sampled band is younger than
the request's age limit (20 ticks for player work and 40 ticks for ordinary
work). When that evidence expires, the worker restarts the scan and reuses
any bands that still meet the refresh threshold. Cache bands reuse 16-bit
masks of occluding blocks across requested Y values. Elevation and the
cover test never snap to band boundaries. The queue holds up to 1,024
columns and reserves 256 admission slots for player requests. The cache
holds up to 128 chunks and 8,192 masks, with at most 32 masks per column.

Accepted terrain events invalidate affected cached evidence. Height map
changes are checked before a cached result is used, and chunk unload removes
its cache. Reads request refresh after 15 ticks. Player checks require cover
evidence younger than 20 ticks. Other consumers can use a previous verified
result for up to 40 ticks while it refreshes, provided no known edit has
invalidated it. Cold or invalidated queries return pending when work is
queued or capacity is exhausted. Crops, animals, and the command use the
available biome, season, and storm inputs without a terrain adjustment while
terrain is pending or unknown. Player heat checks defer in those states.
Programmatic edits that fire no terrain event are picked up by the height map
check or the next demand-driven refresh. The fixed cap takes precedence over
the ordinary target of about one second for a terrain update.

`season-cycle.yml` defines an ordered calendar and optional tick-based
advancement. The initial delay and interval are whole tick counts within the
signed 64-bit range. Advancement counts Paper server tick start events. An
initial delay of zero advances on the next tick. The countdown pauses with
the server. With no calendar entry the cycle uses
spring, summer, autumn, then winter. The bundled calendar uses that order
and disables automatic advancement. The initial delay and interval each
default to 168,000 active ticks in the bundled file.
At startup and reload, the season profile provider reads and validates every
entry in `season-profiles.yml` once and keeps an immutable map of typed profiles.
Lookups use that map until the runtime installs a new configuration. Each
configured season in the calendar must have a matching profile.
In calendar order, the bundled temperature adjustments are
`0.00 / +0.12 / +0.01 / −0.12` and humidity adjustments are
`+0.01 / +0.10 / −0.01 / −0.10`.
Startup restores the persisted season or initializes the first calendar entry.
A reload that excludes the current season is rejected. Administrators with
`dynamicbiomes.admin.season` can use `/db season set <namespaced-id>` to select a
calendar entry. Manual and scheduled transitions atomically persist the new
season before `SeasonAdvancementService` updates the cached query. The cache
update method is package-private to `seasons/cycle/application`. Consumers read
the current season through `CurrentSeasonQuery`. Scheduled advancement skips
the write when the calendar contains only the current season.

### 18.3 Ores

The bundled `ore-drops.yml` covers the same 54 Minecraft 1.21.4 Overworld biome
IDs as `biome-profiles.yml`, with effective rules for 16 Overworld ore blocks
per listed biome. Explicit ranges under `biomes → <biome> → ores → <ore>`
give every biome a mining specialty, with paired rules for stone and
deepslate blocks. All other pairs use the shared
`defaults → multiplier → min/max` range of `1.00–1.00`. The average
multipliers of explicit ranges span `0.50` to `1.75` and all bundled
seasonal factors are neutral. See the
[bundled ore calibration](docs/bundled-gameplay-calibration.md#ore-yields).
The YAML provider expands the default to the ore kinds supported by the
Paper material mapper. An explicit ore rule replaces that default and may
define numeric `seasonal-factors` keyed by season ID. Omitted seasons use
`1.0`. A listed biome needs at least one rule if the default is absent.
Unlisted biomes have no ore policy, so eligible drops use the vanilla result
and inspection reports an unsupported policy when it can resolve the biome profile.

The loader accepts the legacy root-level biome map, flat bounds, and
`seasonal-adjustments` with `multiplier-factor` entries. Mixed root layouts,
mixed bounds or season formats in a rule, unknown fields, and unsupported
ore materials fail configuration validation.
`YamlOreDropPolicyProvider` reads and validates the entire file when constructed
and reports configured biome and season IDs for cross-file checks. Lookups
use the resulting immutable policies. A new provider reads edits during reload.

`PaperOreMaterialMapper` defines the supported Paper ore blocks, their ore
kinds, and their vanilla drop products in one mapping. `PaperVanillaDropScanner`
uses that mapping to select the product from Paper's captured drops.
Ore modification uses configured biome and ore rules and optional seasonal
factors. The listener adjusts the matching product in the captured drop event,
respects item stack limits, and reports a delta for that product
when the event is accepted. Unsupported biome and policy cases, player-placed
ore, and Silk Touch drops preserve the vanilla result.
An adjustment can fill captured stacks and add up to 16 stacks. A configured
quantity that overflows or exceeds this capacity preserves the captured drops.

Before registering ore listeners, startup opens `ore-origins.sqlite`, enables
foreign keys, and loads player-placed positions into one Paper-thread-owned
`HashSet<BlockPosition>`. Startup failure disables the plugin and logs the
cause. Each distinct world UUID occupies one 16-byte BLOB row in `world_uuid`.
`player_placed_ore` keys separate integer coordinates by the SQLite world ID.
The first open imports `PLAYER_PLACED` positions from `ore-origins.yml` and
commits the import with the schema version. The source YAML is preserved.
The importer uses the file's UTF-8 byte length as the upper bound for YAML
code points so it can read snapshots larger than the YAML library's default.

Drop eligibility and inspection each use one set lookup through `OreOriginQuery`.
Ore placement and pistons moving ore reserve write capacity at `HIGHEST` or
cancel if capacity is exhausted.
Each reservation owns one slot and rejects repeated completion before planning
or changing the live index. At `MONITOR`, accepted events plan against the
current live membership so changes from nested events are included.
Cancellation, unchanged membership, and a planning failure each release the
slot without enqueuing a write. Pistons read all source markers first, then
enqueue the net movement as one change. SQLite applies removals before additions
in the same transaction.

`PaperOreRemovalListener` defers tracked player breaks so their origins remain
available through the captured drop event. On the next server tick, the shared
`PaperOreBreakCleanup` checks each break's cancellation status and current block
type, then clears the distinct positions with no supported ore in one change.
The initial task uses Paper's zero-delay scheduling to preserve cleanup
order ahead of one-tick regeneration tasks queued after the scheduler heartbeat.
If Paper runs the callback in the break tick, it reschedules with a one-tick delay.
For accepted destructive block and entity explosions, the listener
clears tracked ore entries in the final blast list at `MONITOR`. When the queue
is full, accepted cleanup updates the live set immediately and accumulates
distinct removals behind queued changes. Those removals persist ahead of later
additions, including additions at the same position.

One worker owns the SQLite connection. The `ore-origin-writer` settings set the
FIFO capacity, batch size, retry delay, and shutdown timeout. Defaults are
4,096 slots, 128 changes per batch, a 100 ms retry delay, and a 5,000 ms shutdown
timeout. The FIFO capacity includes event reservations and in-flight changes.
Failed batches retain their order.
Inserts and deletes can be replayed. The histogram measures SQLite batch
attempts since startup. Shutdown collects confirmed breaks, closes admission,
and wakes the writer to drain within the configured timeout before reporting
pending changes.
A hard crash can lose uncommitted changes.

Ore inspection delegates to `OreInspectionService` for biome policy and origin
lookup. It reports the resolved origin even when a biome has no profile and
the policy check is skipped. The diagnostic renders the result without rolling
a multiplier.

### 18.4 Crops

The Paper growth adapter supports wheat, carrots, potatoes, beetroot, cocoa,
sweet berry bushes, melon stems, pumpkin stems, and nether wart. The harvest
adapter and yield loader share the produce mapping. Harvest supports the same
plants with `melon` and `pumpkin` fruit keys for those two crops. The growth
and yield files can supply crop-wide rules under `crops` and optional
replacements under `biomes → <biome> → crops → <crop>`. A replacement supplies the
complete rule for a single crop, with a neutral factor of `1.0` for an omitted
season. Other crops use their global rules. Growth accepts a direct crop map
within a biome and rejects mixing it with the nested form in that biome. Each
growth rule requires a `growth-chance`, which the loader passes to the domain
policy at construction. Yield accepts root-level biome entries and rejects
mixing them with a `biomes` section. The providers reject unknown configuration
fields.
Growth and yield each preserve the vanilla result when the biome or applicable
policy is unsupported.

The bundled rules give all nine crops a base growth chance of `1.00` and four
explicit seasonal growth factors. The nine harvest rules have four explicit
season factors. Nether wart uses neutral growth, harvest, and performance by
default. Fruit and stem profiles share preferences. The bundled wind preference
is `0.50`. Rain preferences of `0.69–0.70` balance the clear input with the
strongest storm input.

`CropPerformanceService` scores crop-owned preferences from `crop-profiles.yml`
against a crop environmental state. Humidity and temperature use the effective
climate described in Section 18.2. Soil fertility comes from the biome profile.
Wind speed and solar incidence use neutral values. Rain strength uses the
storm value when exposed and `0.50` otherwise. The performance score is an
average of six normalized preference matches. The current calculator uses that
0–1 score for each factor. Missing crop preference profiles use neutral factors
of 1.0. Growth and yield each resolve the biome and season once and pass the
resolved context and season to crop performance.

For same-crop, single-stage proposals, growth applies the configured chance
and crop season factor, caps that result at one, and applies the performance
growth chance factor with a final cap at one. A surviving proposal then uses
the performance growth speed factor to determine how many ages to advance.
Probabilistic rounding allows fractional factors, and the crop's remaining ages
bound the result. The current crop performance calculator advances at most one
stage because it produces speed factors up to 1.0. Paper's crop growth event
does not identify the cause, so
bone meal that proposes one stage can also pass through the chance and speed
rules. Multistage bone-meal proposals use vanilla behavior.
Melon and pumpkin rules apply to the stem's age changes. An adjacent fruit
placement uses a different block and keeps vanilla behavior.

Crop catch-up is opt-in through `crop-catch-up` in `config.yml`. Its bounded
discovery rotates through loaded chunks, looking at the surface first and then
sampling progressively deeper layers. Placement and growth events can also
identify candidate coordinates.
Paper confirms the crop identity, age, growing light, and support at unload. For
farmland crops, the observation records moisture and neighboring crop rows. For
cocoa, it checks the support on the attachment face. If required neighboring
terrain is unloaded, confirmation skips the crop. The listener uses loaded-only
reads and acquires no chunk tickets.

While a world has outstanding absences, its capped history counts random
selections per season. The clock samples the configured season and world
`randomTickSpeed` at Paper tick start after automatic season advancement.
Pauses and frozen ticks with no step contribute no samples. The clock excludes
partial ticks at the unload and load boundaries. Each load consumes the credit
once and enqueues only that visit's observations. A successful reload or
plugin stop clears the scheduler. A rejected reload preserves it.

For each season, the estimator samples the registered crop's Paper 1.21.4
per-selection growth chance, including Spigot world growth modifiers, and
multiplies it by the shared chance and single-stage advance rules. The recorded
biome and terrain provide the environmental inputs with neutral storm
adjustments. The algorithm skips failed draws in bulk and stops at the crop's
maximum age. Paper rechecks the exact block data, light, and support before
proposing a change. The synthetic proposal uses the `BlockGrowEvent` handler
list so ordinary protection listeners can cancel it. DynamicBiomes applies
its growth policy when sampling credit and bypasses its loaded growth listener
for that proposal. Only the age property can change.

One server-wide queue processes up to eight checks per chunk turn and 16 per
tick. Each check can write one block and counts against the limit even if the
crop is stale or the proposal is cancelled. The scheduler gives catch-up and
discovery a shared one-millisecond deadline per tick, with up to 512 discovery
steps. Unload confirmation has a separate server-wide limit of 256 checks and
15 milliseconds per tick. The scheduler does not start a new item after a
deadline. It caps discovery at 8,192 chunk scans and 8,192 crop coordinates,
retains up to 8,192 absent crops across 16 world histories, and admits up to
4,096 queued crops. A second unload discards the unfinished visit.

The harvest listener and inspection HUD share the crop block classification
from `PaperCropMaterialMapper`. It distinguishes growing crops, harvestable
crops and fruit, and mature growth-only stems. The HUD shows mature melon
and pumpkin stems as growth-only. Harvest yield applies to player breaks of
harvestable crops and fruit blocks. Sweet berry bushes at ages 2 and 3 also
use the yield rule for player picking through `PlayerHarvestBlockEvent`.
Paper takes the modified item stacks and resets the bush when it completes
the pick.

The yield domain scales captured produce by the selected policy multiplier,
optional season factor, and performance harvest quantity factor, and rounds
probabilistically. Paper supplies the captured quantity and total stack
capacity, which accounts for existing produce stacks and up to 16 additional
stacks per event. A result above that capacity preserves the captured drops.
Captured seeds and other items stay in the event.

Melon yield scales the slice roll and leaves a captured Silk Touch melon
block alone. The quantity calculator keeps the captured slice count if
scaling would exceed nine slices or an already higher captured count. Nine
slices craft a placeable melon. The pumpkin rule caps its effective
multiplier at one because the drop can be placed as the same fruit. These
domain limits apply to custom rules as well as bundled defaults.

Feedback reports the adjustment when the produce total at `MONITOR` matches
the adjusted total. Paper attempts to spawn the resulting items after the event.
`CropInspectionService` produces the typed report used by chat and the HUD.
It uses the same performance assessment and policy calculations as gameplay
to report inputs and deterministic factors. The report tracks unsupported
growth and yield policies independently.

### 18.5 Trees and Animals

`tree-growth.yml` controls the chance of eligible tree generation by biome and
season. It covers sapling and propagule trees and preserves vanilla in unconfigured
biomes. The bundled forest policy allows 100% of eligible spring attempts,
97% in summer, 86% in autumn, and 74% in winter. Paper marks player bone
meal and the listener skips it. Paper 1.21.4 can report dispenser bone meal as
natural growth, which makes those attempts eligible for the configured rule.
The biome lookup uses the growth event location. For a 2×2 sapling stand,
Paper reports the triggering sapling, so different attempts can use different
biomes when the stand crosses a biome boundary.
Out-of-range growth chances and seasonal factors report the configuration
file and the offending biome rule or seasonal factor.

Cows, sheep, pigs, and chickens share an animal climate suitability factor.
The climate service resolves the current season and uses the effective climate
described in Section 18.2. A temperature of 0.5 is neutral and 0.6 is optimal.
Below 0.5, the temperature factor falls with the
square of relative warmth. Above 0.6, the factor falls linearly. Humidity
outside 0.35–0.65 reduces the result. The final factor ranges from 0.15 to 1.5.
A missing biome or season profile gives a neutral factor of 1.0.

`animal-breeding.yml` defines optional seasonal base chances for player-fed
animals under `animals → <animal> → seasonal-chances → <season>`. The bundled
file defines all four seasons for cows, sheep, pigs, and chickens. During winter,
all four have an effective chance of at least 45% in snowy plains at maximum
exposed storm intensity. Omitted animals or seasons use a base of 1.0. The
loader also accepts the legacy root-level animal map with direct season
chances. Mixed root layouts fail validation. The breeding service multiplies
the base by climate suitability at the mother's location and caps the chance
at 1.0. A successful attempt has a separate chance of producing one extra
baby, equal to the amount by which suitability exceeds 1.0. Paper spawns the
first child and applies the parents' cooldown and experience once. The
listener attempts to spawn the extra baby on the next server tick only after
the first child enters the world and remains alive. It spawns with the
`BREEDING` reason and copies the original child's wool color for sheep.

Paper fires the breeding event after food is consumed. When breeder or item
metadata is missing, the listener can use either parent's stored feeder UUID.
Events without evidence of player feeding or with an explicit non-player
breeder preserve vanilla behavior. Invalid base chances report the
configuration file, animal key, and season. Malformed YAML reports the
parser's source location when available. The YAML adapter retains the
original validation or parsing error as the cause.

The death listener evaluates climate at the animal's death location. It
multiplies Paper's already determined meat, leather, wool, and feather stacks
for those species by the same climate factor, rounding fractional quantities
probabilistically. Meat includes cooked variants. Paper's item selection,
Looting roll, experience, and unrelated drops are preserved. The listener
checks the total number of additional stacks across the death event before
changing any captured stack or the drop list. An adjustment that needs more
than 16 additional stacks preserves all captured drops. Changes within that
budget split stacks at their individual limits and copy item metadata to the
added stacks. Other animal products such as eggs, milk, and shearing yields
use vanilla behavior.

The animal temperature listener starts a sweep of animals in loaded worlds
every 600 active server ticks after entity updates when the previous sweep has finished. It processes
up to 128 candidates per tick and checks only living, ticking cows, sheep, pigs,
and chickens. The listener resolves each animal's current position and season
when it reaches that animal. A missing profile or a normalized temperature in
0.30–0.90 skips the roll. Outside that range, severity increases linearly and
caps at a distance of 0.10 beyond the threshold. Each check rolls independently
with up to a 50% chance to deal 1–4 health points. Paper handles cold as freeze
damage and heat as drying-out damage, including normal damage cancellation and
death events. Reload replaces the listener and restarts its countdown.

`AnimalInspectDiagnostic` maps the target species and position through
`PaperAnimalMapper`. `AnimalInspectionService` queries the current season and
climate once per report. It uses the breeding and temperature domains'
deterministic calculations and reports suitability as the multiplier for
eligible death drops. The service makes no random draws or world changes.
Missing profiles retain the biome ID when available and report 1.00×
suitability and death drops, the seasonal base breeding chance, and skipped
temperature stress. The command and gameplay listeners use the same providers
from the last successfully installed runtime configuration.

### 18.6 Player Heat Stress

Player heat stress uses the shared biome climate at the player's block.
The listener staggers players across 20 active-tick phases and checks each
online living survival or adventure player once per cycle. A confirmed check
adds one unit of heat stress when normalized temperature is at least 0.80
and humidity is at least 0.75. The fifth accumulated unit sends an action
bar warning. From the tenth, each confirmed hazardous check deals one health
point through Paper's drying-out damage source. A confirmed cooler or drier
check stops damage and removes one unit. Unavailable, pending, and expired
terrain evidence contributes neither exposure nor recovery. The listener
does not infer missed checks from elapsed time. Death and disconnect clear
the player's accumulated state.

### 18.7 Deferred Design

Local environmental contributors such as wind, precipitation amounts, and
soil change need separate input models. Crop quality remains outside the crop
performance model. An external plugin API needs a concrete integration before
implementation.

## 19. Preserved Principles

- `biome` is not a god/master domain.
- `biome` owns biome identity, resolution, profile, and plugin-owned ecological state.
- `seasons` is separate and orthogonal to `biome`.
- Feature domains such as `ore`, `crops`, `trees`, `animals`, and `player` interpret environmental context into behavior.
- Domain packages must not import Bukkit/Paper APIs.
- Bukkit, YAML, file I/O, database, and plugin lifecycle code belong outside domain.
