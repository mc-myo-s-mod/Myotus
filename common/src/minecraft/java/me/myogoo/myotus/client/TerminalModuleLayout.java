package me.myogoo.myotus.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import appeng.client.Point;
import me.myogoo.myotus.api.client.AbstractTerminalModuleWidget;
import net.minecraft.client.renderer.Rect2i;

/** Default positions are terminal-relative. Dragged and saved positions still belong to the widget. */
public final class TerminalModuleLayout {
    private static final int GAP = 2;

    private TerminalModuleLayout() {
    }

    public static void layout(List<? extends AbstractTerminalModuleWidget> panels, Rect2i viewport, Rect2i terminal,
                              int inventoryY, List<Rect2i> obstacles) {
        if (panels.isEmpty()) return;

        int left = terminal.getX() - 24;
        int right = terminal.getX() + terminal.getWidth() + GAP;
        for (var obstacle : obstacles) {
            if (obstacle.getWidth() <= 0 || obstacle.getHeight() <= 0) continue;
            left = Math.min(left, obstacle.getX() - GAP);
            right = Math.max(right, obstacle.getX() + obstacle.getWidth() + GAP);
        }

        // Peers are snap targets, not obstacles: the user may intentionally overlap them.
        Predicate<Rect2i> canPlace = candidate -> {
            if (overlaps(candidate, terminal)) return false;
            for (var obstacle : obstacles) {
                if (overlaps(candidate, obstacle)) return false;
            }
            return true;
        };
        var sizes = panels.stream().map(AbstractTerminalModuleWidget::getBounds).toList();
        int rowWidth = -GAP, maxWidth = 0, maxHeight = 0;
        for (var size : sizes) {
            rowWidth += size.getWidth() + GAP;
            maxWidth = Math.max(maxWidth, size.getWidth());
            maxHeight = Math.max(maxHeight, size.getHeight());
        }
        if (rowWidth <= left - viewport.getX()) {
            int x = left - rowWidth;
            int y = fitY(inventoryY - 6, maxHeight, viewport);
            for (int i = 0; i < panels.size(); i++) {
                panels.get(i).layout(new Point(x, y), viewport, canPlace);
                x += sizes.get(i).getWidth() + GAP;
            }
        } else {
            var columns = new ArrayList<Integer>();
            for (int offset = 0; columns.size() < panels.size(); offset += maxWidth + GAP) {
                boolean fitsLeft = left - offset - maxWidth >= viewport.getX();
                boolean fitsRight = right + offset + maxWidth <= viewport.getX() + viewport.getWidth();
                if (!fitsLeft && !fitsRight) break;
                if (fitsLeft) columns.add(left - offset);
                if (fitsRight) columns.add(right + offset);
            }
            if (columns.isEmpty()) columns.add(left);
            int height = columnHeight(sizes, columns.size(), terminal.getHeight(), viewport.getHeight());
            int top = fitY(terminal.getY() + (terminal.getHeight() - height) / 2, height, viewport);
            int column = 0, y = top;
            for (int i = 0; i < panels.size(); i++) {
                var size = sizes.get(i);
                if (height > viewport.getHeight()) {
                    // Even full-height columns overflow. Stagger the headers instead of clamping them to one point.
                    column = i % columns.size();
                    int rows = (panels.size() - 1 - column) / columns.size();
                    y = viewport.getY() + (i / columns.size()) * Math.max(0, viewport.getHeight() - maxHeight)
                            / Math.max(1, rows);
                } else if (y + size.getHeight() > top + height) {
                    column++;
                    y = top;
                }
                int edge = columns.get(column);
                int x = edge <= left ? edge - size.getWidth() : edge;
                panels.get(i).layout(new Point(x, y), viewport, canPlace);
                y += size.getHeight() + GAP;
            }
        }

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

    // Find the shortest columns that fit in registration order, without moving panels on focus changes.
    private static int columnHeight(List<Rect2i> sizes, int columns, int terminalHeight, int viewportHeight) {
        int low = Math.min(terminalHeight, viewportHeight);
        int high = viewportHeight + 1;
        while (low < high) {
            int height = (low + high) / 2;
            int count = 1, used = 0;
            for (var size : sizes) {
                if (size.getHeight() > height) {
                    count = columns + 1;
                    break;
                }
                if (used + size.getHeight() > height) {
                    count++;
                    used = 0;
                }
                used += size.getHeight() + GAP;
            }
            if (count > columns) low = height + 1;
            else high = height;
        }
        return low;
    }

    private static int fitY(int y, int height, Rect2i viewport) {
        return Math.max(viewport.getY(), Math.min(y, viewport.getY() + viewport.getHeight() - height));
    }

    private static boolean overlaps(Rect2i first, Rect2i second) {
        return second.getWidth() > 0 && second.getHeight() > 0
                && first.getX() < second.getX() + second.getWidth() && first.getX() + first.getWidth() > second.getX()
                && first.getY() < second.getY() + second.getHeight() && first.getY() + first.getHeight() > second.getY();
    }
}
