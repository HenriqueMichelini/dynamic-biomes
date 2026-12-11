# DynamicBiomes

DynamicBiomes is a Paper 1.21.4 plugin for biome- and season-aware Minecraft
gameplay. It adjusts ore drops, crop growth and harvests, tree generation,
and farm animal breeding, temperature stress, and death drops.

## Build and install

Use Java 21. From the repository root, run:

```sh
cd java
./gradlew test build --no-daemon
```

Copy `java/app/build/libs/dynamic-biomes-1.0.0.jar` to the Paper server's
`plugins/` directory and start the server. For the local Docker test server, run
`./server build-plugin` from the repository root to build the current checkout
and install it as `docker/server-data/plugins/dynamic-biomes.jar`. Paper loads
the new JAR the next time it starts. Run `./server restart --plugin` to build,
copy, and restart in one step. Compose pins Paper 1.21.4 build 232 and publishes
the development server on IPv4 loopback. Connect to `127.0.0.1:25566`.
GitHub Actions runs the Gradle build and checks the season and reload commands
on that Paper server.

## Commands

Use `/dynamicbiomes` or its shorter alias `/db`.

| Command | Behavior |
| --- | --- |
| `/db season` | Shows the current season. Works from the console. |
| `/db biome` | Shows the configured biome profile, effective temperature and humidity, and available sky and local storm conditions at the player's position. |
| `/db inspect` | Shows a targeted crop’s growth and yield factors, an ore’s drop policy and recorded origin, or a farm animal’s climate, breeding, temperature stress, and death-drop multiplier. |
| `/db hud [on\|off]` | Shows or changes your inspection HUD setting. |
| `/db diagnostics` | Shows gameplay telemetry, terrain sampling, ore-origin writes, and crop catch-up. Works from the console. Requires `dynamicbiomes.admin.diagnostics`. |
| `/db season set minecraft:winter` | Sets and persists a configured season. Requires `dynamicbiomes.admin.season`. |
| `/db reload` | Applies edited configuration. Requires `dynamicbiomes.admin.reload`. A failed reload keeps the current configuration active. |

Administrative permissions default to server operators. Biome, inspect, and
HUD commands require a player. To inspect, look at a supported ore, crop, cow,
sheep, pig, or chicken within five blocks. The nearest supported animal hitbox
wins if it is strictly closer than the first block hit. Blocks win ties and
block the view of animals behind them. Other entities are ignored.

Run `/db hud on` to show the current season and local biome at the top of the
screen. Hold your aim on an inspectable target to see a short summary of crop
readiness and growth or yield, ore drop eligibility, or animal breeding and
temperature stress. The HUD starts off and remembers your choice across
reconnects and restarts. Use `/db hud off` to hide it and `/db inspect` for
the full report. Crop growth chance is per eligible growth proposal. Ore
eligibility describes the local policy and recorded origin, so the usual
tool and Silk Touch rules still apply when you mine.

The biome command and gameplay rules use the stored noise biome for the target
block. At biome boundaries, the client's F3 screen can show a different biome
computed from surrounding cells.

Ore-origin diagnostics cover the time since plugin startup. The approximate
p95 is an upper bound from a fixed histogram of SQLite batch write attempts,
including failures. Ore-origin metrics survive `/db reload`.

Gameplay diagnostics show the number of eligible operations, their outcomes,
and an approximate p95 with the number of timing samples. Timing takes one
sample per 64 invocations and rotates its position to cover periodic work.
Work inside a scheduled batch contributes to outcome counts and shares the
batch's timing. The terrain sampler reports its block reads, backlog, and
cache since plugin startup.

Gameplay telemetry starts a new measurement window when the plugin starts or
when an operator re-enables collection. Reloads retain the window while
collection stays enabled. Paper logs report operational events as they occur.
When calculation logging is enabled, the plugin can also log one sample per
calculation type every 10 seconds, with the inputs, factors, and results already
available to the calculation. Aggregate reports are available on demand.

## Configuration

