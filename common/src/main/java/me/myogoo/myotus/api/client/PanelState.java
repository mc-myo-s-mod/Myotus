package me.myogoo.myotus.api.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import me.myogoo.myotus.api.client.PanelMovement.Pos;
import me.myogoo.myotus.client.PanelPositionFile;

/** Non-rendering part of FloatingPanel. All coordinates here are absolute logical screen pixels. */
abstract class PanelState {
    interface Positions {
        Pos read(String key);
        void write(String key, Pos offset);

        static Positions in(Path configDir) {
            var file = new PanelPositionFile(configDir.resolve("myotus-floating-positions.json"));
            return new Positions() {
                @Override
                public Pos read(String key) {
                    return file.get(key).map(p -> new Pos(p.x(), p.y())).orElse(null);
                }

                @Override
                public void write(String key, Pos offset) {
                    file.set(key, offset == null ? null : new PanelPositionFile.Offset(offset.x(), offset.y()));
                }
            };
        }
    }

    final PanelMovement movement;
    private final Positions positions;
    private PanelPlacement placement;
    private PanelPlacement tab = PanelPlacement.fixed(23, 14);
    String positionKey;
    private Pos preferred;
    private boolean allowOverlap;
    private boolean requestedCollapse;
    private boolean collapsed;
    private boolean focused;
    private PanelPlacement.Context lastContext;
    private PanelRect host;
    private PanelRect reportedBounds;
    private boolean dirty = true;
    boolean attached;

    PanelState(PanelPlacement placement, PanelMovement movement, Positions positions) {
        this.placement = Objects.requireNonNull(placement);
        this.movement = movement;
        this.positions = positions;
        movement.visible = false;
    }

    public final PanelRect bounds() { return movement.bounds(); }
    public final boolean isVisible() { return movement.visible; }
    public final boolean isDragging() { return movement.isDragging(); }
    public final boolean isMoving() { return movement.isMoving(); }
    public final boolean isFocused() { return focused; }
    public final boolean isCollapsed() { return collapsed; }

    /** Call after changing inputs captured by a custom placement strategy. */
    public final void requestLayout() { dirty = true; }

    public final void setPlacement(PanelPlacement placement) {
        this.placement = Objects.requireNonNull(placement);
        requestLayout();
    }
    /** Explicit opt-in for overlays. By default the host and its controls are protected. */
    public final void setAllowOverlap(boolean allow) {
        allowOverlap = allow;
        requestLayout();
    }

    /**
     * Allow the handle highlight, drop preview and blocked outline for this panel (default true).
     * False suppresses it even when enabled globally. Dragging and snap guides are unaffected.
     */
    public final void setHandleHighlightEnabled(boolean enabled) {
        movement.handleHighlightEnabled = enabled;
    }

    public final void setCollapsedSize(int width, int height) {
        tab = PanelPlacement.fixed(width, height);
        requestLayout();
    }

    public final void setCollapsed(boolean collapse) {
        requestedCollapse = collapse;
        requestLayout();
    }

    static String storageKey(String owner, String key) {
        if (owner.isBlank() || owner.contains("/") || key.isBlank()) {
            throw new IllegalArgumentException("Expected an addon namespace and a non-blank position key");
        }
        return owner + "/" + key;
    }

    /** Opt into persistent, host-relative offsets. No file is created until a drag commits. */
    public final void setPositionKey(String owner, String key) {
        positionKey = storageKey(owner, key);
        reloadPosition();
    }

    final void reloadPosition() {
        preferred = positionKey == null ? null : positions.read(positionKey);
        movement.cancel();
        requestLayout();
    }

    public final void resetPosition() {
        if (positionKey != null) positions.write(positionKey, null);
        reloadPosition();
    }

    /** Extra occupied areas such as external machine tabs. Called before layout, not from viewer queries. */
    protected List<PanelRect> obstacles() { return List.of(); }

    protected int dragHandleHeight() { return 5; }

    protected boolean canStartDrag(double x, double y) {
        return y < bounds().y() + dragHandleHeight();
    }

