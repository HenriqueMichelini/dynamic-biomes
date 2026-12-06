# Approved Paper release benchmark reference

On 6 December 2026 the release owner adopted the separate-core PC protocol
for the recovered 208-player workload. The tested candidate **passed** that
comparison and the cave release gate. The historical reproduction and the
shared-core comparison remain **FAIL** in their respective records.

## Frozen setup

Use an AMD Ryzen 5 3600 with Fedora Linux `7.3.6-200.fc44.x86_64`. Pin Paper
to logical CPUs `0–3`, and pin Node to `4,5,10,11`, the two hardware threads
on each of the other two physical cores. The passive observer uses `4–5`.
Verify the server and load generator have disjoint physical cores and check
the client's inherited affinity.

Use Paper 1.21.4 build 232 at `12d8fe0`, Oracle Java 21.0.11, Node 24.15.0,
and the recovered client driver and lockfile. The JVM uses four active
processors and a fixed 5 GiB heap. Restore a disposable fixture before every
fresh loopback server launch. Keep **208 active clients and HUD sessions**,
`randomTickSpeed=3`, 25 seconds of requested warm-up, and 40 seconds of
requested capture, and view and simulation distance of four. Disable Spark,
the Netty probe and JFR in gate trials.

| Input | SHA-256 |
| --- | --- |
| Pre-feature `362e7ed370bdca421ba529d9b8008399f8791696` JAR | `4e8757c00c40101fea8361a179d0a6c9d840f51bcde295963a88ca2875195904` |
| Tested cave, HUD and storm diff against `8dfc657ff49fa4a5c4526e0afd7fb8a19ee4e6e0` | `8e2ed4f4441a4282dfb012b9af2fb9dda69b78b130ef19ea8e588785629a55b1` |
| Tested candidate JAR | `529c238d6d31db74b6f1472bd3193aa3aa4659cd75e9e61053320de4141b7a4b` |
| Archived fixture fingerprint | `c14eeb73974decfd95a5396e901bf1e262a4a7c726a181e7083d5977b40ae0e2` |
| Effective Spark-off fixture fingerprint | `85325a8541598be01fb2e151333beee6d0efc3acfa58152fc1bab0c29455721a` |
| Paper launcher JAR | `5ee4f542f628a14c644410b08c94ea42e772ef4d29fe92973636b6813d4eaffc` |

The sequence was frozen at 18:31:11 UTC−03 on 6 December 2026. The first
capture launched at 18:32:53 UTC−03.

Run eight captures in order. Start with a baseline-only pair, run baseline
then candidate, run candidate then baseline, and finish with another
baseline-only pair. Use nearest-rank full Paper tick durations, including
tick-end listeners. Each mixed pair independently allows a p95 increase of at
most max(2 ms, 10%), a p99 increase of at most max(4 ms, 20%), and an increase
of at most 0.50 percentage points in ticks strictly over 50 ms. Require at
least 19 sustained TPS over rolling intervals of at least ten seconds, zero
rejected ore placements, and zero failed ore-origin writes. The same-build
controls measure variation. Keep valid misses in the record and include all
measured ticks when scoring the gates.

## Separate-core qualification

All eight captures held 208 active clients and recorded zero rejected ore
placements and zero failed ore-origin writes.

| Order | Build and role | p95 (ms) | p99 (ms) | Ticks over 50 ms | Min. 10 s TPS |
| ---: | --- | ---: | ---: | ---: | ---: |
| 1 | Baseline, opening control | 29.724 | 45.115 | 0.623% | 19.960 |
| 2 | Baseline, opening control | 22.443 | 28.480 | 0.000% | 19.967 |
| 3 | Baseline, first mixed pair | 24.695 | 36.276 | 0.125% | 19.962 |
| 4 | Candidate, first mixed pair | 23.372 | 26.588 | 0.125% | 19.973 |
| 5 | Candidate, reverse mixed pair | 22.046 | 23.909 | 0.125% | 19.979 |
| 6 | Baseline, reverse mixed pair | 27.130 | 33.057 | 0.000% | 19.949 |
| 7 | Baseline, closing control | 22.179 | 28.930 | 0.125% | 19.972 |
| 8 | Baseline, closing control | 26.711 | 36.894 | 0.374% | 19.936 |

| Pair | p95 change / limit (ms) | p99 change / limit (ms) | Over-50 change / limit (pp) | Verdict |
| --- | ---: | ---: | ---: | --- |
| Baseline → candidate | −1.323 / +2.470 | −9.688 / +7.255 | +0.000 / +0.500 | **PASS** |
| Candidate → baseline | −5.083 / +2.713 | −9.148 / +6.611 | +0.125 / +0.500 | **PASS** |

The identical-build controls differed by **16.635 ms** and **7.963 ms** p99.
The candidate JAR passed 831 unit and architecture tests and 43 packaged
tests. In the cave retest, all 992 saturated ordinary requests resolved, the
last 11.599 seconds after arrivals stopped. All 36 ordinary-load cold and
roof/shaft edit requests resolved within 198.25 ms. The sampler peaked at
128 block reads per tick and triggered zero chunk loads.

## Retained failures

The final candidate's shared-core pair in baseline-first order increased
p99 by **5.267 ms** against **4.862 ms** allowed. The reverse pair passed.
The earlier cave-only shared-core candidate failed p99 at **+6.225 ms**
against **+5.487 ms** allowed. The intermediate candidate with HUD staggering
failed a p95 comparison at **+3.070 ms** against **+2.265 ms** allowed.

The matched EPYC Cloud replay used the historical Paper tick-end event
metric and archived Spark background mode. The historical band was
33.2–34.8 ms p95, with at most 0.50% of ticks above 50 ms. All four trials
met 19 rolling TPS over ten seconds and recorded zero ore errors.

| Trial, in run order | Event p95 (ms) | Event p99 (ms) | Ticks over 50 ms | Min. 10 s TPS | Verdict |
| --- | ---: | ---: | ---: | ---: | --- |
| Archived stock 1 | 33.7 | 43.163 | 0.499% | 19.931 | **PASS** |
| Pre-feature 1 | 33.8 | 39.815 | 0.249% | 19.948 | **PASS** |
| Pre-feature 2 | 38.8 | 52.476 | 1.372% | 19.893 | **FAIL** |
| Archived stock 2 | 45.9 | 85.074 | 4.738% | 19.751 | **FAIL** |

## Evidence and replay

The retained evidence bundle `dynamic-biomes-release-path.tar.gz` has SHA-256
`e91c43ab73d138ede1b23cf4d3f15b38c26353aa716a95bcfbfdafe04f140684`.
From an extracted disposable copy, follow `evidence/REPLAY-FINAL.md` to run
`evidence/run-split-gates.sh` and score the raw captures with
`evidence/analyze-split.py`. The bundle includes the frozen sequence in
`evidence/split-plan.tsv`, client counts, exact commands and settings, raw
tick and cave data, build logs, and both the split and shared-core trial
tables.

The matched Cloud capture is retained as `historical-replay-evidence.zip`
with SHA-256 `4b2145e13902b98ba7b8f234036c58fd55b521e9415991cbd742864cbb38c216`.
Its ten-second TPS analysis is retained as
`historical-replay-ten-second-addendum.zip` with SHA-256
`117b84cf231d11007880a4409038e7d3d14d46b57eb283b2b83595dff102a6d1`.
