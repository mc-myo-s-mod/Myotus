package me.myogoo.myotus.api.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.Rect2i;
import org.jetbrains.annotations.ApiStatus;

/**
 * Client-thread API for the current container. Attach after init (or later after server sync).
 * Reinitialization reflows the same panels. Closing the screen automatically detaches them.
 */
public final class FloatingPanels {
    private static FloatingPanels current;

    private final AbstractContainerScreen<?> screen;
    private final PanelGroup<FloatingPanel> group = new PanelGroup<>();
    private boolean drawingTooltip;
    private int mouseX, mouseY;

    private FloatingPanels(AbstractContainerScreen<?> screen) {
        this.screen = screen;
    }

    /**
     * Returns false for a stale screen (for instance when inventory init redirects to creative).
     * A duplicate attachment on a live screen is a programming error; use get() on reinit.
     */
    public static boolean attach(AbstractContainerScreen<?> screen, String id, FloatingPanel panel) {
        Objects.requireNonNull(screen, "screen");
        if (Minecraft.getInstance().screen != screen) return false;
        if (current != null && current.screen != screen) close(current.screen);
        if (current == null) current = new FloatingPanels(screen);
        current.group.attach(id, panel);
        current.layout();
        return true;
    }

    public static Optional<FloatingPanel> get(Screen screen, String id) {
        return active(screen) ? Optional.ofNullable(current.group.get(id)) : Optional.empty();
    }

    public static boolean remove(Screen screen, String id) {
        return active(screen) && current.group.remove(id);
    }

    public static void resetPosition(String owner, String key) {
        var name = PanelState.storageKey(owner, key);
        FloatingPanel.SAVED.write(name, null);
        if (current != null) {
            for (var panel : current.group.layers()) {
                if (name.equals(panel.positionKey)) panel.reloadPosition();
            }
        }
    }

    private static boolean active(Screen screen) {
        return current != null && current.screen == screen;
    }

    /** Whether the pointer is directly over a visible panel, independently of drag capture. */
    public static boolean covers(Screen screen, double x, double y) {
        return active(screen) && current.group.at(x, y) != null;
    }

    /** Snapshot only: never call a layout policy recursively while a recipe viewer is measuring. */
    public static List<Rect2i> exclusionAreas(Screen screen) {
        if (!active(screen)) return List.of();
        var result = new ArrayList<Rect2i>();
        for (var panel : current.group.layers()) {
            if (!panel.isVisible()) continue;
            var r = panel.movement.exclusion();
            result.add(new Rect2i(r.x(), r.y(), r.width(), r.height()));
        }
        return List.copyOf(result);
    }

    private void layout() {
        if (group.empty()) return;
        var viewport = new PanelRect(0, 0, screen.width, screen.height);
        var host = new PanelRect(screen.getLeftPos(), screen.getTopPos(), screen.getImageWidth(), screen.getImageHeight());
        var occupied = new ArrayList<PanelRect>();
        if (screen instanceof CreativeModeInventoryScreen) {
            // Vanilla draws both tab rows outside the background, not as child widgets.
            occupied.add(new PanelRect(host.x(), host.y() - 28, host.width(), 28));
            occupied.add(new PanelRect(host.x(), host.bottom(), host.width(), 28));
        }
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget w && w.visible && w.getWidth() > 0 && w.getHeight() > 0) {
                var rect = new PanelRect(w.getX(), w.getY(), w.getWidth(), w.getHeight());
                if (!host.contains(rect) && viewport.intersects(rect)) occupied.add(rect);
            }
        }
        for (var slot : screen.getMenu().slots) {
            int x = host.x() + slot.x, y = host.y() + slot.y;
            if (slot.x >= 0 && slot.y >= 0 && slot.x + 16 <= host.width() && slot.y + 16 <= host.height()) continue;
            var rect = new PanelRect(x - 1, y - 1, 18, 18);
            if (viewport.intersects(rect) && slot.isActive()) occupied.add(rect);
        }
        group.layout(viewport, host, occupied);
    }

    @ApiStatus.Internal
    public static void init(AbstractContainerScreen<?> screen) {
        if (active(screen)) current.layout();
    }

    @ApiStatus.Internal
    public static void close(Screen screen) {
        if (active(screen)) {
            var old = current;
            current = null;
            old.group.close();
        }
    }

    @ApiStatus.Internal
    public static void beforeRender(Screen screen, int x, int y) {
        if (!active(screen)) return;
        current.mouseX = x;
        current.mouseY = y;
        current.layout();
    }

    @ApiStatus.Internal
    public static boolean blocksTooltip(Screen screen) {
        return active(screen) && !current.drawingTooltip && current.group.blocks(current.mouseX, current.mouseY);
    }

    @ApiStatus.Internal
    public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
        if (active(screen) && !current.group.empty()) current.draw(graphics, x, y, partialTick);
    }

    private void draw(GuiGraphicsExtractor graphics, int x, int y, float partialTick) {
        var hovered = group.at(x, y);
        for (var panel : group.layers()) {
            if (!panel.attached || !panel.isVisible()) continue;
            graphics.nextStratum();
            graphics.pose().pushMatrix();
            try {
                panel.draw(graphics, x, y, partialTick, panel == hovered);
            } finally {
                graphics.pose().popMatrix();
            }
        }
        if (hovered != null && hovered.attached && !hovered.isMoving() && !hovered.isDragging()) {
            var lines = hovered.tooltip(x, y);
            if (lines.isEmpty()) return;
            drawingTooltip = true;
            try {
                graphics.nextStratum();
                graphics.tooltip(Minecraft.getInstance().font, lines.stream()
                        .map(line -> ClientTooltipComponent.create(line.getVisualOrderText())).toList(),
                        x, y, DefaultTooltipPositioner.INSTANCE, null);
            } finally {
                drawingTooltip = false;
            }
        }
    }

    @ApiStatus.Internal
    public static boolean mouseDown(Screen screen, double x, double y, int button) {
        return active(screen) && current.group.mouseDown(x, y, button);
    }

    @ApiStatus.Internal
    public static boolean mouseUp(Screen screen, double x, double y, int button) {
        return active(screen) && current.group.mouseUp(x, y, button);
    }

    @ApiStatus.Internal
    public static boolean mouseDrag(Screen screen, double x, double y, int button) {
        return active(screen) && current.group.mouseDrag(x, y, button, Minecraft.getInstance().hasShiftDown());
    }

    @ApiStatus.Internal
    public static boolean mouseScroll(Screen screen, double x, double y, double horizontal, double vertical) {
        return active(screen) && current.group.mouseScroll(x, y, horizontal, vertical);
    }

    @ApiStatus.Internal
    public static boolean keyPressed(Screen screen, int key, int scan, int modifiers) {
        return active(screen) && current.group.keyPressed(key, scan, modifiers);
    }

    @ApiStatus.Internal
    public static boolean keyReleased(Screen screen, int key, int scan, int modifiers) {
        return active(screen) && current.group.keyReleased(key, scan, modifiers);
    }

    @ApiStatus.Internal
    public static boolean charTyped(Screen screen, int codePoint, int modifiers) {
        return active(screen) && current.group.charTyped(codePoint, modifiers);
    }
}
