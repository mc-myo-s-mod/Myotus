package me.myogoo.myotus.client;

import appeng.client.Point;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import me.myogoo.myotus.api.client.TerminalModulePositionStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Persistent per-card position storage for client terminal modules. */
public final class TerminalModulePositions {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path path;
    private final Map<String, int[]> positions;
    private final Map<ResourceLocation, TerminalModulePositionStore> stores = new LinkedHashMap<>();

    public TerminalModulePositions(Path path) {
        this.path = path;
        this.positions = load(path);
    }

    public static TerminalModulePositionStore storeFor(ResourceLocation cardId) {
        return Default.INSTANCE.store(cardId);
    }

    public TerminalModulePositionStore positionStoreFor(ResourceLocation cardId) {
        return store(cardId);
    }

    public static void resetAll() {
        Default.INSTANCE.reset();
    }

    public void resetPositions() {
        reset();
    }

    private TerminalModulePositionStore store(ResourceLocation id) {
        return stores.computeIfAbsent(id, key -> new TerminalModulePositionStore() {
            @Override
            public Optional<Point> get() {
                int[] value = positions.get(key.toString());
                return value == null ? Optional.empty() : Optional.of(new Point(value[0], value[1]));
            }

            @Override
            public void set(@Nullable Point point) {
                if (point == null) positions.remove(key.toString());
                else positions.put(key.toString(), new int[] {point.getX(), point.getY()});
                save();
            }
        });
    }

    private void reset() {
        positions.clear();
        save();
    }

    private void save() {
        try {
            Files.createDirectories(path.toAbsolutePath().getParent());
            Files.writeString(path, GSON.toJson(positions));
        } catch (IOException e) {
            throw new IllegalStateException("Could not save terminal module positions to " + path, e);
        }
    }

    private static Map<String, int[]> load(Path path) {
        if (!Files.exists(path)) return new LinkedHashMap<>();
        try {
            Map<String, int[]> loaded = GSON.fromJson(Files.readString(path), MAP_TYPE);
            if (loaded == null) return new LinkedHashMap<>();
            loaded.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue().length != 2);
            return loaded;
        } catch (IOException | JsonParseException e) {
            throw new IllegalStateException("Could not load terminal module positions from " + path, e);
        }
    }

    private static final java.lang.reflect.Type MAP_TYPE = new com.google.gson.reflect.TypeToken<Map<String, int[]>>() {}.getType();

    private static final class Default {
        private static final TerminalModulePositions INSTANCE = new TerminalModulePositions(resolveConfigPath());

        private static Path resolveConfigPath() {
            Path configDir = FMLPaths.CONFIGDIR.get();
            return (configDir != null ? configDir : Path.of("build/tmp/test-config"))
                    .resolve("myotus-module-positions.json");
        }
    }
}
