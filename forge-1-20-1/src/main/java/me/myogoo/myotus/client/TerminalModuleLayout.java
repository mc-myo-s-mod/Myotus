package me.myogoo.myotus.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import appeng.client.Point;
import me.myogoo.myotus.api.client.AbstractTerminalModuleWidget;
import net.minecraft.client.renderer.Rect2i;

/** Default positions are terminal-relative. Dragged and saved positions still belong to the widget. */
public final class TerminalModuleLayout {
    private static final TerminalModulePlacement<Rect2i> PLACEMENT = new TerminalModulePlacement<>(
            Rect2i::getX, Rect2i::getY, Rect2i::getWidth, Rect2i::getHeight);

    private TerminalModuleLayout() {
    }

    public static void layout(List<? extends AbstractTerminalModuleWidget> panels, Rect2i viewport, Rect2i terminal,
                              int inventoryY, List<Rect2i> obstacles) {
        if (panels.isEmpty()) return;

        var sizes = panels.stream().map(AbstractTerminalModuleWidget::getBounds).toList();
        Predicate<Rect2i> canPlace = candidate -> PLACEMENT.canPlace(candidate, terminal, obstacles);
        PLACEMENT.layout(sizes, viewport, terminal, inventoryY, obstacles,
                (index, x, y) -> panels.get(index).layout(new Point(x, y), viewport, canPlace));

        // Take peer bounds only after every panel has its current layout, including after a resize.
        for (var panel : panels) {
            var targets = new ArrayList<Rect2i>();
            targets.add(terminal);
            targets.addAll(obstacles);
            for (var other : panels) {
                if (other != panel && other.isVisible()) targets.add(other.getBounds());
            }
            panel.setSnapTargets(targets);
        }
    }
}
