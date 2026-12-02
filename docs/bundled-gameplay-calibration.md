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

The defaults give all 54 Java 1.21.4 Overworld biomes a mining specialty. Across 864 biome–block combinations, 176 get bonuses, 104 get penalties, and 584 inherit 1.00×. Stone and deepslate versions share the same range, and all seasonal factors are 1.00. Iron and copper are at least neutral everywhere. Every biome leaves at least one of coal, copper, and iron at 1.00×, and plains gives early miners more coal and iron.

Poor matches average 0.50–0.75×. Jungle and swamp diamonds and lush cave redstone take the steepest cuts to make deep oceans, mushroom fields, and the deep dark worth seeking out. Coal stays at 0.55× or higher even in lean fuel biomes.

The multipliers below are per-block averages. Ores omitted from a row average 1.00×. Biome names use Minecraft IDs without the `minecraft:` namespace. The biome at the ore block sets the policy, so a cave biome can have different yields from the landscape overhead. The geological examples inspire the hosts and deposits. Assigning them to Minecraft biomes and choosing their yields are gameplay decisions. Redstone mechanics and the links between minerals and fictional flora are invented.

| Biomes | Expected multipliers | Inspiration and in-world explanation |
| --- | --- | --- |
| forest, birch_forest, old_growth_birch_forest | Iron 1.30, coal 1.15, gold 0.75 | Ordinary woodland sits over iron-rich beds and scattered seams of buried plant material. Gold is a lean byproduct. [USGS coal formation](https://www.usgs.gov/faqs/what-coal) |
| flower_forest | Lapis 1.35, redstone 0.70 | In-world pigment seams echo the flowers overhead. The rock carries more blue mineral and little redstone. |
| dark_forest, pale_garden | Redstone 1.40, gold 0.65 | Dense roots wick fictional redstone into cracks. The same broken bedrock has little gold. |
| plains, sunflower_plains | Coal 1.30, iron 1.15 | Wide sedimentary basins suggest buried coal seams, with an iron bump for an accessible starter mine. [USGS coal deposition](https://pubs.usgs.gov/circ/c1143/html/text.html) |
| meadow, cherry_grove | Emerald 1.30, iron 1.15, gold 0.75 | Mineralized mountain foothills suit vanilla emerald generation. Gold is a weak companion ore. [USGS Panjsher emeralds](https://pubs.usgs.gov/of/2007/1214/PDF/12.0-gems-FINAL.pdf#page=1) |
| taiga, old_growth_pine_taiga, old_growth_spruce_taiga | Iron 1.45, coal 1.15, redstone 0.70 | Iron-bearing shield rock is the northern prospect. Scattered coal seams supply fuel and fictional redstone seams are thin. [USGS Lake Superior shield geology](https://pubs.usgs.gov/of/1974/0158/report.pdf#page=71) |
| snowy_plains, ice_spikes | Lapis 1.40, coal 0.75 | Blue veins under the ice are a visual connection. Lean coal makes fuel a weaker haul here. |
| snowy_taiga, grove | Coal 1.35, iron 1.15, gold 0.65 | Buried organic sediments beneath snowbound conifers supply coal country, with iron as a secondary yield. Present-day snow is a visual cue for the family. [USGS coal formation](https://www.usgs.gov/faqs/what-coal) |
| snowy_slopes, jagged_peaks, frozen_peaks | Iron 1.30, emerald 1.25, gold 0.60 | Uplifted intrusive contacts suggest iron. Vanilla already concentrates iron near high elevations and gives these mountains emerald ore, so emerald gets a smaller uplift. [USGS iron skarn model](https://pubs.usgs.gov/bul/b1693/html/bull86em.htm) · [Mojang ore distribution](https://feedback.minecraft.net/hc/en-us/articles/4415128577293-Minecraft-Java-Edition-1-18) |
| windswept_hills, windswept_gravelly_hills, windswept_forest | Emerald 1.40, copper 1.20, redstone 0.65 | Eroded slopes expose fictional gem-bearing seams and copper-stained rock. This is the strongest per-block emerald reward in vanilla emerald country. |
| stony_shore | Iron 1.60, lapis 0.65 | Wave-sorted magnetite inspires iron-rich shore rock. The imagined seams carry little blue pigment. [USGS shoreline placers](https://pubs.usgs.gov/publication/ofr20131280P) |
| stony_peaks | Iron 1.35, emerald 1.25, gold 0.65 | Bare rock evokes iron-bearing intrusive contacts. The modest emerald bonus accounts for vanilla mountain generation. [USGS iron skarn model](https://pubs.usgs.gov/bul/b1693/html/bull86em.htm) |
| savanna, savanna_plateau, windswept_savanna | Iron 1.35, coal 0.70 | Weathered iron-rich ground suggests an iron prospect. Lean coal distinguishes it from northern iron country. |
| desert | Lapis 1.50, gold 1.18, coal 0.60 | Exposed dry mountains such as those around Sar-e-Sang inspire the blue seams. Oxidized sediments give this version of the desert lean coal. [USGS Sar-e-Sang lapis survey](https://pubs.usgs.gov/of/2007/1214/PDF/12.0-gems-FINAL.pdf#page=15) |
| badlands, wooded_badlands, eroded_badlands | Gold 1.35, copper 1.12, coal 0.55 | Vanilla extra gold makes these mesas the high-volume gold trip. Red beds inspire secondary copper, while oxidized sediments suggest thinner preserved organic seams. [USGS sediment-hosted copper](https://pubs.usgs.gov/publication/ofr2003107) · [Java 1.21.4 badlands generation](https://github.com/misode/mcmeta/blob/1.21.4-data/data/minecraft/worldgen/biome/badlands.json) |
| jungle, sparse_jungle, bamboo_jungle | Copper 1.45, diamond 0.50 | Green copper weathering colours suit the tropical canopy. The local in-world bedrock is copper country with leaner gem deposits. |
| swamp | Coal 1.55, iron 1.20, diamond 0.50 | Peat burial inspires strong coal yields, with bog iron as a secondary reward and lean diamond to give deep gem hunters a reason to leave. [USGS coal formation](https://www.usgs.gov/faqs/what-coal) · [USGS bog iron study](https://pubs.usgs.gov/of/2003/of03-346/) |
| mangrove_swamp | Coal 1.35, copper 1.25, redstone 0.65 | Tidal sediments can dilute peat. Copper-green roots and weak redstone are fictional cues for a different wetland haul. [USGS coal quality](https://pubs.usgs.gov/circ/c1143/html/text.html) · [NOAA mangroves](https://oceanservice.noaa.gov/facts/mangroves.html) |
| river, frozen_river | Gold 1.50, redstone 0.70 | Real placer gold settles in gravel and bedrock traps. Rich existing gold blocks represent that concentration in play. Frozen channels share the underlying deposits. [USGS placer gold model](https://pubs.usgs.gov/bul/b1693/html/bull6945.htm) |
| beach, snowy_beach | Gold 1.30, iron 1.25, lapis 0.75 | Beach waves sort heavy minerals such as gold and magnetite. Mining nearby ore stands in for working the placer. [USGS placer gold model](https://pubs.usgs.gov/bul/b1693/html/bull6945.htm) |
| ocean, cold_ocean, lukewarm_ocean | Iron 1.30, copper 1.20, gold 0.70 | An imagined metal-bearing shelf basement provides workhorse metals, with leaner gold than the shoreline placers. |
| deep_ocean, deep_cold_ocean, deep_lukewarm_ocean, deep_frozen_ocean | Diamond 1.60, coal 0.65 | Fictional diamond-bearing basement rewards a trip beneath offshore waters. Marine depth supplies the expedition theme, and block depth controls vanilla diamond abundance. |
| frozen_ocean | Lapis 1.48, iron 1.20, gold 0.60 | Blue mineral under sea ice echoes ice-spike country. Imagined shelf rock provides secondary iron. |
| warm_ocean | Copper 1.55, lapis 1.25, coal 0.75 | The turquoise palette suggests copper-stained rock and blue seams beneath reefs. The richer individual copper blocks reward the longer trip. |
| mushroom_fields | Diamond 1.75, gold 0.55 | Real diamond-bearing pipes inspire a fictional offshore pipe beneath this rare island. Its clean diamonds are the travel payoff. [USGS mineral deposit models](https://pubs.usgs.gov/bul/b1693/html/bull1nzi.htm) |
| lush_caves | Lapis 1.75, copper 1.20, redstone 0.50 | Fictional mineral-fed roots leave rich blue seams, some copper, and little redstone. Lapis is the cave's dedicated payoff. |
| dripstone_caves | Copper 1.40, lapis 1.20, redstone 0.60 | Larger vanilla copper clusters already reward this visit. Water pathways hint at mineralization, and lapis-bearing marble contacts inspire secondary lapis. [Java 1.21.4 dripstone generation](https://github.com/misode/mcmeta/blob/1.21.4-data/data/minecraft/worldgen/biome/dripstone_caves.json) · [USGS Sar-e-Sang lapis survey](https://pubs.usgs.gov/of/2007/1214/PDF/12.0-gems-FINAL.pdf#page=15) |
| deep_dark | Redstone 1.75, gold 0.55 | Fictional sculk resonance enriches redstone. The Warden risk earns the largest redstone payout, while diamond already benefits from the cave's depth. [Mojang 1.20.2 diamond generation](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-20-2) |

Badlands gold and dripstone copper get 1.35× and 1.40× per block on top of their generation advantage. River gold and warm-ocean copper pay more per block while using ordinary ore generation. High peaks keep iron and emerald bonuses at 1.25–1.35×, with the strongest iron yield on stony shores. These choices account for what players can find as well as what an individual block drops. [Mojang ore distribution](https://feedback.minecraft.net/hc/en-us/articles/4415128577293-Minecraft-Java-Edition-1-18) · [Java 1.21.4 biome generation data](https://github.com/misode/mcmeta/tree/1.21.4-data/data/minecraft/worldgen/biome)

### Expected hauls

For each eligible block, the multiplier calculator samples uniformly from the configured range. The quantity calculator scales the captured vanilla quantity and rounds up with probability equal to the fractional remainder. If an unenchanted badlands gold block samples 1.35×, it drops two raw gold 35% of the time and one otherwise. Badlands coal averages 0.55 per unenchanted block, so about 45% of those blocks drop zero coal. Jungle and swamp diamond ore each average 0.50 without Fortune, so about half of those blocks yield a diamond. Rounded outcomes average to the vanilla mean times the range midpoint. A 20-block haul adds 20 such expectations.

Without Fortune, copper rolls 2–5, lapis 4–9, redstone 4–5, and the other five products roll one item. Fortune III multiplies the non-redstone roll by 1, 1, 2, 3, or 4 with equal weight. It adds a separate uniform 0–3 to redstone instead. The corresponding vanilla means per block are 3.50 → 7.70 for copper, 6.50 → 14.30 for lapis, 4.50 → 6.00 for redstone, and 1.00 → 2.20 for the other products. [Java 1.21.4 loot tables](https://github.com/misode/mcmeta/tree/1.21.4-data/data/minecraft/loot_table/blocks) · [Fortune mechanics](https://minecraft.wiki/w/Fortune)

The balance check evaluated the old and new YAML with both ore calculators for all 864 pairs at Fortune levels 0–III, weighting each vanilla item count and both stochastic rounding outcomes. The highest supported roll is 36 vanilla lapis with Fortune III in lush caves. At the top of the range it scales to 68.4 and can round to 69, which fits in the captured stack and one additional stack. Generation, Silk Touch, and player-placed ore follow their existing mechanics. Servers with existing YAML keep their saved rules until an administrator adopts the new defaults.

The table compares the original defaults before the arcade rebalance with the current bundle.

| Biome and drop | 1 block, no Fortune | 20 blocks, no Fortune | 1 block, Fortune III | 20 blocks, Fortune III |
| --- | ---: | ---: | ---: | ---: |
| Deep dark redstone | 4.50 → 7.875 | 90 → 157.5 | 6.00 → 10.50 | 120 → 210 |
| Lush caves lapis | 6.50 → 11.375 | 130 → 227.5 | 14.30 → 25.025 | 286 → 500.5 |
| Mushroom fields diamond | 1.00 → 1.75 | 20 → 35 | 2.20 → 3.85 | 44 → 77 |
| Deep ocean diamond | 1.00 → 1.60 | 20 → 32 | 2.20 → 3.52 | 44 → 70.4 |
| Dripstone caves raw copper | 3.50 → 4.90 | 70 → 98 | 7.70 → 10.78 | 154 → 215.6 |
| Warm ocean raw copper | 3.50 → 5.425 | 70 → 108.5 | 7.70 → 11.935 | 154 → 238.7 |
| Badlands raw gold | 1.00 → 1.35 | 20 → 27 | 2.20 → 2.97 | 44 → 59.4 |
| River raw gold | 1.04 → 1.50 | 20.8 → 30 | 2.288 → 3.30 | 45.76 → 66 |
| Swamp coal | 1.07 → 1.55 | 21.4 → 31 | 2.354 → 3.41 | 47.08 → 68.2 |
| Badlands coal | 0.97 → 0.55 | 19.4 → 11 | 2.134 → 1.21 | 42.68 → 24.2 |
| Jungle and swamp diamonds | 1.00 → 0.50 | 20 → 10 | 2.20 → 1.10 | 44 → 22 |
| Lush caves redstone | 4.50 → 2.25 | 90 → 45 | 6.00 → 3.00 | 120 → 60 |
| Dripstone caves redstone | 4.68 → 2.70 | 93.6 → 54 | 6.24 → 3.60 | 124.8 → 72 |
| Frozen peaks emerald | 1.03 → 1.25 | 20.6 → 25 | 2.266 → 2.75 | 45.32 → 55 |
| Plains raw copper | 3.50 → 3.50 | 70 → 70 | 7.70 → 7.70 | 154 → 154 |
