package me.myogoo.myotus.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Computes default module positions and collision checks directly on each loader's rectangles. */
record TerminalModulePlacement<R>(ToIntFunction<R> getX, ToIntFunction<R> getY,
                                  ToIntFunction<R> getWidth, ToIntFunction<R> getHeight) {
    private static final int GAP = 2;

    @FunctionalInterface
    interface Placer {
        void place(int index, int x, int y);
    }

    void layout(List<R> sizes, R viewport, R terminal, int inventoryY, List<R> obstacles, Placer placer) {
        if (sizes.isEmpty()) return;

        int left = xOf(terminal) - 24;
        int right = xOf(terminal) + widthOf(terminal) + GAP;
        for (var obstacle : obstacles) {
            if (widthOf(obstacle) <= 0 || heightOf(obstacle) <= 0) continue;
            left = Math.min(left, xOf(obstacle) - GAP);
            right = Math.max(right, xOf(obstacle) + widthOf(obstacle) + GAP);
        }

        int rowWidth = -GAP, maxWidth = 0, maxHeight = 0;
        for (var size : sizes) {
            rowWidth += widthOf(size) + GAP;
            maxWidth = Math.max(maxWidth, widthOf(size));
            maxHeight = Math.max(maxHeight, heightOf(size));
        }
        if (rowWidth <= left - xOf(viewport)) {
            int x = left - rowWidth;
            int y = fitY(inventoryY - 6, maxHeight, viewport);
            for (int i = 0; i < sizes.size(); i++) {
                placer.place(i, x, y);
                x += widthOf(sizes.get(i)) + GAP;
            }
        } else {
            var columns = new ArrayList<Integer>();
            for (int offset = 0; columns.size() < sizes.size(); offset += maxWidth + GAP) {
                boolean fitsLeft = left - offset - maxWidth >= xOf(viewport);
                boolean fitsRight = right + offset + maxWidth <= xOf(viewport) + widthOf(viewport);
                if (!fitsLeft && !fitsRight) break;
                if (fitsLeft) columns.add(left - offset);
                if (fitsRight) columns.add(right + offset);
            }
            if (columns.isEmpty()) columns.add(left);
            int height = columnHeight(sizes, columns.size(), heightOf(terminal), heightOf(viewport));
            int top = fitY(yOf(terminal) + (heightOf(terminal) - height) / 2, height, viewport);
            int column = 0, y = top;
            for (int i = 0; i < sizes.size(); i++) {
                var size = sizes.get(i);
                if (height > heightOf(viewport)) {
                    // Even full-height columns overflow. Stagger the headers instead of clamping them to one point.
                    column = i % columns.size();
                    int rows = (sizes.size() - 1 - column) / columns.size();
                    y = yOf(viewport) + (i / columns.size()) * Math.max(0, heightOf(viewport) - maxHeight)
                            / Math.max(1, rows);
                } else if (y + heightOf(size) > top + height) {
                    column++;
                    y = top;
                }
                int edge = columns.get(column);
                int x = edge <= left ? edge - widthOf(size) : edge;
                placer.place(i, x, y);
                y += heightOf(size) + GAP;
            }
        }
    }

    // Peers are snap targets, not obstacles: the user may intentionally overlap them.
    boolean canPlace(R candidate, R terminal, List<R> obstacles) {
        if (overlaps(candidate, terminal)) return false;
        for (var obstacle : obstacles) {
            if (overlaps(candidate, obstacle)) return false;
        }
        return true;
    }

    // Find the shortest columns that fit in registration order, without moving panels on focus changes.
    private int columnHeight(List<R> sizes, int columns, int terminalHeight, int viewportHeight) {
        int low = Math.min(terminalHeight, viewportHeight);
        int high = viewportHeight + 1;
        while (low < high) {
            int height = (low + high) / 2;
            int count = 1, used = 0;
            for (var size : sizes) {
                if (heightOf(size) > height) {
                    count = columns + 1;
                    break;
                }
                if (used + heightOf(size) > height) {
                    count++;
                    used = 0;
                }
                used += heightOf(size) + GAP;
            }
            if (count > columns) low = height + 1;
            else high = height;
        }
        return low;
    }

    private int fitY(int y, int height, R viewport) {
        return Math.max(yOf(viewport), Math.min(y, yOf(viewport) + heightOf(viewport) - height));
    }

    private boolean overlaps(R first, R second) {
        return widthOf(second) > 0 && heightOf(second) > 0
                && xOf(first) < xOf(second) + widthOf(second) && xOf(first) + widthOf(first) > xOf(second)
                && yOf(first) < yOf(second) + heightOf(second) && yOf(first) + heightOf(first) > yOf(second);
    }

    private int xOf(R rect) { return getX.applyAsInt(rect); }
    private int yOf(R rect) { return getY.applyAsInt(rect); }
    private int widthOf(R rect) { return getWidth.applyAsInt(rect); }
    private int heightOf(R rect) { return getHeight.applyAsInt(rect); }
}
