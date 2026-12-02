package io.github.henriquemichelini.dynamicbiomes.crops.growth.presentation;

import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import io.github.henriquemichelini.dynamicbiomes.biome.profile.domain.BiomeProfile;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService.Conditions;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService.Growth;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService.Harvest;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.application.CropInspectionService.Report;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthChance;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthPolicy;
import io.github.henriquemichelini.dynamicbiomes.crops.growth.domain.CropGrowthSeasonalFactor;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.domain.CropKind;
import io.github.henriquemichelini.dynamicbiomes.crops.identity.infrastructure.PaperCropMaterialMapper;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.application.CropPerformanceService.Assessment;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropEnvironmentalState;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceProfile;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.CropPerformanceResult;
import io.github.henriquemichelini.dynamicbiomes.crops.performance.domain.NormalizedEnvironmentalValue;
import io.github.henriquemichelini.dynamicbiomes.crops.yield.domain.CropYieldMultiplierRange;
import io.github.henriquemichelini.dynamicbiomes.seasons.identity.domain.SeasonId;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonClimateAdjustment;
import io.github.henriquemichelini.dynamicbiomes.seasons.profile.domain.SeasonalAdjustment;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.util.Locale;
import java.util.Optional;
import lombok.NonNull;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;

public final class CropGrowthInspectDiagnostic {

    private final CropInspectionService inspection;

    public CropGrowthInspectDiagnostic(@NonNull CropInspectionService inspection) {
        this.inspection = inspection;
    }

    public boolean inspect(CommandSender sender, Block targetBlock) {
        Optional<Report> report = reportFor(targetBlock);
        report.ifPresent(result -> reportTo(sender, result));
        return report.isPresent();
    }

    public Optional<Component> hudSummary(Block targetBlock) {
        Material material = targetBlock.getType();
        return PaperCropMaterialMapper.classify(material, targetBlock::getBlockData).map(crop -> {
            Report report = inspection.inspect(positionOf(targetBlock), crop.kind());
            String status = switch (crop.stage()) {
                case HARVESTABLE -> "Ready · " + report.conditions().flatMap(Conditions::harvest)
                    .map(CropGrowthInspectDiagnostic::yieldSummary).orElse("Vanilla yield");
                case GROWING -> "Growing · " + report.conditions().flatMap(Conditions::growth)
                    .map(growth -> String.format(Locale.ROOT, "%.2f%% chance to advance",
                        growth.advanceChance().value() * 100.0)).orElse("Vanilla growth");
                case MATURE_GROWTH_ONLY -> "Mature · Growth only";
            };
            return Component.translatable(material.translationKey()).append(Component.text(" · " + status));
        });
    }

    private Optional<Report> reportFor(Block block) {
        return PaperCropMaterialMapper.cropKindFor(block.getType())
            .map(crop -> inspection.inspect(positionOf(block), crop));
    }

    private static String yieldSummary(Harvest harvest) {
        String minimum = String.format(Locale.ROOT, "%.2f", harvest.effectiveMinimum());
        String maximum = String.format(Locale.ROOT, "%.2f", harvest.effectiveMaximum());
        return "Yield ×" + (minimum.equals(maximum) ? minimum : minimum + "–" + maximum);
    }

    private void reportTo(CommandSender sender, Report report) {
        CropKind crop = report.crop();
        sender.sendMessage("Current biome: " + report.biomeId().map(BiomeId::value).orElse("unknown"));
        sender.sendMessage("DynamicBiomes profile: " + (report.biomeProfile().isPresent() ? "supported" : "unsupported"));

        Optional<Growth> growth = report.conditions().flatMap(Conditions::growth);
        if (growth.isPresent()) {
            reportGrowth(sender, crop, report.biomeProfile().orElseThrow(),
                report.conditions().orElseThrow(), growth.get());
        } else {
            sender.sendMessage(displayName(crop) + " growth policy: unsupported");
            sender.sendMessage("May cancel natural growth: no (vanilla fallback)");
        }

        Optional<Harvest> harvest = report.conditions().flatMap(Conditions::harvest);
        if (harvest.isEmpty()) {
            sender.sendMessage(displayName(crop) + " yield policy: unsupported");
            sender.sendMessage("Yield adjustment: no (vanilla fallback)");
            return;
        }

        if (growth.isEmpty()) {
            Conditions conditions = report.conditions().orElseThrow();
            sender.sendMessage("Current season: " + conditions.season().value());
            reportPerformanceVariables(sender, report.biomeProfile().orElseThrow(), conditions.assessment(), false);
        }
        reportYieldVariables(sender, crop, harvest.get());
    }

