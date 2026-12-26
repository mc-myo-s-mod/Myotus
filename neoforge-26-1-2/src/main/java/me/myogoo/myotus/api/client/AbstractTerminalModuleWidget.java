package me.myogoo.myotus.api.client;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

import appeng.client.Point;
import appeng.client.gui.ICompositeWidget;
import me.myogoo.myotus.config.MyotusConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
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
 * <p>Without an explicit {@link TerminalModulePositionStore}, a registered widget uses its card's
 * position store. An empty position selects automatic placement.</p>
 *
 * @since 19.2.1-SNAPSHOT (NeoForge 1.21.1)
 */
public abstract class AbstractTerminalModuleWidget implements ICompositeWidget {
    private final @Nullable TerminalModulePositionStore explicitPositionStore;
    private @Nullable TerminalModulePositionStore defaultPositionStore;
    private final PanelMovement movement;
    private int width;
    private int height;

    protected AbstractTerminalModuleWidget(int width, int height) {
        this(width, height, null);
    }

    protected AbstractTerminalModuleWidget(int width, int height,
            @Nullable TerminalModulePositionStore savedPosition) {
        this(width, height, savedPosition, MyotusConfig.CLIENT.animatePanelMovement::get, System::nanoTime,
                MyotusConfig.CLIENT.snapPanelMovement::get);
    }

    protected AbstractTerminalModuleWidget(int width, int height, BooleanSupplier animateMovement,
            LongSupplier nanoTime, BooleanSupplier snapMovement) {
        this(width, height, null, animateMovement, nanoTime, snapMovement);
    }

    protected AbstractTerminalModuleWidget(int width, int height,
            @Nullable TerminalModulePositionStore savedPosition, BooleanSupplier animateMovement,
            LongSupplier nanoTime, BooleanSupplier snapMovement) {
        checkSize(width, height);
        this.width = width;
        this.height = height;
        this.explicitPositionStore = savedPosition;
        this.movement = new PanelMovement(width, height, animateMovement, nanoTime, snapMovement);
    }

    @ApiStatus.Internal
    public final void bindDefaultPositionStore(TerminalModulePositionStore store) {
        if (explicitPositionStore == null) defaultPositionStore = Objects.requireNonNull(store);
    }

    private @Nullable TerminalModulePositionStore positionStore() {
        return explicitPositionStore != null ? explicitPositionStore : defaultPositionStore;
    }