DynamicBiomes copies missing defaults to `plugins/dynamic-biomes/` on startup.
Existing YAML files stay byte-for-byte intact on startup and reload. Edit the
gameplay feature's YAML and run `/db reload`. The plugin validates all gameplay
files before applying a reload and keeps the active configuration if validation fails.

| File | Settings |
| --- | --- |
| `config.yml` | Ore-origin writer settings apply at startup. Player heat stress, crop catch-up, and telemetry settings apply with `/db reload`. |
| `biome-profiles.yml` | Normalized temperature, humidity, and soil fertility for all 54 Minecraft 1.21.4 Overworld biomes, including oceans and caves. |
| `season-cycle.yml` | Ordered calendar and optional automatic season advancement. Advancement is disabled by default. The initial delay and interval each default to 168,000 ticks, or seven Minecraft days (2 hours and 20 minutes at 20 TPS). |
| `season-profiles.yml` | Climate adjustments for each season in the calendar. |
| `ore-drops.yml` | All 16 ore blocks in 54 biomes have effective rules. Mining specialties average up to `1.75×` per block, with tradeoffs and a shared `1.00×` baseline. [Mining destinations and haul examples](docs/bundled-gameplay-calibration.md#ore-yields) |
| `crop-growth.yml` | Seasonal growth rules for wheat, carrots, potatoes, beetroot, cocoa, sweet berry bushes, melon stems, pumpkin stems, and nether wart. All nine have a base growth chance of `1.00`. |
| `crop-profiles.yml` | Environmental preferences for crops, with shared profiles for each fruit and its stem and neutral performance for nether wart by default. |
| `crop-yields.yml` | Seasonal harvest rules for wheat, carrots, potatoes, beetroot, cocoa, sweet berries, nether wart, melon slices, and pumpkins. |
| `tree-growth.yml` | Eligible forest trees grow at 100% in spring, 97% in summer, 86% in autumn, and 74% in winter. |
| `animal-breeding.yml` | Seasonal base probabilities for cows, sheep, pigs, and chickens under `animals → <animal> → seasonal-chances → <season>`. Omitted animals and seasons use a base chance of 1.0 before applying local climate. |

The `ore-origin-writer` section of `config.yml` accepts positive integers for
`queue-capacity` (4,096 slots), `batch-size` (128 changes), `retry-delay-ms`
(100 ms), and `shutdown-timeout-ms` (5,000 ms). Omitted settings use these
defaults. Restart the plugin to apply edits. `/db reload` keeps the existing
writer and its pending changes.

The optional `telemetry` section defaults to `enabled: true` and
`calculation-logs: false`. Set `calculation-logs: true` to sample calculations
in the Paper log. Set `enabled: false` to turn off aggregate collection and
calculation samples. Operational logs and the existing terrain, ore-origin,
and crop catch-up diagnostics remain available.

To adopt the bundled defaults on an existing server, back up the YAML files you
want to update. Merge the desired settings and run `/db reload`, or move those
files aside and restart to restore their bundled versions. Some biome entries
share values through YAML aliases.
When copying a `*name` alias, include the entry that defines `&name` above it,
or copy the values into a full mapping to tune that biome independently. A
profile accepts either `soil-fertility` or the legacy `fertility` key.

Both crop files include a commented override example. A biome override
replaces the entire rule for that crop. Other crops use their global rules.
The replacement rule uses a factor of 1.0 for any season it omits. Growth
also accepts the legacy direct crop map within each biome. Yield also
accepts legacy root-level biome entries alongside global `crops`. Use one
override form per growth biome and one biome layout per yield file.

Ore rules go under `biomes → <biome> → ores → <ore>`, with `multiplier → min/max`
and optional numeric `seasonal-factors` keyed by season ID. The optional
`defaults → multiplier → min/max` applies to each supported ore in listed
biomes. Use `<biome>: {}` to inherit all defaults. An explicit ore rule
replaces its default, and an omitted season uses 1.0. Without defaults,
each listed biome needs at least one ore rule. Unlisted biomes keep vanilla
drops and report an unsupported ore policy in `/db inspect` when a biome
profile is available.

Existing ore files can use the legacy root-level biome map, flat or nested
bounds, and `seasonal-adjustments` with `multiplier-factor` entries. A blank
legacy `seasonal-adjustments` uses neutral factors. Existing breeding files can
use a root-level animal map with direct season chances. Use one root layout
per file.

Ore and tree rules apply in biomes with a matching `biome-profiles.yml` entry.
Startup and successful reload log a warning for explicit biome or seasonal rules
without a matching profile and for biome profiles absent from Paper's biome
registry. Seasonal policies may use defined profiles that are outside the
active calendar.
Crop-wide growth and yield rules also apply wherever a biome has a profile. The
bundled tree rules cover forest. Silk Touch and player-placed ore retain vanilla
drops. For eligible natural ore, multipliers apply to the quantity Paper
already computed with Fortune.

The growth rules apply while melon and pumpkin stems mature. Mature stems spawn
fruit as usual. Use `melon` and `pumpkin` in `crop-yields.yml` for the fruit
blocks. Nether wart has neutral bundled growth and yield. Servers can tune it
in a biome with a configured profile. The bundled biome profiles cover the
Overworld.

Crops and farm animals use biome temperature and humidity adjusted by the
current season and local storm conditions. During a storm in a world with
skylight, humidity rises by `0.10–0.20` and temperature falls by
`0.07–0.15` under open sky in each supported biome. Both values stay within
the 0–1 scale. Roofs, leaves, and cave ceilings provide cover. Each biome
rolls its own intensity for the storm and keeps it
through thunder, `/db reload`, and a clean restart that resumes the saved storm.
Crop rain strength ranges from `0.60–0.90` during an exposed storm and uses
`0.50` in clear weather or under cover.

Breeding for cows, sheep, pigs, and chickens uses the mother's location. With
the bundled defaults in snowy plains in winter, breeding chances range from
45.5% to 49.0% in the strongest exposed storm and from 92.7% to 99.8% in clear
weather or under cover. In plains in spring in clear weather,
a successful attempt has a 45% chance of producing an extra baby.
A base chance of zero always blocks breeding. Death drops
use the animal's location and scale the meat, leather, wool, and feathers
already rolled by Paper. This also applies to cooked meat and Looting-adjusted
quantities. Animal inspection uses the target’s location and reports its biome,
current season, adjusted temperature and humidity, and climate suitability.
It shows the base and effective breeding chances for an eligible attempt and
the extra-baby chance after successful breeding. It also shows temperature
stress and any chance and damage per check, plus the multiplier for eligible
death drops. A missing biome or season profile is labeled as a neutral fallback.
Suitability and eligible death drops use 1.00×, breeding uses the seasonal base
chance, and temperature stress is skipped.

Those four species can also take temperature damage while ticking in a loaded
chunk. About every 30 seconds at normal tick speed, each animal gets an
independent chance of taking damage if its effective temperature
is below 0.30 or above 0.90 on the normalized 0–1 scale. More extreme
temperatures make hits more likely and more severe, up to a 50% chance and
two hearts per check. Repeated exposure can kill. With the bundled profiles
in clear weather, this can happen on snowy slopes in winter and in deserts
in summer.

A successful reload preserves the current season and restarts the configured
advancement countdown. The countdown uses active Paper server ticks and pauses
when the server pauses. To remove the current season from the calendar, select a
season that will remain in it before reloading. The plugin persists seasons in
`season-state.yml` and player-placed ore origins in `ore-origins.sqlite`. The
first SQLite startup imports player-placed entries from `ore-origins.yml` and
preserves the original YAML for recovery.

Ore placements and pistons moving ore can be cancelled while the write queue is
full. Accepted breaks and explosions retain their cleanup for retry. A normal
shutdown gives the writer the configured timeout to drain and logs pending
changes if the deadline expires. A hard crash can lose uncommitted origin
changes.

Crop yield rules scale captured produce when players break mature crops or
fruit blocks. Players also get the berry yield adjustment when picking or
breaking a bush with berries at either harvestable stage. Paper handles the
bush reset after picking. Melon rules scale slices after Fortune and keep the
whole melon from Silk Touch. The plugin adds no slices above nine per melon
and no extra placeable pumpkins. A pumpkin rule can reduce its yield.
Villager, fox, and water-driven harvests use vanilla yield.

Paper 1.21.4 can report dispenser bone meal as natural tree growth. A crop
growth event can also look the same when bone meal advances just one stage.
Those events can be affected by the configured growth rules. Breeding chance
is evaluated after feeding, so a failed breeding attempt still uses the food.

### Crop catch-up

To enable catch-up, add or edit this section in `config.yml` and run `/db reload`.

```yaml
crop-catch-up:
  enabled: true
  max-active-ticks: 24000
```

Catch-up is off by default. Paper must discover a crop while its chunk is
loaded and observe eligible growing conditions at unload. Players returning
to a farm may see crops advance over several ticks. Catch-up changes crop
age only. Melon and pumpkin stems can mature, and sweet berry bushes can
become harvestable. Paper handles fruit spawning, harvest, drops, and
automation through normal loaded gameplay.

Credit covers the most recent active server ticks of each absence. The default
cap is 24,000 ticks, about 20 minutes at 20 TPS. Set a whole number between 1
and 120,000. Empty-server pauses, frozen ticks, and time spent loaded or in
the catch-up queue earn no credit. Ticks with `randomTickSpeed=0` contribute
zero growth opportunities. The estimate uses the season and random tick speed
sampled at the start of each active tick, including manual season changes, and
uses neutral storm conditions.

A restart or successful gameplay reload clears pending credit. A failed reload
keeps it. While enabled, `/db diagnostics` shows evaluated crops, successful
age advances, skipped crops, queued crops, and capacity skips since the last
successful reload or startup. Protection plugins listening to Paper's
`BlockGrowEvent` can cancel catch-up. Discovery and credit storage are bounded,
so a busy server may skip credit for some crops. To run the dense farm
return test with a local Paper 1.21.4 build 232 launcher, use
`java/paper-tests/crop-catch-up/run-dense-return.sh /path/to/paper-1.21.4-232.jar`.
See the [crop catch-up verification results](docs/crop-catch-up-verification.md).

## Paper benchmark

The [approved separate-core PC reference](docs/paper-release-reference.md)
defines the current release comparison at 208 active players. Both orders
passed for the tested candidate. The matched historical Cloud replay and
shared-core comparison have recorded failures.

### Historical broadcast retest

The broadcast retest established **208 players** as the highest confirmed
passing stage with DynamicBiomes on stock Paper at `randomTickSpeed=3`. The test
world was regenerated from the recovered benchmark fixture. Treat these
results as specific to that workload and environment.

| Players | Unprofiled passes | p95 tick time | Ticks over 50 ms |
| --- | ---: | ---: | ---: |
| 192 | 2/2 | 30.8–33.0 ms | 0.25–0.87% |
| 208 | 2/2 | 33.2–34.8 ms | 0–0.50% |

All eight valid captures sustained at least 19 TPS, with zero rejected ore
placements and zero failed ore-origin write batches. At 208 players, the two
probe runs averaged 0.55–0.72 ms per tick in chunk broadcasts, including
0.28–0.39 ms in Netty write submission. Entity ticking and random block
ticking accounted for more time in the slow-tick Spark capture.

Use `randomTickSpeed=3` when reproducing this baseline. Keep the Paper/Netty
probe in the benchmark harness. For work to raise capacity, profile entity
ticking and random block ticking at the next reproducible failing stage.

The retest is documented in `paper-broadcast-evidence.zip`, which contains the
harness, probe, captures, and startup logs. The rebuilt plugin JAR matched the
original checksum and passed its Gradle tests.

## Sources for the bundled defaults

The [bundled gameplay calibration](docs/bundled-gameplay-calibration.md) records
the station normals, soil and geological analogues, agronomy and livestock
references, and how those sources translate into normalized gameplay values.
It includes the reviewed biome aliases, seasonal cadence, and ore ranges.
