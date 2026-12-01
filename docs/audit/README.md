# DynamicBiomes repository audit

Reviewed commit `155a234738be5f74ea237bd859d9fd52f7675bd8` on December 1, 2026. The reports cover all six gameplay and environmental bounded contexts, the Spatial shared kernel, plugin runtime, architecture enforcement, and build and local operations.

Found **46 issues and gaps** across ten reports. One is high severity, 12 are medium, and 33 are low. Findings include confirmed defects, missing capabilities or safeguards, implementation inconsistencies, and cases that need live verification. The reports identify the evidence and impact for each finding.

Use the remediation prompt to recheck, assign, implement, and verify the findings against the current checkout. Source citations in the individual reports point to the audited commit. [Orchestration prompt](orchestration-prompt.md)

The remediation tracker records the outcome and verification evidence for all 46 IDs. [Remediation tracker](remediation.md)

## Follow-up evidence on `main`

At publication, `main` had advanced to `b8f0fff`. These changes affect the disposition of several findings in the original audit.

- **ORE-01, ORE-03, and ORE-06.** Runtime origin storage now uses SQLite. The follow-up acceptance report covers legacy migration, retries, graceful shutdown, and diagnostics. The legacy YAML importer still uses SnakeYAML's default document size limit. Large legacy files and interrupted shutdown remain cases to recheck. [Ore-origin acceptance report](../acceptance/ore-origins-2026-12-01/report.md) · [Legacy importer](https://github.com/HenriqueMichelini/dynamic-biomes/blob/b8f0fffa7d7f0565ac59fd246d4b741523b18d13/java/app/src/main/java/io/github/henriquemichelini/dynamicbiomes/ore/origin/infrastructure/LegacyOreOriginReader.java#L26-L36)
- **BUILD-01.** Gradle now declares the plugin archive as a packaged-test input. [Current task definition](https://github.com/HenriqueMichelini/dynamic-biomes/blob/b8f0fffa7d7f0565ac59fd246d4b741523b18d13/java/app/build.gradle.kts#L65-L75)
- **BIOME-01 and ANIMAL-02.** Bundled profiles now cover the Overworld, and the README documents the profile prerequisite for feature rules. The breeding provider now identifies the animal, season, and file for out-of-range chances. The animal handoff also records live Paper coverage for breeding and reload. [Configuration documentation](https://github.com/HenriqueMichelini/dynamic-biomes/blob/b8f0fffa7d7f0565ac59fd246d4b741523b18d13/README.md#L81-L83) · [Breeding diagnostics change](https://github.com/HenriqueMichelini/dynamic-biomes/commit/b8f0fffa7d7f0565ac59fd246d4b741523b18d13) · [Animal handoff](../animal-domain-handoff.md)

## Findings to review first from the baseline

- **ORE-01 · HIGH.** The ore origin repository can successfully write a snapshot that a fresh repository cannot read. An isolated Java 21 check reproduced the failure with both SnakeYAML versions used by the build and Paper. Once the persisted data cannot load, ore-origin tracking and configured ore drops are affected. [Ore report](ore.md)
- **ORE-02 and CROP-01 · MEDIUM.** Accepted ore and crop yield multipliers can fail during drop calculation or produce excessive stack allocation on the server thread. The ore calculation failure was reproduced in isolation. The allocation paths were verified in source. [Ore report](ore.md) · [Crops report](crops.md)
- **BIOME-01 · MEDIUM.** Explicit ore, crop, and tree rules can remain inactive after successful configuration validation because their biome also needs a static profile. [Biome report](biome.md)
- **SEASON-01 · MEDIUM.** The season settings accept tick values that the Paper 1.21.4 scheduler cannot honor. This was verified against Paper's scheduling implementation. [Seasons report](seasons.md)
- **BUILD-01 · MEDIUM.** An isolated Gradle run rebuilt the JAR after a resource change while leaving the packaged-plugin tests `UP-TO-DATE`. [Build and operations report](build-and-operations.md)

## Reports by subdomain

| Report | Reviewed scope | High | Medium | Low |
| --- | --- | ---: | ---: | ---: |
| [Animals](animals.md) | Seasonal breeding, eligible species, Paper breeder metadata | 0 | 1 | 1 |
| [Biome](biome.md) | Identity, profiles, biome resolution, ecological observations | 0 | 2 | 1 |
| [Crops](crops.md) | Identity, crop performance, growth, harvesting, inspection | 0 | 3 | 7 |
| [Ore](ore.md) | Identity, drop policy, origin tracking, persistence, diagnostics | 1 | 3 | 4 |
| [Seasons](seasons.md) | Identity, climate profiles, calendar, scheduling, persisted state | 0 | 2 | 3 |
| [Spatial](spatial.md) | World and block identity, ecological regions | 0 | 0 | 1 |
| [Trees](trees.md) | Growth eligibility, biome and season policy, Paper event location | 0 | 0 | 2 |
| [Plugin runtime](pluginruntime.md) | Startup, reload, commands, listener and task installation | 0 | 0 | 3 |
| [Architecture](architecture.md) | Published contracts and dependency enforcement | 0 | 0 | 3 |
| [Build and operations](build-and-operations.md) | Gradle, packaged tests, Docker, and development workflow | 0 | 1 | 8 |
| **Total** | | **1** | **12** | **33** |

High means a significant failure involving persisted data or an important runtime path. Medium covers functional defects, actionable configuration failures, and integration or verification gaps with meaningful impact. Low covers limited-impact edge cases, diagnostic and documentation gaps, and narrower coverage gaps. Findings describe risks at the reviewed commit. Documented design deferrals are recorded in coverage notes.

## Baseline verification

- Ran `cd java && ./gradlew test build --no-daemon --console=plain` using Java 21. The build executed all seven actionable tasks. All **541 ordinary tests and 17 packaged MockBukkit tests passed**, with zero failures, errors, or skips.
- Inspected the built JAR for the plugin entry point, descriptor, and nine configuration defaults. Verified shell syntax and rendered Docker Compose configuration.
- Ran isolated checks for large ore-origin persistence, ore quantity bounds, permissive biome profile parsing, and packaged-test invalidation. Traced Paper-dependent findings against the Paper 1.21.4 API, server source, or Minecraft server bytecode as indicated in the reports.
- Live Paper gameplay, cross-plugin event ordering, storage latency, and container startup remain unverified. The reports identify where those checks could affect a conclusion.
