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
| `/db biome` | Shows configured biome temperature, humidity, and soil fertility, along with available regional sky observation at the player's position. |
| `/db inspect` | Shows the targeted crop's growth and yield factors or ore's drop policy and recorded origin. |
| `/db diagnostics` | Shows tracked origins, pending changes, deferred removals, SQLite batch counts, and the latest write failure. Works from the console. Requires `dynamicbiomes.admin.diagnostics`. |
| `/db season set minecraft:winter` | Sets and persists a configured season. Requires `dynamicbiomes.admin.season`. |
| `/db reload` | Applies edited configuration. Requires `dynamicbiomes.admin.reload`. A failed reload keeps the current configuration active. |

Administrative permissions default to server operators. Biome and inspect
commands require a player. Inspect also requires looking at a supported block.
The biome command and gameplay rules use the stored noise biome for the target
block. At biome boundaries, the client's F3 screen can show a different biome
computed from surrounding cells.

Diagnostics cover the time since plugin startup. The approximate p95 is an
upper bound from a fixed histogram of SQLite batch write attempts, including
failures. Metrics survive `/db reload` and reset on a full plugin restart.

## Configuration

DynamicBiomes copies missing defaults to `plugins/dynamic-biomes/` on startup. Existing
files keep their settings. Edit the gameplay feature's YAML and run `/db reload`.
Unrecognized settings in `crop-growth.yml`, `crop-yields.yml`, or `crop-profiles.yml` fail validation.

| File | Settings |
| --- | --- |
| `config.yml` | Ore-origin write queue, batch size, retry delay, and shutdown timeout. Applies at plugin startup. |
| `biome-profiles.yml` | Temperature, humidity, and soil fertility for all 54 Minecraft 1.21.4 Overworld biomes, including oceans and caves. Forest has 0.50 for all three values. |
| `season-cycle.yml` | Ordered calendar and optional automatic season advancement. Advancement is disabled by default. |
| `season-profiles.yml` | Climate adjustments for each season in the calendar. |
| `ore-drops.yml` | Ore multipliers for all 54 Minecraft 1.21.4 Overworld biomes. Forest keeps its original ranges, and the other biomes use a neutral `1.0` multiplier for all 16 ores. |
| `crop-profiles.yml` | Environmental preferences for wheat, carrots, potatoes, and beetroot. |
| `crop-growth.yml`, `crop-yields.yml` | Crop-wide tuning and optional season factors. Existing rules for a specific biome and crop take precedence. |
| `tree-growth.yml` | Chances of eligible tree generation by biome and season. The bundled forest rule leaves spring at its vanilla rate. |
| `animal-breeding.yml` | Optional base chances for player-fed cows, sheep, pigs, and chickens by season. The bundled file uses a base chance of 1.0 before applying local climate. |

The `ore-origin-writer` section of `config.yml` accepts positive integers for
`queue-capacity` (4,096 slots), `batch-size` (128 changes), `retry-delay-ms`
(100 ms), and `shutdown-timeout-ms` (5,000 ms). Omitted settings use these
defaults. Restart the plugin to apply edits. `/db reload` keeps the existing
writer and its pending changes.

To adopt the expanded profiles on an existing server, back up `biome-profiles.yml`.
Merge the desired entries and run `/db reload`, or move the file aside and restart
to install all 54 defaults. Some entries share values through YAML aliases.
When copying a `*name` alias, include the entry that defines `&name` above it,
or copy the values into a full mapping to tune that biome independently.

To adopt the expanded ore rules, back up `plugins/dynamic-biomes/ore-drops.yml`.
In a separate directory, extract the defaults with
`jar xf /path/to/dynamic-biomes-1.0.0.jar ore-drops.yml` using the new JAR.
Copy missing biome blocks into the server file. For biomes already configured,
add missing ore entries under `ores` and keep your existing rules. Run
`/db reload` after saving the changes.

Ore and tree rules apply in biomes with a matching `biome-profiles.yml` entry.
Startup and successful reload log a warning for explicit biome or seasonal rules
without a matching profile and for biome profiles absent from Paper's biome
registry. Seasonal policies may use defined profiles that are outside the
active calendar.
Crop-wide growth and yield rules also apply wherever a biome has a profile. The
bundled tree rules cover forest. Silk Touch and player-placed ore retain vanilla
drops. For eligible natural ore, multipliers apply to the quantity Paper
already computed with Fortune.

Cows, sheep, pigs, and chickens use biome temperature and humidity adjusted
by the current season. Breeding uses the mother's location. With the bundled
profiles, snowy plains in winter has about a 30% breeding chance at the
default base chance, and plains in spring has a 30% chance of twins after a
successful attempt. A base chance of zero always blocks breeding. Death drops
use the animal's location and scale the meat, leather, wool, and feathers
already rolled by Paper. This also applies to cooked meat and Looting-adjusted
quantities. Climate is neutral when a biome profile is missing.

Those four species can also take temperature damage while ticking in a loaded
chunk. About every 30 seconds at normal tick speed, each animal gets an
independent chance of taking damage if its season-adjusted biome temperature
is below 0.30 or above 0.90 on the normalized 0–1 scale. More extreme
temperatures make hits more likely and more severe, up to a 50% chance and
two hearts per check. Repeated exposure can kill. With the bundled profiles,
this can happen in snowy plains in winter and in deserts in summer.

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