    protected void onLayout() {}
    protected void onRemoved() {}
    protected void focusChanged(boolean focused) {}
    protected void mouseDown(double x, double y, int button) {}
    protected void mouseDrag(double x, double y, int button) {}
    protected void mouseUp(double x, double y, int button) {}
    protected void mouseScroll(double x, double y, double horizontal, double vertical) {}
    protected boolean keyPressed(int key, int scan, int modifiers) { return false; }
    protected boolean keyReleased(int key, int scan, int modifiers) { return false; }
    protected boolean charTyped(int codePoint, int modifiers) { return false; }

    final void focus(boolean value) {
        if (value != focused) {
            focused = value;
            focusChanged(value);
        }
    }

    final void detach() {
        attached = false;
        focus(false);
        movement.cancel();
        movement.visible = false;
        lastContext = null;
        reportedBounds = null;
        onRemoved();
    }

    final void commitDrag() {
        Pos target = movement.release();
        if (target != null && !collapsed) {
            preferred = new Pos(target.x() - host.x(), target.y() - host.y());
            if (positionKey != null) positions.write(positionKey, preferred);
        }
        // A layout callback may reset the position, select another menu key or detach.
        notifyLayout();
    }

    final void layout(PanelRect viewport, PanelRect host, List<PanelRect> occupied, List<PanelRect> peers) {
        movement.update();
        var extra = obstacles();
        var all = new ArrayList<>(occupied);
        all.addAll(extra);
        var protectedArea = new PanelPlacement.Context(viewport, host, all, allowOverlap);
        all.addAll(peers);
        var context = new PanelPlacement.Context(viewport, host, all, allowOverlap);
        if (!dirty && context.equals(lastContext)) {
            notifyLayout();
            return;
        }
        dirty = false;
        lastContext = context;
        this.host = host;
        snapObstacles = protectedArea.obstacles();

        // Peers guide auto-placement and snapping but manual overlap is intentional (z order).
        var choice = requestedCollapse ? Optional.<PanelRect>empty() : restored(protectedArea)
                .or(() -> placement.place(context).filter(protectedArea::fits));
        collapsed = choice.isEmpty();
        if (collapsed) {
            choice = tab.place(context).or(() -> tab.place(protectedArea));
        }
        if (choice.isEmpty()) {
            movement.cancel();
            movement.visible = false;
            focus(false);
            return;
        }
        var selected = choice.get();
        if (selected.width() != bounds().width() || selected.height() != bounds().height()) {
            movement.cancel();
        }
        movement.size(selected.width(), selected.height());
        movement.restore(null);
        movement.layout(new Pos(selected.x(), selected.y()), viewport, protectedArea::fits);
        reportedBounds = null;
        notifyLayout();
    }

    final void notifyLayout() {
        if (isVisible() && !bounds().equals(reportedBounds)) {
            reportedBounds = bounds();
            onLayout();
        }
    }

    private List<PanelRect> snapObstacles = List.of();

    final void refreshSnapTargets(List<PanelRect> peers) {
        var targets = new ArrayList<>(peers);
        targets.remove(movement.exclusion());
        targets.add(host);
        targets.addAll(snapObstacles);
        // Model the four viewport edges as adjacent strips so they use the same snap threshold
        // and Shift bypass as a neighboring window. No screen edge is an occupied interior area.
        var v = lastContext.viewport();
        targets.add(new PanelRect(v.x() - 1, v.y(), 1, v.height()));
        targets.add(new PanelRect(v.right(), v.y(), 1, v.height()));
        targets.add(new PanelRect(v.x(), v.y() - 1, v.width(), 1));
        targets.add(new PanelRect(v.x(), v.bottom(), v.width(), 1));
        movement.setSnapTargets(targets);
    }

    private Optional<PanelRect> restored(PanelPlacement.Context area) {
        if (preferred == null) return Optional.empty();
        long x = (long) host.x() + preferred.x();
        long y = (long) host.y() + preferred.y();
        if (!area.viewport().contains(x, y)) return Optional.empty();
        return placement.restore(area, (int) x, (int) y).filter(area::fits);
    }
}
