package me.myogoo.myotus.api.client;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

import appeng.client.Point;
import appeng.client.gui.ICompositeWidget;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.TextureTransform;
import me.myogoo.myotus.config.MyotusClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus;

/**
 * Client-only base for movable terminal modules, with no menu or slots required.
 * Register a fresh instance through {@link me.myogoo.myotus.api.MyotusAPI.Client#registerTerminalModule}.
 * Bounds, mouse positions and content rendering use dialog-relative coordinates, including this widget's x/y.
 * Constructors never call extension hooks.
 *
 * <p>Use the content hooks for managed rendering and input. Vanilla children added through
 * {@link #populateScreen} belong to the whole screen and do not inherit module movement, layering or input
 * occlusion. Ordinary {@link ICompositeWidget} registrations remain supported independently.</p>
 *
 * <p>Position storage accepts an empty list for automatic placement or two integers for x/y.
 * Register addon-owned storage with
 * {@link me.myogoo.myotus.api.MyotusAPI.Client#registerTerminalModulePosition} to include it in position resets.</p>
 *
 * @since 19.2.1-SNAPSHOT (NeoForge 1.21.1)
 */
public abstract class AbstractTerminalModuleWidget implements ICompositeWidget {
    private static final long MOVE_DURATION_NANOS = 160_000_000L;
    private static final int SNAP_DISTANCE = 6;
    private static final Blitter PANEL_FRAME = Blitter.texture("guis/extra_panels.png", 128, 128);

    private final ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition;
    private final TerminalModulePositionStore explicitPositionStore;
    private @Nullable TerminalModulePositionStore defaultPositionStore;
    private final BooleanSupplier animateMovement;
    private final BooleanSupplier snapMovement;
    private final LongSupplier nanoTime;
    private int x;
    private int y;
    private int width;
    private int height;
    private Point draggedPosition;
    private Point dragOffset;
    private Point dragStartPosition;
    private Rect2i dragExclusionBounds;
    private boolean movedDuringDrag;
    private Point lastValidDragPosition;
    private @Nullable Point dropPreviewPosition;
    private int snappedEdgeX;
    private int snappedEdgeY;
    private Point animationStart;
    private Point animationTarget;
    private long animationStartedAt;
    private Rect2i movementBounds;
    private List<Rect2i> snapTargets = List.of();
    private Predicate<Rect2i> canPlace = bounds -> true;
    private boolean visible = true;

    protected AbstractTerminalModuleWidget(int width, int height) {
        this(width, height, (@Nullable TerminalModulePositionStore) null);
    }

    protected AbstractTerminalModuleWidget(int width, int height,
            @Nullable TerminalModulePositionStore savedPosition) {
        this(width, height, savedPosition, MyotusClientConfig.CLIENT.animatePanelMovement::get, System::nanoTime,
                MyotusClientConfig.CLIENT.snapPanelMovement::get);
    }

    protected AbstractTerminalModuleWidget(int width, int height, BooleanSupplier animateMovement,
            LongSupplier nanoTime, BooleanSupplier snapMovement) {
        this(width, height, (@Nullable TerminalModulePositionStore) null, animateMovement, nanoTime, snapMovement);
    }

    @Deprecated
    protected AbstractTerminalModuleWidget(int width, int height,
            @Nullable ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition) {
        this(width, height, savedPosition, MyotusClientConfig.CLIENT.animatePanelMovement::get, System::nanoTime,
                MyotusClientConfig.CLIENT.snapPanelMovement::get);
    }

    @Deprecated
    protected AbstractTerminalModuleWidget(int width, int height,
            @Nullable ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition, BooleanSupplier animateMovement,
            LongSupplier nanoTime, BooleanSupplier snapMovement) {
        checkSize(width, height);
        this.width = width;
        this.height = height;
        this.savedPosition = savedPosition;
        this.explicitPositionStore = null;
        this.animateMovement = Objects.requireNonNull(animateMovement, "animateMovement");
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        this.snapMovement = Objects.requireNonNull(snapMovement, "snapMovement");
    }

