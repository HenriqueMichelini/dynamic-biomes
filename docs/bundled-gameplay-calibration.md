# Bundled gameplay calibration

The DynamicBiomes defaults for Minecraft 1.21.4 use real-world analogues to rank environments and guide the direction of gameplay effects. The YAML values are tuning choices. The constraints are survival playability, the existing calculators, and Minecraft's distribution of eligible events and resources.

## Biome profiles

For land, convert annual mean temperature in °C to a temperature index with `clamp01(0.45 + 0.015 × °C)`. Use an annual precipitation proxy for wetness with `clamp01(0.26 + 0.46 × log10(annual mm / 183))`. The logarithm compresses high rainfall totals. Round the anchors to hundredths and place other biomes relative to them using elevation, exposure, drainage, vegetation, and surface water. Humidity here represents environmental wetness on the plugin scale. NOAA station normals give these anchors. [Phoenix Sky Harbor](https://www.weather.gov/psr/19912020Normals) · [Minneapolis–St. Paul](https://files.dnr.state.mn.us/natural_resources/climate/twin_cities/msp_normals_means_extremes_page3.pdf) · [Hilo](https://www.ncei.noaa.gov/access/services/data/v1?dataset=normals-monthly-1991-2020&format=pdf&stations=USW00021504) · [Fairbanks](https://www.ncei.noaa.gov/pub/access/cebrequests/2023lcdannual/01202313FAI.pdf#page=3)

| 1991–2020 station | Annual mean °C | Annual precipitation, mm | Temperature index | Wetness index |
| --- | ---: | ---: | ---: | ---: |
| Phoenix | 24.22 | 183 | 0.81 | 0.26 |
| Minneapolis–St. Paul | 8.28 | 803 | 0.57 | 0.56 |
| Hilo | 23.33 | 3,058 | 0.80 | 0.82 |
| Fairbanks | −2.06 | 296 | 0.42 | 0.36 |

Forest stays close to the continental anchor, and plains is slightly warmer and drier. Desert uses Phoenix wetness and adds 0.02 to its rounded temperature for the exposed hot-sand analogue. Jungle uses Hilo warmth and a wetness of 0.81. Snowy plains starts from the cold-grassland analogue for wetness with a 0.10 increase over Fairbanks. Its temperature index of 0.57 is a gameplay adjustment to meet the exposed winter breeding floor. For oceans, water temperature and coastal exposure guide the heat and wetness ordering. A deep ocean biome represents an offshore transition and retains some regional influence. The ice-covered surface can be colder than the underlying water. Caves use a buffered temperature near the 12.2 °C Mammoth Cave reference, with moisture and soil indices estimated from the in-game setting. [NOAA ocean temperature and depth](https://oceanexplorer.noaa.gov/ocean-fact/temp-vary/) · [NPS Mammoth Cave conditions](https://www.nps.gov/maca/faqs.htm) · [Mojang biome descriptions](https://help.minecraft.net/hc/en-us/articles/360046470431-Minecraft-Types-of-Biomes)

Rank soil by support for ordinary crops. Use 0.65–0.82 for deep grassland, productive loams, and well-drained alluvium, 0.39–0.64 for more constrained soils such as leached forest soils or imperfectly drained sites, and 0.08–0.32 for severe limits such as shallow rock, sands, saturation, and salinity. These bands use FAO's Chernozem, Cambisol, Fluvisol, Podzol, Ferralsol, Gleysol, Leptosol, Arenosol, and Solonchak descriptions. The crop calculator scores distance from a crop's preferred fertility. [FAO World Reference Base lecture notes](https://www.fao.org/4/y1899e/y1899e02.htm) · [NOAA mangrove soils and tides](https://oceanservice.noaa.gov/facts/mangroves.html)

The names below are Minecraft biome IDs with the `minecraft:` namespace omitted. Shared rows retain an alias where the available evidence supports the same climate and soil. Every alias still resolves to its own biome ID.

| Biome | Physical analogue and adjustment |
| --- | --- |
| forest | Continental mixed woodland with well-drained loam. |
| birch_forest, old_growth_birch_forest | Cool deciduous woodland on moderate loam. Tree age and height alone support the same site profile. |
| flower_forest | Temperate forest openings support a slightly warmer profile and richer soil than the birch sites. |
| dark_forest, pale_garden | Closed-canopy woodland with moist litter. Mojang describes Pale Garden as a dark forest variant, so it shares the analogue. [Mojang Java 1.21.4](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-4) |
| plains, sunflower_plains | Temperate grassland with deep prairie soil. Sunflowers fit the same baseline warmth, wetness, and soil. |
| meadow, cherry_grove | Cool montane openings with meadow-type loam. Cherry trees add a canopy within the same broad setting. |
| taiga | Cool boreal woodland with leached soil. |
| old_growth_pine_taiga | Pine woodland with a little more retained moisture and a patchy organic layer. |
| old_growth_spruce_taiga | Cooler and moister mature conifer woodland with more leached soil. |
| snowy_plains | Snow-covered open grassland with modest soil development. The breeding floor sets its gameplay temperature. |
| snowy_taiga | Snowy conifer forest with canopy and organic litter, on more leached soils than snowy plains. |
| grove | Colder sheltered mountain conifers with persistent snow and shallow leached soil. |
| snowy_slopes | Exposed subalpine snowfields with some shallow soil pockets. |
| jagged_peaks, frozen_peaks | High alpine rock and ice. The two peak forms support the same cold, exposed, thin-soil profile at this scale. |
| ice_spikes | Cold exposed ice and snow in a lowland setting, with more soil between formations than on alpine peaks. |
| windswept_hills | Cool exposed upland with patchy soils. |
| windswept_gravelly_hills | Coarse, freely draining gravel and a thinner rooting zone. |
| windswept_forest | Wooded hills with more shelter and a better-developed litter layer. |
| stony_shore | Maritime air and wave-exposed bedrock with sparse rooting pockets. |
| stony_peaks | Warmer highland rock, with shallow and relatively dry soils. |
| savanna | Seasonally dry warm grassland with moderate soil support. |
| savanna_plateau | Higher and cooler savanna with a small wetness increase. |
| windswept_savanna | More exposed discontinuous grass cover, lower wetness, and shallower soil. |
| desert | Hot arid sand with little organic matter. |
| badlands | Dry eroding red sediment and sparse soil. |
| wooded_badlands | Upland woodland on red sediments with more litter, moisture, and soil development. |
| eroded_badlands | Exposed spires with especially little developed soil. |
| jungle, bamboo_jungle | Humid tropical forest on leached soil. Bamboo indicates a vegetation variant at the same broad climate and soil resolution. |
| sparse_jungle | A seasonally drier forest margin with less intense leaching. |
| swamp | Temperate saturated wetland. Waterlogging limits ordinary crops even where organic matter accumulates. |
| mangrove_swamp | Warm tidal wetland with wet mud, salt, and frequent inundation. |
| river | Temperate freshwater corridor with moist, productive alluvial margins. |
| frozen_river | Colder and drier surface conditions with freshwater alluvium still present. |
| beach | Moderated coastal temperature, wet marine air, and sand. |
| snowy_beach | Colder shoreline with similarly limited sandy soil. |
| ocean, deep_ocean | Temperate shelf and colder offshore water, with lower rooting potential offshore. |
| cold_ocean, deep_cold_ocean | Cool shelf and cooler deep waters with submerged saline sediment. |
| frozen_ocean, deep_frozen_ocean | Ice-influenced waters with a colder surface and low rooting potential in both. |
| lukewarm_ocean, deep_lukewarm_ocean | Warm shelf and cooler offshore water, with low fertility and a further offshore reduction. |
| warm_ocean | Warm shallow tropical water with submerged saline rooting conditions. |
| mushroom_fields | Fictional cool-moist fungal ground. Organic matter gives moderate potential for ordinary crops. |
| lush_caves | Buffered, humid environment with visible vegetation and developed pockets of substrate. |
| dripstone_caves | Buffered carbonate cave with damp air and sparse mineral substrate. |
| deep_dark | Sheltered fictional deep cave, with low assumed support for crop roots. |

## Seasons and cadence

The Minneapolis–St. Paul 1991–2020 normal has an annual mean of 8.28 °C and annual precipitation of 31.62 inches. For each meteorological season, average its three published monthly mean temperatures and sum its monthly precipitation. Use `clamp(0.009 × (season °C − annual °C), −0.12, +0.12)` for temperature and `clamp(0.16 × (season inches / (31.62 / 4) − 1), −0.10, +0.10)` for humidity. Round the adjustments to hundredths. The caps limit the global effect because each biome starts at a different baseline. The plugin applies each value as a fraction of the biome index before local storm adjustments. This global cycle is a temperate Northern Hemisphere reference for gameplay. [Minnesota DNR monthly and annual normals](https://files.dnr.state.mn.us/natural_resources/climate/twin_cities/msp_normals_means_extremes_page3.pdf) · [NOAA monthly temperature normals](https://www.ncei.noaa.gov/access/services/data/v1?dataset=normals-monthly-1991-2020&endDate=9996-12-31&format=pdf&startDate=0001-01-01&stations=USW00014922)

| Season | Mean °C | Precipitation, in | Temperature adjustment | Humidity adjustment |
| --- | ---: | ---: | ---: | ---: |
| Spring (Mar–May) | 8.13 | 8.50 | 0.00 | +0.01 |
| Summer (Jun–Aug) | 22.19 | 12.98 | +0.12 | +0.10 |
| Autumn (Sep–Nov) | 9.59 | 7.21 | +0.01 | −0.01 |
| Winter (Dec–Feb) | −6.89 | 2.93 | −0.12 | −0.10 |

Keep advancement opt-in and retain the 168,000-tick initial delay and interval. A season lasts seven 24,000-tick game days, or 2 hours 20 minutes at 20 TPS. The full cycle takes 28 game days, or 9 hours 20 minutes at 20 TPS. Seven days give each season multiple play sessions on a consistently running server. Equal intervals give equal exposure to each seasonal policy. Active server ticks determine elapsed time, so pauses and slower tick rates extend the real-time duration. Changing the world clock alone leaves this schedule unchanged. [Minecraft Education day length](https://education.minecraft.net/lessonsupportfiles/8325548264145603-Coding%20with%20Minecraft_Unit%206_Functions.pdf#page=18)

## Crops and trees

Wheat is a cool-season annual with relative tolerance of warm periods compared to other small grains. Give wheat a smaller summer penalty than the root crops, with spring and autumn at full baseline growth. Carrots and beets tolerate light frost at maturity, so give both a slightly smaller winter growth penalty than potatoes and reward cool spring and autumn harvests. Give potatoes the greatest summer reduction and highest moisture and fertility preferences, reflecting cool soil for tuber growth and a need for consistent water supply. [UMN small-grain variety selection](https://extension.umn.edu/agriculture/crop-production/small-grains/principles-of-selecting-small-grain-varieties) · [UMN small-grain heat stress](https://blog-crop-news.extension.umn.edu/2021/06/heat-stress-on-small-grains.html) · [UMN carrot guidance](https://extension.umn.edu/garden-and-home/yard-and-garden/gardening-in-minnesota/growing-carrots-and-parsnips) · [Virginia Tech root crops](https://www.pubs.ext.vt.edu/426/426-422/426-422.html) · [UMN crop and field planning](https://extension.umn.edu/vegetable-growing-guides-farmers/crop-and-field-planning-tools-vegetable-growers) · [FAO EcoCrop potato data](https://ecocrop.apps.fao.org/ecocrop/srv/en/cropView?id=1971) · [FAO potato water management](https://www.fao.org/4/s2022e/s2022e07.htm)

Map cool growing conditions around 15–17 °C into the shared temperature index of 0.68–0.70, toward the lower end for wheat and beetroot. Potatoes' 0.70 represents about 17 °C, within FAO's 15–20 °C band. Rank moisture preferences between 0.59 and 0.63 and soil between 0.73 and 0.77 for cultivated loams. Keep wind preference at the engine's neutral 0.50. Use small positive solar offsets from the engine's fixed 0.50 and set preferred rain strength to 0.70, the midpoint of the clear input of 0.50 and strongest storm input of 0.90. This reduces the larger penalty that either weather endpoint would otherwise incur. Moisture and solar preferences are gameplay estimates informed by crop guidance and the available engine inputs.

The performance score averages six preference matches. Each match is `1 − |actual − preferred|`. For these defaults, the probability of an eligible single-stage growth event advancing is the seasonal growth factor multiplied by the score squared. Before fruit limits, expected harvest scales vanilla produce by the score once, the harvest season factor, and the midpoint of the configured multiplier range. Uniform variation and unbiased quantity rounding preserve that expectation. Use growth factors of 0.95–1.00 and harvest factors of 0.97–1.02 because climate already applies its own penalty. The non-neutral yield ranges have midpoints of about 1.07–1.08 to keep typical harvest close to vanilla. Tests cover all nine growth rules and nine harvest rules across all seasons in forest and plains, including clear conditions and both storm-intensity bounds.

- **Cocoa.** The temperature preference of `0.77` represents about 21 °C, the lower end of FAO's optimal band. The wetness index of `0.63` and moderate fertility preference favor warm, moist growing conditions. Seasonal growth factors stay at `0.99–1.00` because the performance calculation already applies the larger local climate effect. The mature-bean yield gives a small summer advantage. [FAO EcoCrop cacao data](https://ecocrop.apps.fao.org/ecocrop/srv/en/dataSheet?id=2074) · [Mojang cocoa pods](https://www.minecraft.net/en-us/article/taking-inventory--cocoa-beans)
- **Sweet berry bushes.** Lingonberry provides a boreal analogue for the taiga bush. Give it a cooler temperature preference of `0.55`, moderate wetness, and the lowest fertility preference among the crops with profiles. Summer shoot growth and dormancy guide the seasonal growth and yield factors. The same yield rule scales Paper's captured berry stack at either harvestable age, including right-click picking. [USDA Forest Service lingonberry review](https://research.fs.usda.gov/feis/species-reviews/vacvit) · [Mojang sweet berry bushes](https://www.minecraft.net/sv-se/article/taking-inventory--sweet-berries) · [Paper 1.21.4 player harvest API](https://jd.papermc.io/paper/1.21.4/org/bukkit/event/player/PlayerHarvestBlockEvent.html)
- **Melons and pumpkins.** Warm-season vine crops favor soil around 18 °C or warmer at planting. Use temperature preferences of `0.73` and `0.72`, moderate wetness, and a small positive sun preference. Both stems use a `1.00` summer growth factor and `0.98` in winter. Fruit harvest shares the stem preferences and peaks in the warmer seasons, with pumpkin also favored in autumn. Paper's separate fruit placement keeps vanilla behavior. The pumpkin multiplier tops out at `1.00` after adjustments, and a melon retains its captured count if scaling would exceed nine slices. These limits keep re-placing fruit from creating extra fruit. [UMN garden timing](https://extension.umn.edu/about/our-stories/news/yard-and-garden-news/a-minnesota-guide-to-garden-timing) · [UMN pumpkins and winter squash](https://extension.umn.edu/garden-and-home/yard-and-garden/gardening-in-minnesota/pumpkins-and-winter-squash) · [Mojang melon slices and crafting](https://www.minecraft.net/zh-hans/article/taking-inventory--melon-slice)
- **Nether wart.** The fictional soul-sand crop gets neutral growth and harvest in each season and uses the neutral performance fallback. A server can override these rules in biomes with a profile. Bundled profiles cover the Overworld, so native Nether biomes retain vanilla growth and harvest. [Mojang soul sand and nether wart](https://www.minecraft.net/pl-pl/article/block-week-soul-sand)

Forest tree growth uses 100% / 97% / 86% / 74% of eligible attempts in calendar order. Spring budburst gets full weight, the summer growing season stays close, and shortening daylight and dormancy lower autumn and winter. The 74% winter chance keeps planting practical through a seven-day season. These percentages gate in-game attempts and capture the direction of the observed phenology. [USDA Forest Service and Washington DNR dormancy trials](https://research.fs.usda.gov/download/treesearch/48756.pdf#page=1)

## Livestock

The base chance captures a small species-specific seasonal effect. Summer heat can reduce cattle pregnancy rates and swine reproduction, so give cows and pigs small summer reductions. Sheep receive the clearest seasonal preference in autumn, with a gentler advantage extending into winter. Give chickens a small advantage with the longest days and reduce their winter base using the day-length effect on laying as a proxy for reproduction. [UMN dairy heat stress](https://extension.umn.edu/agriculture/animals-and-livestock/dairy/heat-stress-in-dairy-cattle) · [UMN swine heat stress](https://extension.umn.edu/agriculture/animals-and-livestock/swine/heat-stress-in-swine-affects-production) · [Ontario sheep reproductive seasonality](https://www.ontario.ca/page/sheep-reproduction-basics-and-conception-rates) · [Penn State poultry lighting](https://extension.psu.edu/artificial-lighting-for-winter-egg-production)

The engine multiplies each base by local suitability and caps the result at 100%. Keep cattle and swine bases near one because that suitability already sharply penalizes hot conditions. For example, clear summer desert reaches the existing 0.15 suitability floor, while clear summer plains has a factor of 1.196 and caps all four species at 100%. The chances in this table are percentages, listed in spring, summer, autumn, winter order.

| Species | Seasonal base | Effective in clear or covered snowy plains | Winter at maximum storm intensity |
| --- | --- | --- | ---: |
| Cow | 100 / 97 / 99 / 99 | 100 / 100 / 100 / 99.8 | 48.95% |
| Sheep | 90 / 87 / 100 / 97 | 100 / 100 / 100 / 97.8 | 47.97% |
| Pig | 99 / 95 / 100 / 99 | 100 / 100 / 100 / 99.8 | 48.95% |
| Chicken | 98 / 100 / 95 / 92 | 100 / 100 / 100 / 92.7 | 45.49% |

Snowy plains starts at 0.57, slightly cooler than forest at 0.58. Winter scales it to 0.5016, and maximum storm exposure lowers it by 0.15 to 0.3516. Humidity stays in the neutral band throughout the winter storm range. Suitability at maximum intensity is about 0.49449, so the chicken winter base of 0.92 gives the lowest effective chance at 45.49%. The higher temperature also raises breeding chances in clear weather.

Forest and plains remain within the animal temperature safety range across all seasons, including maximum storm exposure. In clear weather or under cover, snowy slopes in winter reach 0.264, below the 0.30 cold threshold, while desert in summer reaches 0.9296, above the 0.90 heat threshold. An exposed storm can cool the desert below the heat threshold.

## Ore yields

The ore bundle starts from the old neutral range, `1.00–1.00`. For an existing eligible ore block, apply a small adjustment only where a biome suggests a useful host or deposition analogue. Common geology, weak evidence, and ore scarcity already represented by generation retain the neutral range. Surface descriptions provide the basis for in-game analogues. Applying a real survey grade would require rock and assay data for each block. Equal multipliers apply to regular and deepslate variants because the ore product is the same and Minecraft's depth distribution already distinguishes availability. The bundled seasonal multiplier is 1.00 everywhere. [USGS mineral deposit models](https://pubs.usgs.gov/publication/ds64) · [Mojang Java 1.18 ore distribution](https://feedback.minecraft.net/hc/en-us/articles/4415128577293-Minecraft-Java-Edition-1-18)

| Biomes | Ore pairs | Range | Expected change per eligible block | Basis |
| --- | --- | --- | ---: | --- |
| jagged_peaks, frozen_peaks, stony_peaks | Iron | 1.02–1.06 | +4% | Exposed peaks proxy an uplifted belt with local magnetite enrichment at intrusive contacts. The modest adjustment accounts for Minecraft's existing high-altitude iron. [USGS iron skarn model](https://pubs.usgs.gov/bul/b1693/html/bull86em.htm) |
| jagged_peaks, frozen_peaks, stony_peaks | Emerald | 1.01–1.05 | +3% | Exposed orogenic bedrock evokes emerald-bearing mountain belts such as Panjsher. Minecraft already gives mountains more emerald, making this the smallest peak bonus. [USGS Afghanistan gemstone survey](https://pubs.usgs.gov/of/2007/1214/PDF/12.0-gems-FINAL.pdf#page=1) |
| badlands, wooded_badlands, eroded_badlands | Coal | 0.94–1.00 | −3% | Treat these red sediment exposures as oxidized settings with less organic preservation than the wetland analogue. The small penalty allows for real coal deposits in arid regions. [USGS coal formation and quality](https://pubs.usgs.gov/circ/c1143/html/text.html) |
| badlands, wooded_badlands, eroded_badlands | Copper | 1.03–1.09 | +6% | Red beds are a sediment-hosted copper analogue where fluids encounter reduced layers. A shared rule reflects the common red sediment host across all three variants. [USGS sediment-hosted copper model](https://pubs.usgs.gov/bul/b1693/html/bull27xx.htm) |
| swamp | Coal | 1.04–1.10 | +7% | Freshwater peat swamps are analogues for buried organic matter that eventually forms coal. [USGS coal formation](https://www.usgs.gov/faqs/what-coal) |
| mangrove_swamp | Coal | 1.01–1.05 | +3% | Tidal organic burial provides a weaker analogue because mineral sediment can dilute peat. [USGS coal quality](https://pubs.usgs.gov/circ/c1143/html/text.html) · [NOAA mangrove sedimentation](https://oceanservice.noaa.gov/facts/mangroves.html) |
| river, frozen_river | Gold | 1.02–1.06 | +4% | Channel gravels and bedrock traps concentrate placer gold. Use a small bonus on existing ore as the gameplay representation, with the same range for both river types. [USGS placer gold model](https://pubs.usgs.gov/bul/b1693/html/bull6945.htm) |
| dripstone_caves | Lapis lazuli | 1.04–1.10 | +7% | Carbonate rock is a cue for a hypothetical mineralized contact. At Sary-Sang, lapis lenses occur where intrusions produced skarn in marble and adjoining rocks. [USGS Sary-Sang survey](https://pubs.usgs.gov/of/2007/1214/PDF/12.0-gems-FINAL.pdf#page=15) |
| dripstone_caves | Redstone | 1.02–1.06 | +4% | Fictional redstone borrows cinnabar's red color and association with mineralizing fluids. Dripstone suggests fluid pathways and carbonate host rock. The analogy concerns color and deposition, while redstone retains its fictional function. [USGS cinnabar deposits](https://pubs.usgs.gov/of/2002/of02-195/OF-02-195-508-V5.pdf#page=168) |

Every other ore pair in those 11 biomes uses 1.00–1.00. In particular, badlands gold and dripstone copper already have abundance advantages. The three peak overrides leave the other minerals at baseline. All 54 biomes keep diamond at 1.00 because diamond pipes require particular geology and Mojang already increased deep diamond abundance. [Mojang Java 1.18 distribution](https://feedback.minecraft.net/hc/en-us/articles/4415128577293-Minecraft-Java-Edition-1-18) · [Mojang Java 1.20.2 diamond change](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-20-2) · [USGS diamond pipe model](https://pubs.usgs.gov/bul/b1693/html/bull9fhv.htm)

The following 43 biomes use the neutral range for all eight ore pairs. They account for 688 combinations, with another 140 neutral combinations among the 11 override biomes. Together with the 36 overrides, the policy covers all 864 combinations.

| Neutral group | Biomes | Reason |
| --- | --- | --- |
| Inland vegetation and climate | forest, birch_forest, old_growth_birch_forest, flower_forest, dark_forest, pale_garden, plains, sunflower_plains, taiga, old_growth_pine_taiga, old_growth_spruce_taiga, snowy_plains, snowy_taiga, savanna, savanna_plateau, windswept_savanna, desert, jungle, sparse_jungle, bamboo_jungle, mushroom_fields | Vegetation and surface climate alone provide weak evidence about ore-bearing bedrock. Sand and soils leave subsurface yield at the vanilla baseline. |
| Uplands and ice | meadow, cherry_grove, grove, snowy_slopes, ice_spikes, windswept_hills, windswept_gravelly_hills, windswept_forest | General relief, snow, and gravel are weak signals for an ore-specific grade change. Minecraft retains its own mountain abundance. |
| Coasts and oceans | stony_shore, beach, snowy_beach, ocean, deep_ocean, cold_ocean, deep_cold_ocean, frozen_ocean, deep_frozen_ocean, lukewarm_ocean, deep_lukewarm_ocean, warm_ocean | Water temperature and shoreline type provide weak evidence for placer sources or mineralized basement. |
| Other cave settings | lush_caves, deep_dark | Vegetation and depth leave host-rock identity uncertain, so existing depth-based abundance supplies the differentiation. |

The midpoint of each range sets its expected multiplier. The ore quantity calculator stochastically rounds after scaling the captured, Fortune-adjusted result. A one-item vanilla coal drop in swamp averages 1.07 items, a badlands coal drop averages 0.97, and a badlands gold drop stays at 1.00. Ore generation, Silk Touch, player-placed blocks, and eligibility rules follow the existing mechanics.
