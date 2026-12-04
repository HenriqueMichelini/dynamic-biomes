# Use elevation and burial depth for local climate

Use world sea level as the elevation reference so mountain farms are cooler than lowland farms in the same biome, while outdoor humidity still comes from biome, season, and storms. Use shelter and burial depth to identify caves, including player excavations, and let lower caves become warmer and more humid while retaining their biome and season baselines. Sustained hot, humid air warns players before dealing damage, and accumulated heat stress fades in cooler or drier air so briefly leaving a hazardous area does not reset the grace period.

Classify caves from current terrain so digging and building can change local climate. Apply the same burial-depth and substantial-cover requirements to natural terrain and constructed cover. Cap the number of block reads per climate query and use only already-loaded chunks so an exposure check cannot trigger synchronous chunk loading.

Share a hard terrain sampling budget across all cave checks in a server tick. Aim for cave updates within about one second under ordinary load, and defer work when the budget is exhausted. Deferred checks cannot add player heat exposure or trigger damage.

Reserve part of the shared budget for player heat checks and guarantee progress to the oldest pending work with the rest. Either group can use unused capacity within the same cap.

Verify server impact with paired runs of the documented 208-player Paper benchmark and verify cave detection separately with cold caches and repeated terrain edits. Check tick latency, sampling limits, chunk loads, and how long cave checks stay pending before choosing the production budget.

Enable player heat damage by default and let server owners turn it off in `config.yml`. Apply the setting on `/db reload`. Turning it off clears accumulated player exposure so re-enabling starts a fresh grace period.