    protected AbstractTerminalModuleWidget(int width, int height,
            @Nullable TerminalModulePositionStore savedPosition, BooleanSupplier animateMovement,
            LongSupplier nanoTime, BooleanSupplier snapMovement) {
        checkSize(width, height);
        this.width = width;
        this.height = height;
        this.savedPosition = null;
        this.explicitPositionStore = savedPosition;
        this.animateMovement = Objects.requireNonNull(animateMovement, "animateMovement");
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        this.snapMovement = Objects.requireNonNull(snapMovement, "snapMovement");
    }

    @ApiStatus.Internal
    public final void bindDefaultPositionStore(TerminalModulePositionStore store) {
        if (explicitPositionStore == null && savedPosition == null) defaultPositionStore = Objects.requireNonNull(store);
    }

    private @Nullable TerminalModulePositionStore positionStore() {
        if (explicitPositionStore != null) return explicitPositionStore;
        if (savedPosition != null) return new TerminalModulePositionStore() {
            public java.util.Optional<Point> get() {
                List<Integer> value = savedPosition.get();
                return value.size() < 2 ? java.util.Optional.empty() : java.util.Optional.of(new Point(value.get(0), value.get(1)));
            }
            public void set(@Nullable Point position) {
                savedPosition.set(position == null ? List.of() : List.of(position.getX(), position.getY()));
                savedPosition.save();
            }
        };
        return defaultPositionStore;
    }