    private static void checkSize(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Module dimensions must be positive");
        }
    }

    protected final int getX() { return movement.x; }
    protected final int getY() { return movement.y; }

    private static PanelMovement.Pos pos(Point p) {
        return new PanelMovement.Pos(p.getX(), p.getY());
    }

    private static PanelRect rect(Rect2i bounds) {
        return new PanelRect(bounds.getX(), bounds.getY(), bounds.getWidth(), bounds.getHeight());
    }

    // Slot widgets can report a dynamic size even when AE2 supplies a fixed style.
    private void syncSize() {
        var bounds = getBounds();
        movement.size(bounds.getWidth(), bounds.getHeight());
    }

    @Override
    public final void setPosition(Point position) {
        syncSize();
        movement.setPosition(pos(position));
        updateBeforeRender();
    }

    public final boolean isMoving() { return movement.isMoving(); }
    public final boolean isDragging() { return movement.isDragging(); }

    /** Disable the handle highlight, drop preview and blocked outline without changing movement or snap guides. */
    public final void setHandleHighlightEnabled(boolean enabled) {
        movement.handleHighlightEnabled = enabled;
    }

    protected boolean canStartDrag(Point mouse) { return mouse.getY() < getY() + dragHandleHeight(); }

    protected boolean isSnapBypassed() {
        try {
            var mc = Minecraft.getInstance();
            return mc != null && mc.hasShiftDown();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** The preferred position stays intact when the viewport needs a temporary fallback. */
    public final void layout(Point defaultPosition, Rect2i movementBounds, Predicate<Rect2i> canPlace) {
        syncSize();
        var store = positionStore();
        if (store != null && !isDragging()) {
            movement.restore(store.get().map(AbstractTerminalModuleWidget::pos).orElse(null));
        }
        movement.layout(pos(defaultPosition), rect(movementBounds),
                b -> canPlace.test(new Rect2i(b.x(), b.y(), b.width(), b.height())));
        updateBeforeRender();
    }

    public final void setSnapTargets(List<Rect2i> targets) {
        movement.setSnapTargets(targets.stream().map(AbstractTerminalModuleWidget::rect).toList());
    }

    @Override
    public final boolean isVisible() { return movement.visible; }

    @Override
    public void setSize(int width, int height) {
        checkSize(width, height);
        this.width = width;
        this.height = height;
    }

    @Override
    public Rect2i getBounds() {
        return new Rect2i(getX(), getY(), width, height);
    }

    @Override
    public final void addExclusionZones(List<Rect2i> exclusionZones, Rect2i screenBounds) {
        if (!isVisible()) return;
        syncSize();
        var r = movement.exclusion();
        if (r.x() < 0 || r.y() < 0 || r.right() > screenBounds.getWidth() || r.bottom() > screenBounds.getHeight()) {
            exclusionZones.add(new Rect2i(screenBounds.getX() + r.x(), screenBounds.getY() + r.y(),
                    r.width(), r.height()));
        }
    }

    public boolean ownsSlot(Slot slot) {
        return false;
    }

    @Override
    public final void updateBeforeRender() {
        movement.update();
        updateContent();
    }

    /** Update native slot positions even when hidden. */
    protected void updateContent() {}

    protected int dragHandleHeight() { return 5; }

    protected void drawPanelBackground(GuiGraphicsExtractor graphics) {}

    public static void drawPanelFrame(GuiGraphicsExtractor graphics, Rect2i bounds) {
        drawPanelFrame(graphics, bounds, null);
    }

    public static void drawPanelFrame(GuiGraphicsExtractor graphics, Rect2i bounds, @Nullable Component title) {
        PanelDrawing.frame(graphics, bounds, title);
    }

    public static void drawSlotBackground(GuiGraphicsExtractor graphics, Slot slot) {
        PanelDrawing.slot(graphics, slot);
    }

    /** Content uses dialog coordinates. Slotless implementations can ignore both slot callbacks. */
    public final void render(GuiGraphicsExtractor graphics, Point mouse, float layerHeight,
            Consumer<Slot> renderSlot, Consumer<Slot> renderHighlight) {
        if (!isVisible()) return;
        syncSize();
        PanelDrawing.draw(graphics, movement, graphics != null && !isMoving() && mouse.isIn(getBounds())
                && canStartDrag(mouse), () -> {
            drawPanelBackground(graphics);
            renderContent(graphics, mouse, layerHeight, renderSlot, renderHighlight);
        });
    }

    protected void renderContent(GuiGraphicsExtractor graphics, Point mouse, float layerHeight,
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
        if (!isVisible() || !mouse.isIn(getBounds())) return false;
        if (isMoving()) return true;
        if (button == 0 && canStartDrag(mouse)) {
            syncSize();
            movement.begin(pos(mouse));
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
        boolean dragging = button == 0 && isDragging();
        if (dragging) {
            var target = movement.release();
            var store = positionStore();
            if (target != null && store != null) store.set(new Point(target.x(), target.y()));
            updateBeforeRender();
        }
        boolean handled = onContentMouseUp(mouse, button);
        return dragging || handled;
    }

    @Override
    public final boolean onMouseDrag(Point mouse, int button) {
        if (button == 0 && isDragging()) {
            syncSize();
            movement.drag(pos(mouse), isSnapBypassed());
            updateBeforeRender();
            return true;
        }
        return isVisible() && !isMoving() && onContentMouseDrag(mouse, button);
    }

    @Override
    public final boolean onMouseWheel(Point mouse, double delta) {
        return isVisible() && !isMoving() && mouse.isIn(getBounds()) && onContentMouseWheel(mouse, delta);
    }
}




