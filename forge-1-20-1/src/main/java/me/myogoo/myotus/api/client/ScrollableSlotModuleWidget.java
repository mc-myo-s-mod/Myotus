package me.myogoo.myotus.api.client;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import appeng.client.Point;
import appeng.client.gui.Tooltip;
import appeng.client.gui.widgets.Scrollbar;
import appeng.menu.SlotSemantic;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.config.MyotusClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

/**
 * Five-row vertical scrollable slot panel sharing drag, snapping and layering.
 *
 * <p>Custom fixed-grid modules should extend {@link AbstractSlotTerminalModuleWidget} directly.</p>
 */
public class ScrollableSlotModuleWidget extends AbstractSlotTerminalModuleWidget {
    private static final int SLOT_SIZE = 18;
    private static final int PADDING = 5;
    private static final int VISIBLE_ROWS = 5;
    private static final int SCROLLBAR_WIDTH = 7;
    private static final int SCROLLBAR_INSET = 2;
    private static final int COLUMN_WIDTH = SLOT_SIZE + PADDING * 2;

    private final Scrollbar scrollbar = new Scrollbar(Scrollbar.SMALL);

    public ScrollableSlotModuleWidget(MEStorageMenu menu, SlotSemantic semantic) {
        this(menu, semantic, (TerminalModulePositionStore) null);
    }

    public ScrollableSlotModuleWidget(MEStorageMenu menu, SlotSemantic semantic,
            @Nullable TerminalModulePositionStore positionStore) {
        this(menu, semantic, positionStore, MyotusClientConfig.CLIENT.animatePanelMovement::get, System::nanoTime,
                MyotusClientConfig.CLIENT.snapPanelMovement::get);
    }

    public ScrollableSlotModuleWidget(MEStorageMenu menu, SlotSemantic semantic,
            @Nullable TerminalModulePositionStore positionStore, BooleanSupplier animateMovement,
            LongSupplier nanoTime, BooleanSupplier snapMovement) {
        super(menu, semantic, COLUMN_WIDTH, PADDING * 2 + VISIBLE_ROWS * SLOT_SIZE,
                positionStore, animateMovement, nanoTime, snapMovement);
        scrollbar.setCaptureMouseWheel(false);
        configureScrollbar();
    }

    /** @deprecated Use {@link #ScrollableSlotModuleWidget(MEStorageMenu, SlotSemantic, TerminalModulePositionStore)}. */
    @Deprecated(forRemoval = true)
    public ScrollableSlotModuleWidget(MEStorageMenu menu, SlotSemantic semantic,
            @Nullable ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition) {
        this(menu, semantic, savedPosition, MyotusClientConfig.CLIENT.animatePanelMovement::get, System::nanoTime,
                MyotusClientConfig.CLIENT.snapPanelMovement::get);
    }

    /** @deprecated Test/legacy bridge; prefer {@link TerminalModulePositionStore}. */
    @Deprecated(forRemoval = true)
    public ScrollableSlotModuleWidget(MEStorageMenu menu, SlotSemantic semantic,
            @Nullable ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition, BooleanSupplier animateMovement,
            LongSupplier nanoTime) {
        this(menu, semantic, savedPosition, animateMovement, nanoTime, () -> false);
    }

    /** @deprecated Test/legacy bridge; prefer {@link TerminalModulePositionStore}. */
    @Deprecated(forRemoval = true)
    public ScrollableSlotModuleWidget(MEStorageMenu menu, SlotSemantic semantic,
            @Nullable ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition, BooleanSupplier animateMovement,
            LongSupplier nanoTime, BooleanSupplier snapMovement) {
        super(menu, semantic, COLUMN_WIDTH, PADDING * 2 + VISIBLE_ROWS * SLOT_SIZE,
                savedPosition, animateMovement, nanoTime, snapMovement);
        scrollbar.setCaptureMouseWheel(false);
        configureScrollbar();
    }

    private void configureScrollbar() {
        scrollbar.setRange(0, Math.max(0, getSlots().size() - VISIBLE_ROWS), 1);
        scrollbar.setHeight(rows() * SLOT_SIZE - 2);
        scrollbar.setPosition(new Point(getX() + COLUMN_WIDTH - SCROLLBAR_INSET, getY() + PADDING + 1));
    }

    @Override
    public void setSize(int width, int height) {
    }

