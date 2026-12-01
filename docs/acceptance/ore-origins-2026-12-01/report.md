# DynamicBiomes ore-origin acceptance report

**December 1, 2026 · Seven Pass · Zero Fail · Zero Blocked**

A player used a Minecraft Java 1.21.4 client against the built plugin on Paper
`1.21.4-232-ver/1.21.4@12d8fe0`. The run used disposable loopback servers on
ports 25567 and 25568. All times are local to America/Sao_Paulo. Both servers
stopped cleanly and both SQLite write locks were rolled back.

The tested checkout was commit `df20a788849abeaad7e4c2f7dc7f07938f459cc2`.
On Java `21.0.11+9-LTS-211`, running
`./gradlew --offline --no-daemon --rerun-tasks test build` from `java/`
passed all 560 tests in `test` and all 24 tests in `pluginTest`.

The built and installed `dynamic-biomes-1.0.0.jar` both had SHA-256
`08abdb83f1dc14d1625ac58077f925793a8247aaa84ae2d44ea6aa707c2054bf`.
The Paper archive hash is also recorded. [SHA-256 digests](evidence/sha256.txt)

## 1. Placement and drops — Pass

The disposable `minecraft:plains` policy fixed the iron-ore multiplier at
`2.0` with no seasonal adjustment. The player used survival mode, started
each trial with only the specified pickaxe, and inspected the targeted ore
before mining it. All coordinates are in `world`.

| Position | Tool | `/db inspect` origin and eligibility | Expected drops | Observed drops |
| --- | --- | --- | --- | --- |
| `(0, 80, 0)` | Plain iron pickaxe | `natural/untracked`, yes | 2 raw iron | 2 raw iron |
| `(4, 80, 0)` | Plain iron pickaxe | `player-placed`, no | 1 raw iron | 1 raw iron |
| `(8, 80, 0)` | Silk Touch | `natural/untracked`, yes | 1 iron ore, 0 raw iron | 1 iron ore, 0 raw iron |
| `(12, 80, 0)` | Silk Touch | `player-placed`, no | 1 iron ore, 0 raw iron | 1 iron ore, 0 raw iron |

The first plain-pickaxe count included a neighboring fixture. The clean retest
of `(0, 80, 0)` supplied the accepted count. [Client transcript](evidence/client-inspect.txt) · [Paper run](evidence/paper-default.txt) · [Fixture settings](evidence/fixture-settings.txt)

## 2. Break and replacement — Pass

At `world (4, 80, 0)`, the original placed ore yielded vanilla drops before its
marker cleared. The command-created replacement then reported
`natural/untracked` and yielded two raw iron. The next player-placed replacement
reported `player-placed`. A wooden pickaxe broke it with zero drops and cleared
the marker. The next command-created ore at the same coordinate again reported
`natural/untracked`. [Client transcript](evidence/client-inspect.txt) · [SQLite row observations](evidence/sqlite-row-observations.txt)

## 3. Piston chains — Pass

In `world`, a sticky piston and slime carriage moved the two adjacent iron
ores from `x=23` to `x=24` at `y=81, z=10–11`. Retraction pulled both ores
back. At both destinations, `/db inspect` reported `player-placed` at
`z=10` and `natural/untracked` at `z=11`. SQLite showed the marker following
the placed ore and the vacated coordinates clear. After restart,
`(23, 81, 10)` still reported `player-placed` and the SQLite row remained.
[Client transcript](evidence/client-inspect.txt) · [SQLite row observations](evidence/sqlite-row-observations.txt) · [Restart snapshot](evidence/sqlite-snapshots.txt)

## 4. Explosions and world isolation — Pass

TNT at `world (37.5, 80, 12.5)` destroyed the marked ore at `(38, 80, 12)`
and cleared its marker. A placement retry added an extra marked ore at
`(38, 81, 11)` inside the blast, and its marker cleared too. The ore outside
the blast at `(49, 80, 12)` survived and still reported `player-placed`.

Before mining either copy at `(58, 80, 12)`, read-only SQLite queries showed
one marker in `world` under `a4d2448e-abf5-4eb0-bf8a-078133d75139` and one
in `world_nether` under `82b5cc18-1935-462c-9407-97fe2468326b`. Mining the
Overworld copy cleared its row. The Nether ore and row survived.
[Paper run](evidence/paper-default.txt) · [Before and after SQLite snapshots](evidence/sqlite-snapshots.txt)

## 5. Burst, full queue, and retry — Pass

With the default queue capacity of 4,096 and batch size of 128, the player
placed and broke 16 ores in creative at `world x=4–19, y=80, z=26`. The
successful batch count rose from 16 to 48 with zero failures, and the
writer returned to zero pending changes and the three pre-burst markers.

