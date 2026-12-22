package me.myogoo.myotus.client.compat;

import appeng.client.gui.me.common.MEStorageScreen;
import me.myogoo.myotus.api.client.FloatingPanels;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;

import java.util.stream.Stream;

/** AE2 26.1.12 provides its own JEI handler but no longer forwards widget bounds to EMI or REI. */
final class TerminalExclusions {
    private TerminalExclusions() {}

    static Stream<Rect2i> areas(Screen screen) {
        var panels = FloatingPanels.exclusionAreas(screen).stream();
        return screen instanceof MEStorageScreen<?> terminal
                ? Stream.concat(panels, terminal.getExclusionZones().stream()) : panels;
    }
}
