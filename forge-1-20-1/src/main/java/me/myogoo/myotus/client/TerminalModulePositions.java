package me.myogoo.myotus.client;

import appeng.client.Point;
import me.myogoo.myotus.api.client.TerminalModulePositionStore;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Persistent per-card position storage for client terminal modules. */
public final class TerminalModulePositions {
    private final PanelPositionFile positions;
    private final Map<String, TerminalModulePositionStore> stores = new LinkedHashMap<>();

    public TerminalModulePositions(Path path) {
        positions = new PanelPositionFile(path);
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
        return stores.computeIfAbsent(id.toString(), key -> new TerminalModulePositionStore() {
            @Override
            public Optional<Point> get() {
                return positions.get(key).map(p -> new Point(p.x(), p.y()));
            }

            @Override
            public void set(@Nullable Point point) {
                positions.set(key, point == null ? null : new PanelPositionFile.Offset(point.getX(), point.getY()));
            }
        });
    }

    private void reset() {
        positions.clear();
    }

    private static final class Default {
        private static final TerminalModulePositions INSTANCE = new TerminalModulePositions(resolveConfigPath());

        private static Path resolveConfigPath() {
            Path configDir = FMLPaths.CONFIGDIR.get();
            return (configDir != null ? configDir : Path.of("build/tmp/test-config"))
                    .resolve("myotus-module-positions.json");
        }
    }
}
