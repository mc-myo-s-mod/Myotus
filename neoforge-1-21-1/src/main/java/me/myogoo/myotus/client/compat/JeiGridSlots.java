package me.myogoo.myotus.client.compat;

import java.util.BitSet;
import java.util.Set;

import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.ingredients.GuiIngredientProperties;
import org.jetbrains.annotations.ApiStatus;

/** Scores JEI's rectangular grid candidates without constructing every SlotLayout. */
@ApiStatus.Internal
public final class JeiGridSlots {
    // JEI 19.x: calculateSlots(..., null, 0) tests each slot expanded by two pixels.
    private static final int PADDING = 2;
    private static final int WIDTH = GuiIngredientProperties.getWidth(1);
    private static final int HEIGHT = GuiIngredientProperties.getHeight(1);

    private JeiGridSlots() {}

    /** Negative means the candidate is outside JEI's normal grid limits; defer to JEI. */
    public static int count(ImmutableRect2i grid, Set<ImmutableRect2i> exclusions) {
        if (grid.isEmpty()) return 0;
        int cols = Math.ceilDiv(grid.getWidth(), WIDTH);
        int rows = Math.ceilDiv(grid.getHeight(), HEIGHT);
        if (cols < 1 || rows < 1 || cols > 100 || rows > 100) return -1;

        // A partial last cell still occupies its full size. Use grid-relative, half-open
        // intervals so merely touching an expanded slot does not block it.
        int width = cols * WIDTH;
        int height = rows * HEIGHT;
        BitSet blocked = null;
        for (var area : exclusions) {
            if (area.isEmpty()) continue;
            long x = (long) area.getX() - grid.getX();
            long y = (long) area.getY() - grid.getY();
            long right = x + area.getWidth() + PADDING;
            long bottom = y + area.getHeight() + PADDING;
            if (right <= 0 || bottom <= 0 || x >= width + PADDING || y >= height + PADDING) continue;

            int firstCol = (int) Math.max(0, x - PADDING) / WIDTH;
            int lastCol = Math.ceilDiv((int) Math.min(width, right), WIDTH);
            int firstRow = (int) Math.max(0, y - PADDING) / HEIGHT;
            int lastRow = Math.ceilDiv((int) Math.min(height, bottom), HEIGHT);
            if (blocked == null) blocked = new BitSet(cols * rows);
            for (int row = firstRow; row < lastRow; row++) {
                blocked.set(row * cols + firstCol, row * cols + lastCol);
            }
        }
        return cols * rows - (blocked == null ? 0 : blocked.cardinality());
    }
}