    private void reportGrowth(CommandSender sender, CropKind crop, BiomeProfile biome, Conditions conditions, Growth growth) {
        CropGrowthPolicy policy = growth.policy();
        CropGrowthChance configuredChance = policy.configuredChance();
        SeasonId season = conditions.season();
        Optional<CropGrowthSeasonalFactor> seasonalFactor = policy.seasonalFactorFor(season);
        String cropName = lowerDisplayName(crop);
        sender.sendMessage(displayName(crop) + " growth policy: supported");
        sender.sendMessage("Configured " + cropName + " growth chance: " + configuredChance.value());
        sender.sendMessage("Current season: " + season.value());
        sender.sendMessage(
            "Seasonal " + cropName + " growth factor: "
                + seasonalFactor.map(CropGrowthSeasonalFactor::factor).orElse(1.0)
                + (seasonalFactor.isPresent() ? "" : " (default)")
        );
        reportPerformanceVariables(sender, biome, conditions.assessment(), true);
        sender.sendMessage(
            "Effective " + cropName + " growth chance before performance: " + growth.seasonAdjustedChance().value()
        );
        sender.sendMessage(
            "Performance-adjusted " + cropName + " growth chance: " + growth.performanceAdjustedChance().value()
        );
        sender.sendMessage(
            "Effective " + cropName + " chance to advance at least one stage: " + growth.advanceChance().value()
        );
        sender.sendMessage("May cancel natural growth: " + (growth.advanceChance().value() < 1.0 ? "yes" : "no"));
    }

    private void reportBiomeVariables(
        CommandSender sender,
        BiomeProfile profile
    ) {
        sender.sendMessage(
            "Biome humidity: " + profile.climate().humidity().normalized()
        );
        sender.sendMessage(
            "Biome temperature: " + profile.climate().temperature().normalized()
        );
        sender.sendMessage(
            "Biome soil fertility: " + profile.fertility().normalized()
        );
    }

    private void reportSeasonVariables(
        CommandSender sender,
        SeasonClimateAdjustment seasonClimate
    ) {
        sender.sendMessage(
            "Season humidity adjustment: " +
                seasonClimate.humidity().normalized()
        );
        sender.sendMessage(
            "Season humidity factor: " +
                seasonalFactor(seasonClimate.humidity())
        );
        sender.sendMessage(
            "Season temperature adjustment: " +
                seasonClimate.temperature().normalized()
        );
        sender.sendMessage(
            "Season temperature factor: " +
                seasonalFactor(seasonClimate.temperature())
        );
    }

    private void reportPerformanceVariables(
        CommandSender sender, BiomeProfile biome, Assessment assessment, boolean includeGrowthFactors
    ) {
        reportBiomeVariables(sender, biome);
        reportSeasonVariables(sender, assessment.seasonClimate());
        if (assessment.preferences().isPresent()) {
            CropPerformanceProfile performanceProfile = assessment.preferences().get();
            CropEnvironmentalState environmentalState = assessment.environment();
            reportEnvironmentalPreference(
                sender,
                "wind speed",
                environmentalState.windSpeed(),
                performanceProfile.preferredWindSpeed()
            );
            reportEnvironmentalPreference(
                sender,
                "rain strength",
                environmentalState.rainStrength(),
                performanceProfile.preferredRainStrength()
            );
            reportEnvironmentalPreference(
                sender,
                "humidity",
                environmentalState.humidity(),
                performanceProfile.preferredHumidity()
            );
            reportEnvironmentalPreference(
                sender,
                "temperature",
                environmentalState.temperature(),
                performanceProfile.preferredTemperature()
            );
            reportEnvironmentalPreference(
                sender,
                "solar incidence",
                environmentalState.solarIncidence(),
                performanceProfile.preferredSolarIncidence()
            );
            reportEnvironmentalPreference(
                sender,
                "soil fertility",
                environmentalState.soilFertility(),
                performanceProfile.preferredSoilFertility()
            );
        } else {
            sender.sendMessage("Crop performance profile: unsupported (neutral fallback)");
        }
        reportPerformanceResult(sender, assessment.performance(), includeGrowthFactors);
    }

