package me.myogoo.myotus.client;

import java.util.List;
import java.util.function.Consumer;

import appeng.util.Icon;
import appeng.client.gui.style.TextureTransform;
import appeng.menu.slot.AppEngSlot;
import me.myogoo.myotus.config.MyotusConfig;
import me.myogoo.myotus.menu.MyoSlotSemantics;
import me.myogoo.myotus.menu.TerminalUpgradeHelper;
import me.myogoo.myotus.mixin.ae2.MEStorageScreenAccessor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.Slot;

import appeng.client.Point;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.ICompositeWidget;
import appeng.client.gui.style.Blitter;
import appeng.menu.SlotSemantics;
import appeng.menu.me.common.MEStorageMenu;

/** Shows upgrade and optional View Cell slots alongside the visible ME storage rows. */
public class TerminalUpgradePanel implements ICompositeWidget {

    public static final String WIDGET_ID = "myotus_terminal_upgrade_panel";

    private static final int SLOT_SIZE = 18;
    private static final int PADDING = 5;
    private static final int MAX_ROWS = 5;
    private static final int SCROLLBAR_GUTTER = 5;

    private int rowLimit = MAX_ROWS;
    private int visibleRows = MAX_ROWS;

    // 패널 위치 (screen-relative 좌표, guiLeft/guiTop을 기준)
    private int x;
    private int y;

    // 스크린 원점 (window 좌표)
    private Point screenOrigin = Point.ZERO;

    // 가시성
    private boolean visible = false;
    private boolean slotsHidden = false;

    private final List<Slot> viewCellSlots;
    private final List<Slot> upgradeSlots;
    private final TerminalScrollbar scrollbar = new TerminalScrollbar();

    private final boolean isAe2WtlibScreen;

    public TerminalUpgradePanel(MEStorageMenu menu, int terminalScreenWidth, boolean isAe2WtlibScreen) {
        this(menu, terminalScreenWidth, isAe2WtlibScreen, false);
    }

