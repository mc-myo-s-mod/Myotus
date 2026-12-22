package me.myogoo.myotus.api.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** One container lifetime. Registration order determines layout, never focus or z-order. */
final class PanelGroup<P extends PanelState> {
    private final Map<String, P> panels = new LinkedHashMap<>();
    private final List<P> layers = new ArrayList<>();
    private final Map<Integer, P> captured = new HashMap<>();
    private final Map<Integer, P> keys = new HashMap<>();
    private P focused;
    private P moving;
    private boolean closed;

    void attach(String id, P panel) {
        Objects.requireNonNull(panel);
        if (id.isBlank()) throw new IllegalArgumentException("Empty panel id");
        if (closed || panel.attached || panels.containsKey(id)) {
            throw new IllegalStateException("Screen closed or panel already attached: " + id);
        }
        panel.attached = true;
        panels.put(id, panel);
        layers.add(panel);
    }

    P get(String id) { return panels.get(id); }
    boolean empty() { return layers.isEmpty(); }
    List<P> layers() { return List.copyOf(layers); }

    boolean remove(String id) {
        P panel = panels.remove(id);
        if (panel == null) return false;
        layers.remove(panel);
        if (focused == panel) focused = null;
        if (moving == panel) moving = null;
        // Keep the button/key paired until release without retaining removed panels.
        captured.replaceAll((button, owner) -> owner == panel ? null : owner);
        keys.replaceAll((key, owner) -> owner == panel ? null : owner);
        panel.detach();
        return true;
    }

    void close() {
        closed = true;
        for (String id : List.copyOf(panels.keySet())) remove(id);
        captured.clear();
        keys.clear();
    }

    void layout(PanelRect viewport, PanelRect host, List<PanelRect> occupied) {
        var placed = new ArrayList<PanelRect>();
        for (var panel : List.copyOf(panels.values())) {
            if (!panel.attached) continue;
            panel.layout(viewport, host, occupied, placed);
            if (panel.isVisible()) placed.add(panel.movement.exclusion());
        }
        if (moving != null && moving.isDragging()) moving.refreshSnapTargets(placed);
        if (focused != null && !focused.isFocused()) focused = null;
    }

    P at(double x, double y) {
        for (int i = layers.size() - 1; i >= 0; i--) {
            var p = layers.get(i);
            if (p.isVisible() && p.bounds().contains(x, y)) return p;
        }
        return null;
    }

    boolean blocks(double x, double y) { return at(x, y) != null || !captured.isEmpty(); }

    boolean mouseDown(double x, double y, int button) {
        if (captured.containsKey(button)) return true;
        P panel = at(x, y);
        // A focus callback can close the clicked panel. Claim the entire gesture before
        // notifying it so remove() can consume its matching drag/release without a stale owner.
        if (panel != null) captured.put(button, panel);
        if (focused != panel) {
            var previous = focused;
            focused = panel;
            if (previous != null) previous.focus(false);
        }
        if (panel == null) return false;
        if (captured.get(button) != panel) return true;
        layers.remove(panel);
        layers.add(panel);
        panel.focus(true);
        if (!panel.attached || panel.isMoving()) {
            captured.put(button, null);
        } else if (panel.isCollapsed()) {
            if (button == 0) panel.setCollapsed(false);
            captured.put(button, null);
        } else if (button == 0 && panel.canStartDrag(x, y)) {
            moving = panel;
            // The non-dragging path does not need an O(n²) list of snap targets on every frame.
            var visible = layers.stream().filter(PanelState::isVisible).map(p -> p.movement.exclusion()).toList();
            panel.refreshSnapTargets(visible);
            panel.movement.begin(point(x, y));
        } else {
            panel.mouseDown(x, y, button);
        }
        return true;
    }

    private static PanelMovement.Pos point(double x, double y) {
        return new PanelMovement.Pos((int) Math.floor(x), (int) Math.floor(y));
    }

    boolean mouseDrag(double x, double y, int button, boolean bypassSnap) {
        if (!captured.containsKey(button)) return false;
        var panel = captured.get(button);
        if (panel != null && panel.isVisible()) {
            if (button == 0 && panel == moving) {
                panel.movement.drag(point(x, y), bypassSnap);
                panel.notifyLayout();
            } else if (!panel.isMoving() && !panel.isCollapsed()) panel.mouseDrag(x, y, button);
        }
        return true;
    }

    boolean mouseUp(double x, double y, int button) {
        if (!captured.containsKey(button)) return false;
        var panel = captured.remove(button);
        // A resize, reset or auto-collapse can cancel a header drag before release.
        // Never reinterpret its release as a click on the contents.
        if (button == 0 && moving != null) {
            moving = null;
            if (panel != null && panel.isDragging()) panel.commitDrag();
        } else if (panel != null && panel.isVisible()) {
            panel.mouseUp(x, y, button);
        }
        return true;
    }

    boolean mouseScroll(double x, double y, double horizontal, double vertical) {
        var panel = at(x, y);
        if (panel == null) return false;
        if (!panel.isCollapsed() && !panel.isDragging() && !panel.isMoving()) {
            panel.mouseScroll(x, y, horizontal, vertical);
        }
        return true;
    }

    boolean keyPressed(int key, int scan, int modifiers) {
        if (keys.containsKey(key)) {
            var owner = keys.get(key);
            if (owner != null && owner.isVisible() && !owner.isCollapsed()) owner.keyPressed(key, scan, modifiers);
            return true;
        }
        var panel = focused;
        if (panel != null && panel.isVisible() && !panel.isCollapsed() && panel.keyPressed(key, scan, modifiers)) {
            keys.put(key, panel.attached ? panel : null);
            return true;
        }
        return false;
    }

    boolean keyReleased(int key, int scan, int modifiers) {
        if (!keys.containsKey(key)) return false;
        var panel = keys.remove(key);
        if (panel != null) panel.keyReleased(key, scan, modifiers);
        return true;
    }

    boolean charTyped(int codePoint, int modifiers) {
        return focused != null && focused.isVisible() && !focused.isCollapsed()
                && focused.charTyped(codePoint, modifiers);
    }
}