    private static void reportYieldVariables(
        CommandSender sender,
        CropKind cropKind,
        Harvest harvest
    ) {
        String displayName = displayName(cropKind);
        String lowerDisplayName = lowerDisplayName(cropKind);
        CropYieldMultiplierRange multiplierRange = harvest.configuredRange();

        sender.sendMessage(displayName + " yield policy: supported");
        sender.sendMessage(
            "Configured " +
                lowerDisplayName +
                " yield multiplier range: " +
                multiplierRange.minimum() +
                "—" +
                multiplierRange.maximum()
        );
        sender.sendMessage(
            "Seasonal " +
                lowerDisplayName +
                " yield factor: " +
                harvest.seasonalFactor()
        );
        sender.sendMessage(
            "Effective " +
                lowerDisplayName +
                " yield multiplier range: " +
                harvest.effectiveMinimum() +
                "—" +
                harvest.effectiveMaximum()
        );
        sender.sendMessage(
            "Runtime " +
                lowerDisplayName +
                " yield quantity: vanilla produce quantity * selected multiplier, with probabilistic rounding for fractional results"
        );
    }

    private static void reportEnvironmentalPreference(
        CommandSender sender,
        String variableName,
        NormalizedEnvironmentalValue actual,
        NormalizedEnvironmentalValue preferred
    ) {
        sender.sendMessage(
            "Crop environmental " +
                variableName +
                ": actual=" +
                actual.normalized() +
                ", preferred=" +
                preferred.normalized()
        );
    }

    private static void reportPerformanceResult(
        CommandSender sender,
        CropPerformanceResult performance,
        boolean includeGrowthFactors
    ) {
        sender.sendMessage(
            "Crop performance overall score: " +
                (performance.overallScore().isPresent()
                    ? performance.overallScore().getAsDouble()
                    : "neutral fallback")
        );
        if (includeGrowthFactors) {
            sender.sendMessage(
                "Crop growth speed factor: " +
                    performance.growthSpeedFactor() +
                    " (age-stage multiplier after the chance check)"
            );
            sender.sendMessage(
                "Crop growth chance factor: " + performance.growthChanceFactor()
            );
        }
        sender.sendMessage(
            "Harvest quantity factor: " + performance.harvestQuantityFactor()
        );
    }

    private static double seasonalFactor(SeasonalAdjustment seasonAdjustment) {
        return 1.0 + seasonAdjustment.normalized();
    }

    private static String displayName(CropKind cropKind) {
        String singularName = singularize(cropKind.policyKey()).replace('_', ' ');
        return (
            Character.toUpperCase(singularName.charAt(0)) +
            singularName.substring(1)
        );
    }

    private static String singularize(String policyKey) {
        if (policyKey.endsWith("oes")) {
            return policyKey.substring(0, policyKey.length() - 2);
        }
        if (policyKey.endsWith("s")) {
            return policyKey.substring(0, policyKey.length() - 1);
        }
        return policyKey;
    }

    private static String lowerDisplayName(CropKind cropKind) {
        return displayName(cropKind).toLowerCase();
    }

    private static BlockPosition positionOf(Block block) {
        World world = block.getWorld();
        return new BlockPosition(
            new WorldReference(world.getUID()),
            block.getX(),
            block.getY(),
            block.getZ()
        );
    }
}