    @Override
    public Rect2i getBounds() {
        return new Rect2i(getX(), getY(), COLUMN_WIDTH + (scrolling() ? SCROLLBAR_WIDTH - SCROLLBAR_INSET : 0),
                PADDING * 2 + rows() * SLOT_SIZE);
    }

    @Override
    protected void updateSlotPositions() {
        configureScrollbar();
        List<Slot> slots = getSlots();
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            int row = i - scrollbar.getCurrentScroll();
            if (row >= 0 && row < VISIBLE_ROWS) {
                slot.x = getX() + PADDING + 1;
                slot.y = getY() + PADDING + row * SLOT_SIZE + 1;
            }
        }
    }

    @Override
    protected List<Slot> visibleSlots() {
        List<Slot> slots = getSlots();
        int first = scrollbar.getCurrentScroll();
        return slots.subList(first, Math.min(slots.size(), first + VISIBLE_ROWS));
    }

    @Override
    protected int dragHandleHeight() {
        return PADDING;
    }

    @Override
    protected boolean canStartDrag(Point mouse) {
        if (super.canStartDrag(mouse)) return true;
        if (scrolling() && mouse.isIn(new Rect2i(getX() + COLUMN_WIDTH - SCROLLBAR_INSET,
                getY() + PADDING + 1, SCROLLBAR_WIDTH, rows() * SLOT_SIZE - 2))) return false;
        for (Slot slot : visibleSlots()) {
            if (slot.isActive() && mouse.getX() >= slot.x && mouse.getX() < slot.x + 16
                    && mouse.getY() >= slot.y && mouse.getY() < slot.y + 16) return false;
        }
        return true;
    }

    @Override
    protected void drawPanelBackground(GuiGraphics graphics) {
        drawPanelFrame(graphics, new Rect2i(getX(), getY(), COLUMN_WIDTH, PADDING * 2 + rows() * SLOT_SIZE));
        for (Slot slot : visibleSlots()) {
            drawSlotBackground(graphics, slot);
        }
        if (scrolling()) {
            int trackX = getX() + COLUMN_WIDTH - SCROLLBAR_INSET;
            int trackY = getY() + PADDING + 1;
            graphics.fill(trackX, trackY, trackX + SCROLLBAR_WIDTH,
                    trackY + rows() * SLOT_SIZE - 2, 0xff363636);
        }
    }

    @Override
    protected void renderContent(GuiGraphics graphics, Point mouse, float layerHeight,
            Consumer<Slot> renderSlot, Consumer<Slot> renderHighlight) {
        super.renderContent(graphics, mouse, layerHeight, renderSlot, renderHighlight);
        if (scrolling()) {
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0, 0, layerHeight * 0.4f);
                scrollbar.drawForegroundLayer(graphics, getBounds(), mouse);
                graphics.flush();
            } finally {
                graphics.pose().popPose();
            }
        }
    }

    @Override
    public void tick() {
        if (scrolling()) {
            scrollbar.tick();
        }
    }

    @Override
    protected boolean onContentMouseDown(Point mouse, int button) {
        if (scrolling() && mouse.getX() >= getX() + COLUMN_WIDTH - SCROLLBAR_INSET
                && mouse.getY() >= getY() + PADDING + 1
                && mouse.getY() < getY() + PADDING + rows() * SLOT_SIZE - 1) {
            scrollbar.onMouseDown(mouse, button);
            return true;
        }
        return super.onContentMouseDown(mouse, button);
    }

    @Override
    protected boolean onContentMouseUp(Point mouse, int button) {
        scrollbar.onMouseUp(mouse, button);
        return false;
    }

    @Override
    protected boolean onContentMouseDrag(Point mouse, int button) {
        return scrolling() && scrollbar.onMouseDrag(mouse, button);
    }

    @Override
    protected boolean onContentMouseWheel(Point mouse, double delta) {
        return scrolling() && scrollbar.onMouseWheel(mouse, delta);
    }

    @Override
    public Tooltip getTooltip(int mouseX, int mouseY) {
        if (isMoving() || mouseY < getY() + dragHandleHeight()) {
            return null;
        }
        return getSlots().isEmpty() && new Point(mouseX, mouseY).isIn(getBounds())
                ? new Tooltip(Component.translatable("gui.myotus.terminal_module.no_slots")) : null;
    }

    private int rows() {
        return Math.max(1, Math.min(VISIBLE_ROWS, getSlots().size()));
    }

    protected boolean scrolling() {
        return getSlots().size() > VISIBLE_ROWS;
    }
}