    public TerminalUpgradePanel(MEStorageMenu menu, int terminalScreenWidth, boolean isAe2WtlibScreen,
            boolean nativeViewCells) {
        this.isAe2WtlibScreen = isAe2WtlibScreen;
        // Native slots must never be moved, including when our panel closes or scrolls.
        this.viewCellSlots = nativeViewCells ? List.of() : menu.getSlots(SlotSemantics.VIEW_CELL);
        this.upgradeSlots = menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT);
        updateScrollRange();
        setPosition(new Point(terminalScreenWidth, 0));
        configureUpgradeSlots(menu);
        hideSlots();
    }

    private void configureUpgradeSlots(MEStorageMenu menu) {
        for (Slot slot : upgradeSlots) {
            if (slot instanceof AppEngSlot appEngSlot) {
                appEngSlot.setIcon(Icon.BACKGROUND_UPGRADE);
                appEngSlot.setEmptyTooltip(() -> TerminalUpgradeHelper.getAvailableUpgradeTooltip(menu));
            }
        }
    }

    @Override
    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
        if (!visible) {
            scrollbar.onMouseUp(Point.ZERO, 0);
            hideSlots(); // 닫힐 때 슬롯 숨김
        } else {
            slotsHidden = false;
        }
    }

    private void hideSlots() {
        if (slotsHidden) {
            return;
        }
        hideViewCellSlots();
        for (Slot slot : upgradeSlots) {
            slot.x = -10000;
            slot.y = -10000;
        }
        slotsHidden = true;
    }

    private void hideViewCellSlots() {
        for (Slot slot : viewCellSlots) {
            slot.x = -10000;
            slot.y = -10000;
        }
    }

    @Override
    public void setPosition(Point position) {
        if (x == position.getX() && y == position.getY()) return;
        x = position.getX();
        y = position.getY();
        positionScrollbar();
        // AE2WTLib may move its own panel after the widget update.
        if (visible) positionSlots();
    }

    @Override
    public void setSize(int width, int height) {
        // MEStorageScreen determines the height, not the widget style.
    }

    @Override
    public Rect2i getBounds() {
        return new Rect2i(x, y, getPanelWidth(), panelHeight());
    }

    @Override
    public void populateScreen(Consumer<AbstractWidget> addWidget, Rect2i bounds, AEBaseScreen<?> screen) {
        screenOrigin = Point.fromTopLeft(bounds);
        setTerminalRows(screen instanceof MEStorageScreenAccessor terminal
                ? terminal.myotus$getVisibleRows() : MAX_ROWS);
    }

    void setTerminalRows(int rows) {
        rowLimit = Math.clamp(rows, 1, MAX_ROWS);
        updateScrollRange();
        positionScrollbar();
        if (visible) positionSlots();
    }

    private int columnHeight() {
        return Math.max(upgradeSlots.size(), showViewCellSlots() ? viewCellSlots.size() : 0);
    }

    private void updateScrollRange() {
        int count = columnHeight();
        int rows = Math.clamp(count, 1, rowLimit);
        if (visibleRows != rows) {
            scrollbar.onMouseUp(Point.ZERO, 0);
            visibleRows = rows;
        }
        scrollbar.setHeight(visibleRows * SLOT_SIZE - 2);
        scrollbar.setRange(0, Math.max(0, count - visibleRows), 1);
    }

    @Override
    public void updateBeforeRender() {
        if (!visible) {
            hideSlots();
            return;
        }
        slotsHidden = false;
        updateScrollRange();
        positionScrollbar();
        positionSlots();
    }

    private void positionSlots() {
        int columnX = x + (isAe2WtlibScreen ? PADDING : MyoSlotBlitter.LEFT_PADDING);
        if (showViewCellSlots()) {
            positionColumn(viewCellSlots, columnX);
            columnX += SLOT_SIZE;
        } else {
            hideViewCellSlots();
        }
        positionColumn(upgradeSlots, columnX);
    }

    private void positionColumn(List<Slot> slots, int columnX) {
        // Pin the shorter column to its last page while the longer column keeps scrolling.
        int first = Math.min(scrollbar.getCurrentScroll(), Math.max(0, slots.size() - visibleRows));
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            int row = i - first;
            if (row >= 0 && row < visibleRows) {
                slot.x = columnX;
                slot.y = y + PADDING + 1 + row * SLOT_SIZE;
            } else {
                slot.x = -10000;
                slot.y = -10000;
            }
        }
    }

    @Override
    public void drawBackgroundLayer(GuiGraphicsExtractor guiGraphics, Rect2i bounds, Point mouse) {
        if (!visible) {
            return;
        }

        guiGraphics.pose().pushMatrix();

        int xl = screenOrigin.getX() + this.x;
        int slotOriginY = screenOrigin.getY() + this.y;
        boolean showViewCell = showViewCellSlots();
        int rightEdge = xl + getSlotPanelWidth() - PADDING;
        if (scrolling()) {
            MyoSlotBlitter.scrollbarGutter(guiGraphics, rightEdge, slotOriginY, visibleRows * SLOT_SIZE);
            rightEdge += SCROLLBAR_GUTTER;
        }
        for (int i = 0; i < visibleRows; i++) {
            boolean borderTop = (i == 0);
            boolean borderBottom = (i == visibleRows - 1);

            int yOffset = slotOriginY + i * MyoSlotBlitter.SLOT;
            int xm = xl + (isAe2WtlibScreen ? MyoSlotBlitter.PADDING : MyoSlotBlitter.LEFT_PADDING);
            int xmg = xm + MyoSlotBlitter.SLOT;
            int xm2 = xmg;
            if (borderTop) {
                MyoSlotBlitter.topLeft(guiGraphics, xl, yOffset, isAe2WtlibScreen);
                MyoSlotBlitter.topMiddle(guiGraphics, xm, yOffset);
                if (showViewCell) {
                    MyoSlotBlitter.gapTop(guiGraphics, xmg, yOffset);
                    MyoSlotBlitter.topMiddle(guiGraphics, xm2, yOffset);
                }
                MyoSlotBlitter.topRight(guiGraphics, rightEdge, yOffset);
            }
            if (borderBottom) {
                int y = yOffset + MyoSlotBlitter.SLOT + MyoSlotBlitter.PADDING;
                MyoSlotBlitter.bottomLeft(guiGraphics, xl, y, isAe2WtlibScreen);
                MyoSlotBlitter.bottomMiddle(guiGraphics, xm, y);
                if (showViewCell) {
                    MyoSlotBlitter.gapBottom(guiGraphics, xmg, y);
                    MyoSlotBlitter.bottomMiddle(guiGraphics, xm2, y);
                }
                MyoSlotBlitter.bottomRight(guiGraphics, rightEdge, y);
            }
            int y = yOffset + MyoSlotBlitter.PADDING;
            MyoSlotBlitter.leftMiddle(guiGraphics, xl, y, isAe2WtlibScreen);
            MyoSlotBlitter.slot(guiGraphics, xm, y);
            if (showViewCell) {
                MyoSlotBlitter.gapMiddle(guiGraphics, xmg, y);
                MyoSlotBlitter.slot(guiGraphics, xm2, y);
            }
            MyoSlotBlitter.rightMiddle(guiGraphics, rightEdge, y);
        }

        if (scrolling()) {
            scrollbar.drawTrack(guiGraphics, screenOrigin);
        }

        guiGraphics.pose().popMatrix();
    }

    @Override
    public void drawForegroundLayer(GuiGraphicsExtractor guiGraphics, Rect2i bounds, Point mouse) {
        if (visible && scrolling()) {
            scrollbar.drawForegroundLayer(guiGraphics, bounds, mouse);
        }
    }

    @Override
    public void tick() {
        if (scrolling()) {
            scrollbar.tick();
        }
    }

    @Override
    public boolean onMouseDown(Point mousePos, int button) {
        if (!visible || (button != 0 && button != 1)) {
            return false;
        }

        if (mousePos.isIn(getBounds())) {
            if (scrolling() && mousePos.isIn(scrollbar.getBounds())) {
                return scrollbar.onMouseDown(mousePos, button);
            }
            if (isOverSlot(mousePos)) {
                return false;
            }
            return true;
        }

        return false;
    }

    @Override
    public boolean wantsAllMouseUpEvents() {
        return true;
    }

    @Override
    public boolean onMouseUp(Point mousePos, int button) {
        return scrollbar.onMouseUp(mousePos, button);
    }

    @Override
    public boolean onMouseDrag(Point mousePos, int button) {
        return scrolling() && scrollbar.onMouseDrag(mousePos, button);
    }

    @Override
    public boolean onMouseWheel(Point mousePos, double delta) {
        return visible && scrolling() && mousePos.isIn(getBounds()) && scrollbar.onMouseWheel(mousePos, delta);
    }

    private boolean isOverSlot(Point mousePos) {
        if (showViewCellSlots()) {
            for (Slot slot : viewCellSlots) {
                if (isMouseOverSlot(mousePos, slot))
                    return true;
            }
        }
        for (Slot slot : upgradeSlots) {
            if (isMouseOverSlot(mousePos, slot))
                return true;
        }
        return false;
    }

    private boolean isMouseOverSlot(Point mousePos, Slot slot) {
        return mousePos.getX() >= slot.x && mousePos.getX() < slot.x + 16 &&
                mousePos.getY() >= slot.y && mousePos.getY() < slot.y + 16;
    }

    @Override
    public void addExclusionZones(List<Rect2i> exclusionZones, Rect2i screenBounds) {
        if (visible) {
            exclusionZones.add(new Rect2i(
                    screenBounds.getX() + x,
                    screenBounds.getY() + y,
                    getPanelWidth(),
                    panelHeight()));
        }
    }

    public int getPanelWidth() {
        return getSlotPanelWidth() + (scrolling() ? SCROLLBAR_GUTTER : 0);
    }

    private int getSlotPanelWidth() {
        int leftPadding = isAe2WtlibScreen ? PADDING : MyoSlotBlitter.LEFT_PADDING;
        return leftPadding + (showViewCellSlots() ? (SLOT_SIZE * 2) : SLOT_SIZE) + PADDING;
    }

    private int panelHeight() {
        return 2 * PADDING + visibleRows * SLOT_SIZE;
    }

    private boolean scrolling() {
        return columnHeight() > visibleRows;
    }

    private void positionScrollbar() {
        scrollbar.setPosition(new Point(x + getSlotPanelWidth() - PADDING + 1, y + PADDING + 1));
    }

    private boolean showViewCellSlots() {
        return !viewCellSlots.isEmpty() && MyotusConfig.CLIENT.showViewCellSlots.get();
    }

    static class MyoSlotBlitter {
        private static final Blitter BACKGROUND = Blitter.texture("guis/extra_panels.png", 128, 128);
        private static final int PADDING = 5;
        private static final int LEFT_PADDING = 1;
        private static final int SLOT = 18;

        // Extend only the flat part of AE2's frame; leave its outer edge and terminal seam intact.
        static void scrollbarGutter(GuiGraphicsExtractor guiGraphics, int x, int y, int height) {
            BACKGROUND.src(17, 0, 1, PADDING).dest(x, y, SCROLLBAR_GUTTER, PADDING).blit(guiGraphics);
            BACKGROUND.src(17, PADDING, 1, 1).dest(x, y + PADDING, SCROLLBAR_GUTTER, height).blit(guiGraphics);
            BACKGROUND.src(17, 22, 1, PADDING).dest(x, y + PADDING + height, SCROLLBAR_GUTTER, PADDING).blit(guiGraphics);
        }

        static void topRight(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(17, 0, PADDING, PADDING).dest(x, y).blit(guiGraphics);
        }

        static void topMiddle(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(LEFT_PADDING, 0, SLOT, PADDING).dest(x, y).blit(guiGraphics);
        }

        static void topLeft(GuiGraphicsExtractor guiGraphics, int x, int y, boolean isAe2wtlib) {
            if (isAe2wtlib) {
                BACKGROUND.src(17, 0, PADDING, PADDING).copy().transform(TextureTransform.MIRROR_H).dest(x, y).blit(guiGraphics);
            } else {
                BACKGROUND.src(0, 0, 1, PADDING).dest(x, y).blit(guiGraphics);
            }
        }

        static void bottomRight(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(17, 22, PADDING, PADDING).dest(x, y).blit(guiGraphics);
        }

        static void bottomMiddle(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(LEFT_PADDING, 22, SLOT, PADDING).dest(x, y).blit(guiGraphics);
        }

        static void bottomLeft(GuiGraphicsExtractor guiGraphics, int x, int y, boolean isAe2wtlib) {
            if (isAe2wtlib) {
                BACKGROUND.src(17, 22, PADDING, PADDING).copy().transform(TextureTransform.MIRROR_H).dest(x, y).blit(guiGraphics);
            } else {
                BACKGROUND.src(0, 22, 1, PADDING).dest(x, y).blit(guiGraphics);
            }
        }

        static void rightMiddle(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(17, PADDING, PADDING, SLOT).dest(x, y).blit(guiGraphics);
        }

        static void leftMiddle(GuiGraphicsExtractor guiGraphics, int x, int y, boolean isAe2wtlib) {
            if (isAe2wtlib) {
                BACKGROUND.src(17, 6, PADDING, SLOT).copy().transform(TextureTransform.MIRROR_H).dest(x, y).blit(guiGraphics);
            } else {
                BACKGROUND.src(0, 5, 1, SLOT).dest(x, y).blit(guiGraphics);
            }
        }

        static void gapTop(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(17, 0, 1, PADDING).dest(x, y).blit(guiGraphics);
        }

        static void gapBottom(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(17, 22, 1, PADDING).dest(x, y).blit(guiGraphics);
        }

        static void gapMiddle(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(17, PADDING, 1, SLOT).dest(x, y).blit(guiGraphics);
        }

        static void slot(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(LEFT_PADDING, 5, SLOT, SLOT).dest(x, y).blit(guiGraphics);
        }

        static void equipmentSlot(GuiGraphicsExtractor guiGraphics, int x, int y) {
            BACKGROUND.src(0, 5, SLOT, SLOT).dest(x, y).blit(guiGraphics);
        }
    }
}
