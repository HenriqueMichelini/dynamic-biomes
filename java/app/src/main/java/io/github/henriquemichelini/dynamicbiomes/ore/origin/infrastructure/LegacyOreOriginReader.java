package io.github.henriquemichelini.dynamicbiomes.ore.origin.infrastructure;

import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOrigin;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginPersistenceException;
import io.github.henriquemichelini.dynamicbiomes.ore.origin.domain.OreOriginType;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.BlockPosition;
import io.github.henriquemichelini.dynamicbiomes.spatial.domain.WorldReference;
import java.io.IOException;
import java.io.Reader;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.representer.Representer;

final class LegacyOreOriginReader {
    private LegacyOreOriginReader() {}

    static Set<BlockPosition> readPlayerPlaced(Path legacyFile) {
        if (Files.notExists(legacyFile)) return Set.of();

        Set<BlockPosition> seen = new HashSet<>();
        Set<BlockPosition> placed = new HashSet<>();
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        DumperOptions dumper = new DumperOptions();
        try (FileChannel snapshot = FileChannel.open(legacyFile);
             Reader reader = Channels.newReader(snapshot, StandardCharsets.UTF_8)) {
            // A UTF-8 snapshot has at most one code point per byte. Older plugin versions
            // could write snapshots much larger than SnakeYAML's default limit.
            options.setCodePointLimit((int) Math.min(snapshot.size(), Integer.MAX_VALUE));
            Object loaded = new Yaml(new SafeConstructor(options), new Representer(dumper), dumper, options)
                .load(reader);
            Map<?, ?> root = requiredMap(loaded, "repository root");
            List<?> entries = requiredList(root.get("origins"), "origins");
            for (int index = 0; index < entries.size(); index++) {
                OreOrigin origin = parseOrigin(requiredMap(entries.get(index), "origins[" + index + "]"), index);
                if (!seen.add(origin.position())) throw invalid("duplicate position at origins[" + index + "]");
                if (origin.type() == OreOriginType.PLAYER_PLACED) placed.add(origin.position());
            }
            return placed;
        } catch (IOException failure) {
            throw new OreOriginPersistenceException("Could not read legacy ore origins in " + legacyFile, failure);
        }
    }

    private static OreOrigin parseOrigin(Map<?, ?> entry, int index) {
        String context = "origins[" + index + "]";
        UUID worldId;
        try {
            worldId = UUID.fromString(requiredString(entry, "world", context));
        } catch (IllegalArgumentException exception) {
            throw invalid(context + ".world must be a valid UUID", exception);
        }

        BlockPosition position = new BlockPosition(
            new WorldReference(worldId),
            requiredInteger(entry, "x", context),
            requiredInteger(entry, "y", context),
            requiredInteger(entry, "z", context)
        );
        OreOriginType type;
        try {
            type = OreOriginType.valueOf(
                requiredString(entry, "type", context)
            );
        } catch (IllegalArgumentException exception) {
            throw invalid(
                context + ".type must be a valid ore origin type",
                exception
            );
        }
        return new OreOrigin(position, type);
    }

    private static Map<?, ?> requiredMap(Object value, String context) {
        if (!(value instanceof Map<?, ?> map)) {
            throw invalid(context + " must be a mapping");
        }
        return map;
    }

    private static List<?> requiredList(Object value, String context) {
        if (!(value instanceof List<?> list)) {
            throw invalid(context + " must be a sequence");
        }
        return list;
    }

    private static String requiredString(
        Map<?, ?> entry,
        String key,
        String context
    ) {
        Object value = entry.get(key);
        if (!(value instanceof String string) || string.isBlank()) {
            throw invalid(context + "." + key + " must be a non-blank string");
        }
        return string;
    }

    private static int requiredInteger(
        Map<?, ?> entry,
        String key,
        String context
    ) {
        Object value = entry.get(key);
        if (!(value instanceof Number number)) {
            throw invalid(context + "." + key + " must be an integer");
        }
        long longValue = number.longValue();
        if (
            longValue < Integer.MIN_VALUE ||
            longValue > Integer.MAX_VALUE ||
            number.doubleValue() != longValue
        ) {
            throw invalid(context + "." + key + " must be an integer");
        }
        return (int) longValue;
    }

    private static IllegalArgumentException invalid(String detail) {
        return new IllegalArgumentException(
            "Invalid ore origin repository data: " + detail
        );
    }

    private static IllegalArgumentException invalid(
        String detail,
        Exception cause
    ) {
        return new IllegalArgumentException(
            "Invalid ore origin repository data: " + detail,
            cause
        );
    }
}
