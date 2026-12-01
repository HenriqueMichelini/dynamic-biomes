package io.github.henriquemichelini.dynamicbiomes.animals.inspection.presentation;

import io.github.henriquemichelini.dynamicbiomes.animals.climate.domain.AnimalClimate;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.domain.AnimalKind;
import io.github.henriquemichelini.dynamicbiomes.animals.identity.infrastructure.PaperAnimalMapper;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.application.AnimalInspectionService;
import io.github.henriquemichelini.dynamicbiomes.animals.inspection.application.AnimalInspectionService.Report;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress;
import io.github.henriquemichelini.dynamicbiomes.animals.temperature.domain.AnimalTemperatureStress.Risk;
import io.github.henriquemichelini.dynamicbiomes.biome.identity.domain.BiomeId;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;

public final class AnimalInspectDiagnostic {
    private final AnimalInspectionService inspectionService;

    public AnimalInspectDiagnostic(AnimalInspectionService inspectionService) {
        this.inspectionService = Objects.requireNonNull(inspectionService);
    }

    public void inspect(CommandSender sender, Entity target) {
        AnimalKind animal = PaperAnimalMapper.kind(target.getType());
        Report report = inspectionService.inspect(animal, PaperAnimalMapper.position(target));
        Optional<AnimalClimate> climate = report.assessment().climate();

        sender.sendMessage("Target animal: " + animal.name());
        sender.sendMessage("Current biome: " + report.assessment().biomeId().map(BiomeId::value).orElse("unknown"));
        sender.sendMessage("Current season: " + report.season().value());
        if (climate.isEmpty()) {
            sender.sendMessage("Animal climate: neutral fallback (missing profile)");
        }
        sender.sendMessage("Season-adjusted temperature: "
            + climate.map(value -> decimal(value.temperature().normalized())).orElse("unavailable"));
        sender.sendMessage("Season-adjusted humidity: "
            + climate.map(value -> decimal(value.humidity().normalized())).orElse("unavailable"));
        String multiplier = decimal(report.suitability()) + "×";
        sender.sendMessage("Climate suitability: " + multiplier);
        sender.sendMessage("Base breeding chance: " + percent(report.breeding().base()));
        sender.sendMessage("Effective breeding chance (eligible attempt): " + percent(report.breeding().effective()));
        sender.sendMessage("Extra baby chance (given successful breeding): "
            + percent(report.breeding().extraBabyGivenSuccess()));
        sender.sendMessage("Temperature stress: " + temperatureStress(report));
        sender.sendMessage("Eligible death-drop multiplier: " + multiplier);
    }

    public Component hudSummary(Entity target) {
        AnimalKind animal = PaperAnimalMapper.kind(target.getType());
        Report report = inspectionService.inspect(animal, PaperAnimalMapper.position(target));
        String stress = report.temperatureRisk()
            .map(risk -> risk.kind() == AnimalTemperatureStress.Kind.COLD ? "Cold stress · " : "Heat stress · ")
            .orElse("");
        return Component.translatable(target.getType().translationKey())
            .append(Component.text(" · " + stress + percent(report.breeding().effective()) + " breeding chance"));
    }

    private static String temperatureStress(Report report) {
        if (report.assessment().climate().isEmpty()) {
            return "skipped (missing profile)";
        }
        return report.temperatureRisk().map(AnimalInspectDiagnostic::formatRisk).orElse("safe");
    }

    private static String formatRisk(Risk risk) {
        String stress = risk.kind() == AnimalTemperatureStress.Kind.COLD ? "cold" : "hot";
        return stress + " (" + percent(risk.chance()) + " per check, " + decimal(risk.damage()) + " health points)";
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String percent(double chance) {
        return decimal(chance * 100.0) + "%";
    }
}
