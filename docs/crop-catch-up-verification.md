# Crop catch-up verification

The feature is opt-in. The local functional checks used Paper 1.21.4
build 232 (`12d8fe0`) and Temurin Java 21.0.13.1+2. The issue #9 candidate
passed both orders of the 208-player comparison on the benchmark PC.

## 208-player Paper release gate

The replay used Fedora kernel `7.3.7-200.fc44.x86_64`. The archived
reference used `7.3.6-200.fc44.x86_64`. The reported CPU topology kept
Paper on four physical cores and Node on two separate physical cores.
The host reported Oracle Java 21.0.11 and Node 24.15.0. The candidate's
SHA-256 matched the locally tested JAR
`109639f4f96cffe05a669ac802dadb90344c2e7710a5addd5e044815c1f9444c`.
[Approved Paper release reference](paper-release-reference.md)

| Run order | p95 change / limit (ms) | p99 change / limit (ms) | Ticks over 50 ms change / limit (pp) | Verdict |
| --- | ---: | ---: | ---: | --- |
| Baseline → candidate | −2.746 / +2.307 | −17.452 / +8.016 | −0.249 / +0.500 | PASS |
| Candidate → baseline | −0.630 / +2.101 | −1.568 / +4.830 | −0.125 / +0.500 | PASS |

Changes are candidate minus baseline. All eight captures held 208
clients for 802 recorded ticks each. Minimum rolling TPS was 19.879,
and every capture recorded zero rejected ore placements and zero failed
ore-origin writes. The opening and closing baseline-only pairs differed
by 0.503 ms and 1.458 ms in p99 respectively. The candidate bundle
includes the submitted replay summary and host record.

## Wheat calibration

The test used three seeded matched farm pairs at each interval and
`randomTickSpeed=3`. Each comparison paired unloaded wheat with wheat
that received Paper's native chunk tick once per active tick. Wet soil had
a water source and dry soil stayed out of its range. The farms had open
sky and clear weather. Each wet row summarizes 132 wheat plants per
treatment and each dry row summarizes 165.

| Active minutes at 20 TPS | Soil | Ticking mean age | Catch-up mean age | Ticking mature share | Catch-up mature share |
| ---: | --- | ---: | ---: | ---: | ---: |
| 5 | Wet | 0.470 | 0.553 | 0.00% | 0.00% |
| 5 | Dry | 0.255 | 0.248 | 0.00% | 0.00% |
| 10 | Wet | 0.932 | 0.939 | 0.00% | 0.00% |
| 10 | Dry | 0.448 | 0.400 | 0.00% | 0.00% |
| 20 | Wet | 2.106 | 1.962 | 2.27% | 1.52% |
| 20 | Dry | 1.115 | 0.933 | 0.00% | 0.00% |

The scheduler evaluated all 891 unloaded plants. The largest pooled
difference was 0.182 stages, or 2.6% of wheat's seven-stage range.
The largest pooled mature-share difference was 0.75 percentage points.
One individual 20-minute wet trial differed by 0.705 stages.

## Dense farm return

The Paper test runner stages 32 crops per chunk, unloads each chunk,
and returns all eight
chunks in the same tick. It checks admission of all 256 crops, resolution
within five seconds, the global 16-check and 16-write limits, zero chunk
loads or tickets from DynamicBiomes, one protection cancellation, and
one stale age. The runner evaluated 256 crops and advanced 254 in
1.022 seconds. It peaked at 16 checks and 16 writes in one tick. Both
the protected wheat and the naturally advanced wheat kept their ages.
[Paper test runner](../java/paper-tests/crop-catch-up/run-dense-return.sh)

When several farms unloaded together in an exploratory run, the unload
confirmation deadline limited admission to 226 of 256 crops. A later
run with cached neighborhood reads admitted and evaluated all 256.
Operators can use `capacity-skipped` in `/db diagnostics` to track this
limit.

## Lifecycle and build

The separate Paper lifecycle fixture exercised all nine crops, wheat at
raw light levels 8 and 9, a cocoa pod whose support disappeared before
application, and stem maturation without fruit placement. It also
verified zero growth from capped-out credit, zero random tick speed,
manual season changes, frozen ticks, an empty-server pause, repeated
loads, failed and successful reloads, and a full server restart.
A separate Paper run unloaded a chunk with 32 crops still waiting in
the queue. The second unload discarded all 32 entries, and the crop ages
matched the unload snapshot after returning with zero new credit.

`cd java && ./gradlew test build --no-daemon` passed 847 unit and
architecture tests and 44 packaged tests.
