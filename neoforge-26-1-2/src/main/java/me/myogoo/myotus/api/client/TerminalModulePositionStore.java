package me.myogoo.myotus.api.client;

import java.util.Optional;
import appeng.client.Point;
import org.jetbrains.annotations.Nullable;

/** Persists a terminal module's dialog-relative position. */
public interface TerminalModulePositionStore {
    Optional<Point> get();
    void set(@Nullable Point position);
}