    private static void checkSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Module dimensions must be positive");
        }
    }

    protected final int getX() {
        return x;
    }

    protected final int getY() {
        return y;
    }

    @Override
    public final void setPosition(Point position) {
        if (draggedPosition != null) {
            position = clamp(draggedPosition);
        }
        settlePosition(position);
        updateBeforeRender();
    }

    // AE2 can lay widgets out again during a drag. Only a different destination cancels the movement.
    private void settlePosition(Point position) {
        if (animationTarget == null || animationTarget.getX() != position.getX()
                || animationTarget.getY() != position.getY()) {
            animationTarget = null;
            x = position.getX();
            y = position.getY();
        }
    }

    public final boolean isMoving() {
        return animationTarget != null;
    }

    public final boolean isDragging() {
        return dragOffset != null;
    }

    private void updateMovement() {
        if (animationTarget == null) {
            return;
        }
        double progress = animateMovement.getAsBoolean()
                ? net.minecraft.util.Mth.clamp((nanoTime.getAsLong() - animationStartedAt) / (double) MOVE_DURATION_NANOS, 0, 1)
                : 1;
        double eased = 1 - Math.pow(1 - progress, 3);
        x = (int) Math.round(animationStart.getX() + (animationTarget.getX() - animationStart.getX()) * eased);
        y = (int) Math.round(animationStart.getY() + (animationTarget.getY() - animationStart.getY()) * eased);
        if (progress >= 1) {
            animationTarget = null;
        }
    }

    /** Keep the user's preferred position intact when the viewport needs a temporary fallback. */
    public final void layout(Point defaultPosition, Rect2i movementBounds, Predicate<Rect2i> canPlace) {
        boolean boundsChanged = this.movementBounds != null && (this.movementBounds.getX() != movementBounds.getX()
                || this.movementBounds.getY() != movementBounds.getY()
                || this.movementBounds.getWidth() != movementBounds.getWidth()
                || this.movementBounds.getHeight() != movementBounds.getHeight());
        if (dragOffset != null) {
            this.movementBounds = movementBounds;
            this.canPlace = canPlace;
            if (boundsChanged) {
                dragExclusionBounds = null;
                Point clamped = clamp(new Point(x, y));
                x = clamped.getX();
                y = clamped.getY();
            }
            Point current = new Point(x, y);
            if (canPlace(current)) {
                dropPreviewPosition = null;
                lastValidDragPosition = current;
                visible = true;
            } else {
                Point candidateDrop = resolveDropPosition(current);
                if (!canPlace(candidateDrop)) candidateDrop = fallbackPosition(defaultPosition, current, movementBounds);
                if (candidateDrop == null) {
                    dragOffset = null;
                    dropPreviewPosition = null;
                    animationTarget = null;
                    dragExclusionBounds = null;
                    snappedEdgeX = 0;
                    snappedEdgeY = 0;
                    movedDuringDrag = false;
                    visible = false;
                    updateBeforeRender();
                    return;
                }
                dropPreviewPosition = candidateDrop;
                if (lastValidDragPosition == null || !canPlace(clamp(lastValidDragPosition))) {
                    lastValidDragPosition = candidateDrop;
                }
                visible = true;
            }
            updateBeforeRender();
            return;
        }
        if (this.movementBounds != null && (this.movementBounds.getX() != movementBounds.getX()
                || this.movementBounds.getY() != movementBounds.getY()
                || this.movementBounds.getWidth() != movementBounds.getWidth()
                || this.movementBounds.getHeight() != movementBounds.getHeight())) {
            animationTarget = null;
            dragExclusionBounds = null;
        }
        this.movementBounds = movementBounds;
        this.canPlace = canPlace;
        TerminalModulePositionStore store = positionStore();
        if (store != null && dragOffset == null) draggedPosition = store.get().orElse(null);
        Point position = clamp(draggedPosition != null ? draggedPosition : defaultPosition);
        if (!canPlace(position)) {
            position = fallbackPosition(defaultPosition, new Point(x, y), movementBounds);
            // Do not overlap the terminal: an impossibly small window must be enlarged to reveal the panel.
            visible = position != null;
            if (!visible) {
                dragOffset = null;
                animationTarget = null;
                updateBeforeRender();
                return;
            }
        }
        visible = true;
        settlePosition(position);
        updateBeforeRender();
    }

    private @Nullable Point fallbackPosition(Point defaultPosition, Point current, Rect2i movementBounds) {
        return java.util.stream.Stream.of(defaultPosition, current,
                        new Point(movementBounds.getX(), movementBounds.getY()),
                        new Point(movementBounds.getX() + movementBounds.getWidth(), movementBounds.getY()),
                        new Point(movementBounds.getX(), movementBounds.getY() + movementBounds.getHeight()),
                        new Point(movementBounds.getX() + movementBounds.getWidth(),
                                movementBounds.getY() + movementBounds.getHeight()))
                .map(this::clamp).filter(this::canPlace).findFirst().orElse(null);
    }

    private boolean canPlace(Point position) {
        Rect2i bounds = getBounds();
        return (movementBounds == null || position.getX() >= movementBounds.getX()
                && position.getY() >= movementBounds.getY()
                && position.getX() + bounds.getWidth() <= movementBounds.getX() + movementBounds.getWidth()
                && position.getY() + bounds.getHeight() <= movementBounds.getY() + movementBounds.getHeight())
                && canPlace.test(new Rect2i(position.getX(), position.getY(), bounds.getWidth(), bounds.getHeight()));
    }

    /** Dialog-relative edges, refreshed after all module panels have been laid out. Excludes this panel. */
    public final void setSnapTargets(List<Rect2i> targets) {
        snapTargets = List.copyOf(targets);
    }

    private Point snapPosition(Point raw) {
        snappedEdgeX = 0;
        snappedEdgeY = 0;
        if (snapTargets.isEmpty() || !snapMovement.getAsBoolean()) {
            return raw;
        }
        int width = getBounds().getWidth();
        int height = getBounds().getHeight();
        var xs = new LinkedHashSet<Integer>();
        var ys = new LinkedHashSet<Integer>();
        for (Rect2i target : snapTargets) {
            if (target.getWidth() <= 0 || target.getHeight() <= 0) {
                continue;
            }
            int right = target.getX() + target.getWidth();
            int bottom = target.getY() + target.getHeight();
            if (raw.getY() + height + SNAP_DISTANCE >= target.getY() && raw.getY() <= bottom + SNAP_DISTANCE) {
                for (int edge : new int[] {target.getX() - width, right, target.getX(), right - width}) {
                    if (Math.abs(edge - raw.getX()) <= SNAP_DISTANCE) {
                        xs.add(edge);
                    }
                }
            }
            if (raw.getX() + width + SNAP_DISTANCE >= target.getX() && raw.getX() <= right + SNAP_DISTANCE) {
                for (int edge : new int[] {target.getY() - height, bottom, target.getY(), bottom - height}) {
                    if (Math.abs(edge - raw.getY()) <= SNAP_DISTANCE) {
                        ys.add(edge);
                    }
                }
            }
        }
        // An edge that is already aligned must beat a nearby alternative, not count as "unsnapped".
        boolean alignedX = xs.contains(raw.getX());
        boolean alignedY = ys.contains(raw.getY());
        xs.add(raw.getX());
        ys.add(raw.getY());
        Point best = raw;
        int bestAxes = 0;
        int bestDistance = Integer.MAX_VALUE;
        for (int snapX : xs) {
            for (int snapY : ys) {
                int axes = (snapX != raw.getX() || alignedX ? 1 : 0)
                        + (snapY != raw.getY() || alignedY ? 1 : 0);
                int distance = Math.abs(snapX - raw.getX()) + Math.abs(snapY - raw.getY());
                if (axes == 0 || axes < bestAxes || axes == bestAxes && distance >= bestDistance) {
                    continue;
                }
                Point candidate = new Point(snapX, snapY);
                if (!canPlace(candidate) || snapTargets.stream().anyMatch(target -> target.getWidth() > 0
                        && target.getHeight() > 0 && snapX < target.getX() + target.getWidth()
                        && snapX + width > target.getX() && snapY < target.getY() + target.getHeight()
                        && snapY + height > target.getY())) {
                    continue;
                }
                best = candidate;
                bestAxes = axes;
                bestDistance = distance;
            }
        }
        if (bestAxes > 0) {
            for (Rect2i target : snapTargets) {
                if (target.getWidth() <= 0 || target.getHeight() <= 0) continue;
                int right = target.getX() + target.getWidth(), bottom = target.getY() + target.getHeight();
                if ((best.getX() != raw.getX() || alignedX) && snappedEdgeX == 0
                        && raw.getY() + height + SNAP_DISTANCE >= target.getY() && raw.getY() <= bottom + SNAP_DISTANCE) {
                    if (best.getX() == target.getX() - width || best.getX() == right - width) snappedEdgeX = 1;
                    else if (best.getX() == right || best.getX() == target.getX()) snappedEdgeX = -1;
                }
                if ((best.getY() != raw.getY() || alignedY) && snappedEdgeY == 0
                        && raw.getX() + width + SNAP_DISTANCE >= target.getX() && raw.getX() <= right + SNAP_DISTANCE) {
                    if (best.getY() == target.getY() - height || best.getY() == bottom - height) snappedEdgeY = 1;
                    else if (best.getY() == bottom || best.getY() == target.getY()) snappedEdgeY = -1;
                }
            }
        }
        return best;
    }

    private Point clearSnapAxes(Point raw) {
        snappedEdgeX = 0;
        snappedEdgeY = 0;
        return raw;
    }

    private Point resolveDropPosition(Point raw) {
        Point best = lastValidDragPosition != null && canPlace(lastValidDragPosition)
                ? lastValidDragPosition : clamp(new Point(x, y));
        int bestDistance = canPlace(best)
                ? Math.abs(best.getX() - raw.getX()) + Math.abs(best.getY() - raw.getY()) : Integer.MAX_VALUE;
        var xs = new LinkedHashSet<Integer>();
        var ys = new LinkedHashSet<Integer>();
        xs.add(raw.getX());
        ys.add(raw.getY());
        if (lastValidDragPosition != null) {
            xs.add(lastValidDragPosition.getX());
            ys.add(lastValidDragPosition.getY());
        }
        int width = getBounds().getWidth(), height = getBounds().getHeight();
        for (Rect2i target : snapTargets) {
            int right = target.getX() + target.getWidth(), bottom = target.getY() + target.getHeight();
            if (target.getWidth() > 0 && target.getHeight() > 0 && raw.getX() < right
                    && raw.getX() + width > target.getX() && raw.getY() < bottom && raw.getY() + height > target.getY()) {
                for (int edge : new int[] {target.getX() - width, right, target.getX(), right - width}) xs.add(edge);
                for (int edge : new int[] {target.getY() - height, bottom, target.getY(), bottom - height}) ys.add(edge);
            }
        }
        for (int cx : xs) for (int cy : ys) {
            Point candidate = clamp(new Point(cx, cy));
            int distance = Math.abs(candidate.getX() - raw.getX()) + Math.abs(candidate.getY() - raw.getY());
            if (distance < bestDistance && canPlace(candidate)) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    @Override
    public final boolean isVisible() {
        return visible;
    }

    private Point clamp(Point position) {
        if (movementBounds == null) {
            return position;
        }
        return new Point(
                net.minecraft.util.Mth.clamp(position.getX(), movementBounds.getX(), Math.max(movementBounds.getX(),
                        movementBounds.getX() + movementBounds.getWidth() - getBounds().getWidth())),
                net.minecraft.util.Mth.clamp(position.getY(), movementBounds.getY(), Math.max(movementBounds.getY(),
                        movementBounds.getY() + movementBounds.getHeight() - getBounds().getHeight())));
    }

    @Override
    public void setSize(int width, int height) {
        checkSize(width, height);
        this.width = width;
        this.height = height;
    }

    @Override
    public Rect2i getBounds() {
        return new Rect2i(x, y, width, height);
    }

    @Override
    public final void addExclusionZones(List<Rect2i> exclusionZones, Rect2i screenBounds) {
        if (!visible) {
            return;
        }
        // Moving exclusion edges make recipe viewers repeatedly reflow their bookmark grid.
        // Keep its layout stable until both the drag and its final animation have finished.
        Rect2i bounds = dragExclusionBounds != null && (dragOffset != null || isMoving())
                ? dragExclusionBounds : getBounds();
        if (bounds.getX() < 0 || bounds.getY() < 0
                || bounds.getX() + bounds.getWidth() > screenBounds.getWidth()
                || bounds.getY() + bounds.getHeight() > screenBounds.getHeight()) {
            exclusionZones.add(new Rect2i(screenBounds.getX() + bounds.getX(), screenBounds.getY() + bounds.getY(),
                    bounds.getWidth(), bounds.getHeight()));
        }
    }

    /** Whether this module owns a native menu slot; slotless modules leave this unchanged. */
    public boolean ownsSlot(Slot slot) {
        return false;
    }

    @Override
    public final void updateBeforeRender() {
        updateMovement();
        if (dragOffset == null && !isMoving()) {
            dragExclusionBounds = null;
        }
        updateContent();
    }

    /** Update content after movement, including when hidden so native slots can be hidden too. */
    protected void updateContent() {
    }

    /** Height of the top-edge drag handle, in pixels; zero disables dragging from the content. */
    protected int dragHandleHeight() {
        return 5;
    }

    protected boolean canStartDrag(Point mouse) {
        return mouse.getY() < y + dragHandleHeight();
    }

    protected boolean isSnapBypassed() {
        try {
            return net.minecraft.client.gui.screens.Screen.hasShiftDown();
        } catch (Throwable ignored) {
            return false;
        }
    }

    protected void drawPanelBackground(GuiGraphics graphics) {
    }

    /** Draws the shared 9-slice panel background and top drag handle bar for module bounds >= 10x10. */
    public static void drawPanelFrame(GuiGraphics graphics, Rect2i bounds) {
        drawPanelFrame(graphics, bounds, null);
    }

    /** Draws the shared 9-slice panel background, top drag handle bar, and an optional clipped title. */
    public static void drawPanelFrame(GuiGraphics graphics, Rect2i bounds, @Nullable Component title) {
        Objects.requireNonNull(graphics, "graphics");
        Objects.requireNonNull(bounds, "bounds");
        int left = bounds.getX(), top = bounds.getY();
        int width = bounds.getWidth(), height = bounds.getHeight();
        if (width < 10 || height < 10) {
            throw new IllegalArgumentException("Panel frame requires at least 10x10 bounds");
        }
        PANEL_FRAME.src(2, 2, 1, 1).dest(left + 5, top + 5, width - 10, height - 10).blit(graphics);
        PANEL_FRAME.src(1, 0, 16, 5).dest(left + 5, top, width - 10, 5).blit(graphics);
        PANEL_FRAME.src(1, 22, 16, 5).dest(left + 5, top + height - 5, width - 10, 5).blit(graphics);
        PANEL_FRAME.src(17, 5, 5, 18).dest(left + width - 5, top + 5, 5, height - 10).blit(graphics);
        PANEL_FRAME.copy().transform(TextureTransform.MIRROR_H).dest(left, top + 5, 5, height - 10).blit(graphics);
        PANEL_FRAME.src(17, 0, 5, 5).dest(left + width - 5, top).blit(graphics);
        PANEL_FRAME.copy().transform(TextureTransform.MIRROR_H).dest(left, top).blit(graphics);
        PANEL_FRAME.src(17, 22, 5, 5).dest(left + width - 5, top + height - 5).blit(graphics);
        PANEL_FRAME.copy().transform(TextureTransform.MIRROR_H).dest(left, top + height - 5).blit(graphics);
        if (width > 18) {
            graphics.fill(left + 9, top + 2, left + width - 9, top + 3, 0xff777787);
            graphics.fill(left + 9, top + 3, left + width - 9, top + 4, 0xffeeeeff);
        }
        if (title != null && width > 12) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, font.substrByWidth(title, width - 12).getString(),
                    left + 6, top + 7, 0xff404040, false);
        }
    }

    /** Draws the standard 18x18 AE2 slot frame centered behind {@code slot}. */
    public static void drawSlotBackground(GuiGraphics graphics, Slot slot) {
        Objects.requireNonNull(graphics, "graphics");
        Objects.requireNonNull(slot, "slot");
        PANEL_FRAME.src(0, 5, 18, 18).dest(slot.x - 1, slot.y - 1).blit(graphics);
    }

    /**
     * Draw this module in its assigned layer. The pose is translated to the dialog origin and this module's
     * Z layer, not to its x/y. Content must stay within its bounds and Z offsets [0, layerHeight).
     * Slotless implementations ignore the native slot callbacks.
     */
    public final void render(GuiGraphics graphics, Point mouse, float layerHeight,
            Consumer<Slot> renderSlot, Consumer<Slot> renderHighlight) {
        if (!visible) return;
        Rect2i bounds = getBounds();
        int bx = bounds.getX(), by = bounds.getY(), bw = bounds.getWidth(), bh = bounds.getHeight();
        if (graphics != null && isDragging()) {
            graphics.fill(bx - 1, by, bx + bw + 3, by + bh + 4, 0x20000000);
            graphics.fill(bx, by + 1, bx + bw + 2, by + bh + 3, 0x38000000);
            if (dropPreviewPosition != null) {
                int px = dropPreviewPosition.getX(), py = dropPreviewPosition.getY();
                graphics.fill(px, py, px + bw, py + bh, 0x2663c5ff);
                drawBorder(graphics, px, py, bw, bh, 0xaa63c5ff);
            }
        }
        drawPanelBackground(graphics);
        renderContent(graphics, mouse, layerHeight, renderSlot, renderHighlight);
        if (graphics != null) {
            if (bw > 18 && (isDragging() || (!isMoving() && mouse.isIn(bounds) && canStartDrag(mouse)))) {
                graphics.fill(bx + 9, by + 2, bx + bw - 9, by + 3, 0xff55b6e8);
                graphics.fill(bx + 9, by + 3, bx + bw - 9, by + 4, 0xffd2f2ff);
            }
            if (isDragging() && dropPreviewPosition != null) {
                drawBorder(graphics, bx, by, bw, bh, 0xccff5555);
            } else if (isDragging()) {
                if (snappedEdgeX != 0) {
                    int edge = snappedEdgeX < 0 ? bx : bx + bw - 1;
                    graphics.fill(edge, by, edge + 1, by + bh, 0xaa63c5ff);
                }
                if (snappedEdgeY != 0) {
                    int edge = snappedEdgeY < 0 ? by : by + bh - 1;
                    graphics.fill(bx, edge, bx + bw, edge + 1, 0xaa63c5ff);
                }
            }
        }
    }

    private static void drawBorder(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y, x + 1, y + height, color);
        graphics.fill(x + width - 1, y, x + width, y + height, color);
    }

    /** Render content within the coordinate and depth contract of {@link #render}. */
    protected void renderContent(GuiGraphics graphics, Point mouse, float layerHeight,
            Consumer<Slot> renderSlot, Consumer<Slot> renderHighlight) {
    }

    /** Return false only to let the screen handle native slots or other native screen input. */
    protected boolean onContentMouseDown(Point mouse, int button) {
        return true;
    }

    /** Also called when capture is cancelled or the module is hidden, to release content gestures. */
    protected boolean onContentMouseUp(Point mouse, int button) {
        return false;
    }

    protected boolean onContentMouseDrag(Point mouse, int button) {
        return false;
    }

    protected boolean onContentMouseWheel(Point mouse, double delta) {
        return false;
    }

    @Override
    public final boolean onMouseDown(Point mouse, int button) {
        if (!visible || !mouse.isIn(getBounds())) {
            return false;
        }
        // A travelling panel may briefly pass over native slots. Do not interact until it arrives.
        if (isMoving()) {
            return true;
        }
        if (button == 0 && canStartDrag(mouse)) {
            dragOffset = new Point(mouse.getX() - x, mouse.getY() - y);
            dragStartPosition = new Point(x, y);
            dragExclusionBounds = getBounds();
            movedDuringDrag = false;
            lastValidDragPosition = new Point(x, y);
            dropPreviewPosition = null;
            snappedEdgeX = 0;
            snappedEdgeY = 0;
            return true;
        }
        return onContentMouseDown(mouse, button);
    }

    @Override
    public final boolean wantsAllMouseUpEvents() {
        return true;
    }

    @Override
    public final boolean onMouseUp(Point mouse, int button) {
        boolean wasDragging = button == 0 && dragOffset != null;
        if (wasDragging) {
            Point current = new Point(x, y);
            Point finalTarget = dropPreviewPosition != null ? dropPreviewPosition
                    : (canPlace(current) ? current : lastValidDragPosition);
            dragOffset = null;
            dropPreviewPosition = null;
            snappedEdgeX = 0;
            snappedEdgeY = 0;
            if (finalTarget == null) {
                dragExclusionBounds = null;
                movedDuringDrag = false;
                updateBeforeRender();
                return true;
            }
            boolean changed = finalTarget.getX() != dragStartPosition.getX() || finalTarget.getY() != dragStartPosition.getY();
            if (movedDuringDrag || changed) draggedPosition = finalTarget;
            if (finalTarget.getX() != x || finalTarget.getY() != y) {
                if (animateMovement.getAsBoolean()) {
                    animationStart = current;
                    animationTarget = finalTarget;
                    animationStartedAt = nanoTime.getAsLong();
                } else {
                    animationTarget = null;
                    x = finalTarget.getX();
                    y = finalTarget.getY();
                }
            }
            TerminalModulePositionStore store = positionStore();
            if (store != null && movedDuringDrag && changed) store.set(finalTarget);
            updateBeforeRender();
        }
        boolean handled = onContentMouseUp(mouse, button);
        return wasDragging || handled;
    }

    @Override
    public final boolean onMouseDrag(Point mouse, int button) {
        if (button == 0 && dragOffset != null) {
            Point raw = clamp(new Point(mouse.getX() - dragOffset.getX(), mouse.getY() - dragOffset.getY()));
            Point candidate = isSnapBypassed() ? clearSnapAxes(raw) : snapPosition(raw);
            animationTarget = null;
            if (canPlace(candidate)) {
                x = candidate.getX();
                y = candidate.getY();
                lastValidDragPosition = candidate;
                draggedPosition = candidate;
                dropPreviewPosition = null;
                movedDuringDrag |= x != dragStartPosition.getX() || y != dragStartPosition.getY();
            } else {
                x = raw.getX();
                y = raw.getY();
                snappedEdgeX = 0;
                snappedEdgeY = 0;
                dropPreviewPosition = resolveDropPosition(raw);
                movedDuringDrag |= dropPreviewPosition.getX() != dragStartPosition.getX()
                        || dropPreviewPosition.getY() != dragStartPosition.getY();
            }
            updateBeforeRender();
            return true;
        }
        return visible && !isMoving() && onContentMouseDrag(mouse, button);
    }

    @Override
    public final boolean onMouseWheel(Point mouse, double delta) {
        return visible && !isMoving() && mouse.isIn(getBounds()) && onContentMouseWheel(mouse, delta);
    }
}




