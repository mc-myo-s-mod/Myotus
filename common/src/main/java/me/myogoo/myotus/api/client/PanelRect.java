package me.myogoo.myotus.api.client;

/** An immutable, half-open rectangle measured in logical GUI pixels. */
public record PanelRect(int x, int y, int width, int height) {
    public PanelRect {
        if (width < 0 || height < 0 || x > Integer.MAX_VALUE - width || y > Integer.MAX_VALUE - height) {
            throw new IllegalArgumentException("Invalid panel rectangle");
        }
    }

    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < right() && mouseY >= y && mouseY < bottom();
    }

    public boolean contains(PanelRect other) {
        return x <= other.x && y <= other.y && other.right() <= right() && other.bottom() <= bottom();
    }

    /** Rectangles that only share an edge do not intersect. Empty rectangles never intersect. */
    public boolean intersects(PanelRect other) {
        return width > 0 && height > 0 && other.width > 0 && other.height > 0
                && x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom();
    }

    /** Expands every edge by this many pixels. A negative value insets the rectangle. */
    public PanelRect padded(int pixels) {
        return new PanelRect(Math.subtractExact(x, pixels), Math.subtractExact(y, pixels),
                Math.toIntExact(width + 2L * pixels), Math.toIntExact(height + 2L * pixels));
    }

    public PanelRect at(int x, int y) {
        return new PanelRect(x, y, width, height);
    }
}
