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
| `/db diagnostics` | Shows tracked origins, pending changes, deferred removals, SQLite batch counts, and the latest write failure. Works from the console. Requires `dynamicbiomes.admin.diagnostics`. |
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

Diagnostics cover the time since plugin startup. The approximate p95 is an
upper bound from a fixed histogram of SQLite batch write attempts, including
failures. Metrics survive `/db reload` and reset on a full plugin restart.

## Configuration

DynamicBiomes copies missing defaults to `plugins/dynamic-biomes/` on startup.
Existing YAML files stay byte-for-byte intact on startup and reload. Edit the
gameplay feature's YAML and run `/db reload`. The plugin validates all gameplay
files before applying a reload and keeps the active configuration if validation fails.

| File | Settings |
| --- | --- |
| `config.yml` | Ore-origin write queue, batch size, retry delay, and shutdown timeout. Applies at plugin startup. |
| `biome-profiles.yml` | Normalized temperature, humidity, and soil fertility for all 54 Minecraft 1.21.4 Overworld biomes, including oceans and caves. |
| `season-cycle.yml` | Ordered calendar and optional automatic season advancement. Advancement is disabled by default. The initial delay and interval each default to 168,000 ticks, or seven Minecraft days (2 hours and 20 minutes at 20 TPS). |
| `season-profiles.yml` | Climate adjustments for each season in the calendar. |
| `ore-drops.yml` | All 16 ores in the 54 listed biomes use a `1.00` multiplier. Forest specifies each range explicitly and the other biomes inherit the shared range. |
| `crop-profiles.yml` | Environmental preferences for wheat, carrots, potatoes, and beetroot. |
| `crop-growth.yml`, `crop-yields.yml` | All four crops start with a base growth chance of `1.00` and a yield range of `0.98–1.12`, with crop-specific seasonal factors. |
| `tree-growth.yml` | Eligible forest trees grow at 100% in spring, 95% in summer, 85% in autumn, and 70% in winter. |
| `animal-breeding.yml` | Seasonal base probabilities for cows, sheep, pigs, and chickens under `animals → <animal> → seasonal-chances → <season>`. Omitted animals and seasons use a base chance of 1.0 before applying local climate. |

The `ore-origin-writer` section of `config.yml` accepts positive integers for
`queue-capacity` (4,096 slots), `batch-size` (128 changes), `retry-delay-ms`
(100 ms), and `shutdown-timeout-ms` (5,000 ms). Omitted settings use these
defaults. Restart the plugin to apply edits. `/db reload` keeps the existing
writer and its pending changes.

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
the bundled defaults in clear weather, breeding chances in snowy plains in
winter range from about 46% to 50% across the four species. In plains in
spring, a successful attempt has a 50% chance of producing an extra baby.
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
two hearts per check. Repeated exposure can kill. With the bundled profiles,
this can happen on snowy slopes in winter and in deserts in summer.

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

Crop yield rules apply to captured drops from players breaking mature crops.
Villager harvests and water-driven harvests use vanilla yield.

Paper 1.21.4 can report dispenser bone meal as natural tree growth. A crop
growth event can also look the same when bone meal advances just one stage.
Those events can be affected by the configured growth rules. Breeding chance
is evaluated after feeding, so a failed breeding attempt still uses the food.

## Sources for the bundled defaults

- **Biomes.** Observed climate normals in Phoenix and Hilo anchor the hot, dry
  and humid tropical analogues. Köppen–Geiger climate classes guide the order
  of warmth and wetness. The normalized biome values are gameplay estimates.
  FAO soil descriptions guide relative crop support, with deep grassland and
  alluvial soils scoring higher than sandy, shallow, saline, and waterlogged
  soils. Oceans, caves, and fictional biomes use physical analogues and
  Minecraft's biome descriptions. [Köppen–Geiger climate classification](https://doi.org/10.1038/s41597-023-02549-6) · [NOAA Phoenix normals](https://www.weather.gov/psr/19912020Normals) · [NOAA Hilo normals](https://www.ncei.noaa.gov/access/services/data/v1?dataset=normals-monthly-1991-2020&format=pdf&stations=USW00021504) · [FAO world soils](https://www.fao.org/4/y1899e/y1899e00.htm) · [NOAA ocean temperature](https://oceanexplorer.noaa.gov/ocean-fact/temp-vary/) · [NPS cave conditions](https://www.nps.gov/maca/faqs.htm) · [Mojang biome descriptions](https://help.minecraft.net/hc/en-us/articles/360046470431-Minecraft-Types-of-Biomes)
- **Seasons.** The Minneapolis–St. Paul 1991–2020 station normals supply
  observed temperature and precipitation inputs. The temperature adjustment
  scales each season's mean departure from the annual mean in degrees Celsius
  by `0.35 × 0.014 / 0.526`. The humidity adjustment uses precipitation as a
  proxy for wetness. It scales each season's relative departure from one
  quarter of annual precipitation by `0.20` and caps it at `±0.10`. Both
  adjustments are rounded to two decimals. [Minnesota DNR climate normals](https://www.dnr.state.mn.us/climate/journal/twin-cities-normals-1991-2020-compared-1981-2010.html) · [NOAA station normals](https://www.ncei.noaa.gov/access/services/data/v1?dataset=normals-monthly-1991-2020&endDate=9996-12-31&format=pdf&startDate=0001-01-01&stations=USW00014922)
- **Crops and trees.** Cool growing temperatures, moisture needs, and light
  preferences guide the crop settings. Spring growth and winter dormancy
  guide the forest tree chances. The normalized preferences and seasonal
  factors are gameplay estimates. [University of Minnesota wheat guidance](https://blog-crop-news.extension.umn.edu/2021/06/heat-stress-on-small-grains.html) · [Virginia Tech carrot and beet guidance](https://www.pubs.ext.vt.edu/426/426-422/426-422.html) · [FAO potato guidance](https://www.fao.org/4/i2800e/i2800e07.pdf#page=99) · [USDA Forest Service tree phenology](https://www.fs.usda.gov/pnw/pubs/journals/pnw_2016_harrington001.pdf)
- **Animals.** Autumn breeding in sheep, heat stress in cattle and pigs,
  and daylight-related reproduction in chickens guide the seasonal base
  chances. The probabilities are gameplay estimates and local climate
  further adjusts them. [Ontario sheep reproduction guidance](https://www.ontario.ca/page/sheep-reproduction-basics-and-conception-rates) · [University of Minnesota dairy heat stress](https://extension.umn.edu/agriculture/animals-and-livestock/dairy/heat-stress-in-dairy-cattle) · [University of Minnesota swine heat stress](https://extension.umn.edu/agriculture/animals-and-livestock/swine/heat-stress-in-swine-affects-production) · [Penn State poultry lighting guidance](https://extension.psu.edu/artificial-lighting-for-winter-egg-production)
- **Ores.** Mineral deposit models describe where resources concentrate.
  The bundled rules preserve vanilla yield per ore block and use Minecraft's
  existing world generation to determine abundance. [USGS mineral deposit models](https://pubs.usgs.gov/publication/ds64) · [Mojang ore distribution](https://feedback.minecraft.net/hc/en-us/articles/4415128577293-Minecraft-Java-Edition-1-18)