| Timing measure | Observed |
| --- | --- |
| Paper average tick time across the 37 samples | 0.3–0.6 ms |
| Paper tick p95 across the same 100-tick windows | 0.5–1.6 ms |
| Approximate SQLite batch p95 for the default run as of the final sample | ≤1.500 ms |

The Paper measurements came from `tick query` during and immediately after the
burst. SQLite batch p95 came from `/db diagnostics`.
[Tick and persistence measurements](evidence/tick-timings.txt)

On a restart with capacity two and batch size one, a separate connection held
`BEGIN IMMEDIATE` against the disposable database without editing rows. The
first placement at `world (5, 80, 32)` reported `player-placed` and
`Eligible for multiplier: no` while its SQLite row was still absent. A second
placement at `(8, 80, 32)` filled the queue. Placement at `(11, 80, 32)`
was rejected. The sticky piston at `(22, 80, 10)` stayed retracted when
powered. Its ore at `(23, 81, 10)` still reported `player-placed`, and
the intended destination at `(24, 81, 10)` stayed empty.

The player broke `(5, 80, 32)` while the queue was full and collected one
raw iron. The writer reported `SQLITE_BUSY` during the lock. After rollback,
three single-change batches succeeded. The snapshots showed that the
deferred removal took effect after the earlier addition at the reused
coordinate. The relative commit order of the two distinct-coordinate adds
was inferred from the FIFO writer path. A later player placement at
`(5, 80, 32)` reported `player-placed` and persisted.

| `/db diagnostics` checkpoint | Live markers | Pending groups | Deferred removals | Successful batches |
| --- | ---: | ---: | ---: | ---: |
| Before the lock | 3 | 0 | 0 | 0 |
| First accepted placement | 4 | 1 | 0 | 0 |
| Full queue | 5 | 2 | 0 | 0 |
| After full-queue break | 4 | 3 | 1 | 0 |
| After rollback and drain | 4 | 0 | 0 | 3 |
| After same-coordinate replacement | 5 | 0 | 0 | 4 |

[Queue and retry log](evidence/paper-queue-and-restart.txt) · [SQLite checkpoints](evidence/sqlite-snapshots.txt)

## 6. Reload and graceful restart — Pass

With three pending groups and one deferred removal, `/db reload` reported
`DynamicBiomes configuration reloaded.` The failure counter advanced from
1,052 to 1,053 across the reload, and the pending counts stayed at three and
one. The ore at `world (8, 80, 32)` still reported `player-placed`. With
capacity three on disk, the running two-slot queue continued to reject the
third placement.

After restart, three slots accepted ore at `x=11, 14, 17` and rejected the
fourth attempt at `x=20`, all at `world y=80, z=32`. The player then broke
the replacement at `(5, 80, 32)`. The separate graceful stop began with
`Pending ore-origin changes: 4 (1 deferred removals)` and zero successful
batches for that run. The lock was rolled back after the log recorded plugin
disable beginning. After restart, all three new markers were in SQLite,
the removed marker was absent, and diagnostics reported seven tracked
origins with zero pending. Live inspections reported `player-placed` for
the restored addition at `(11, 80, 32)` and `natural/untracked` for a
command-created ore at the cleared coordinate.
[Reload and shutdown log](evidence/paper-queue-and-restart.txt) · [Before-stop and after-startup rows](evidence/sqlite-snapshots.txt) · [Client transcript](evidence/client-inspect.txt)

## 7. Legacy migration — Pass

On fresh disposable plugin data, the first startup imported the
`PLAYER_PLACED` entry at `world (32, 80, 26)` and left the `NATURAL`
entry at `(36, 80, 26)` untracked. The client confirmed those origins.
Mining the imported ore yielded one raw iron and cleared its marker.
After another restart, the imported block position was still air, the
natural fixture was intact, SQLite held zero ore rows, and diagnostics
reported `Tracked ore origins: 0`. The legacy YAML compared byte for byte
with the seed after import and after the final restart.
[Migration log](evidence/paper-migration.txt) · [SQLite checkpoints](evidence/sqlite-snapshots.txt) · [Exact seed bytes](evidence/legacy-seed.yml.txt) · [YAML digests](evidence/sha256.txt)

## Evidence notes

The archive contains selected Paper log lines, the client inspection transcript,
read-only SQLite query output, measured timings, and the disposable fixture
settings. The log excerpts use `TestPlayer` for the in-game name and omit
connection identifiers. SQLite snapshots retain the disposable world UUIDs.
No plugin defects surfaced.
