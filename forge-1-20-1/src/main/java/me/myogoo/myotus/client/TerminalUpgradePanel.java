package me.myogoo.myotus.client;

import java.util.List;
import java.util.function.Consumer;

import appeng.client.gui.Icon;
import appeng.client.gui.widgets.Scrollbar;
import appeng.menu.slot.AppEngSlot;
import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.menu.MyoSlotSemantics;
import me.myogoo.myotus.menu.TerminalUpgradeHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.Slot;

import appeng.client.Point;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.ICompositeWidget;
import appeng.client.gui.style.Blitter;
import appeng.menu.me.common.MEStorageMenu;

/** AE2 owns the native View Cell column on 1.20.1. This panel only manages Myotus upgrades. */
public class TerminalUpgradePanel implements ICompositeWidget {

    public static final String WIDGET_ID = "myotus_terminal_upgrade_panel";

    private static final int SLOT_SIZE = 18;
    private static final int PADDING = 7;
    private static final int SLOT_COUNT = 5;
    private static final int SCROLLBAR_GUTTER = 5;
    private static final int TRACK_HEIGHT = SLOT_SIZE * SLOT_COUNT;
    private static final Blitter TRACK = Blitter.texture(
            Myotus.makeId("textures/gui/terminal_upgrade_scroll_track.png"), 7, TRACK_HEIGHT);

    private static final int PANEL_WIDTH = 2 * PADDING + SLOT_SIZE;
    private static final int PANEL_HEIGHT = PADDING + (SLOT_SIZE * SLOT_COUNT) + PADDING;
    private static final Blitter BACKGROUND = Blitter.texture("guis/extra_panels.png", 128, 128);

    // 패널 위치 (screen-relative 좌표, guiLeft/guiTop을 기준)
    private int x;
    private int y;

    // 스크린 원점 (window 좌표)
    private Point screenOrigin = Point.ZERO;

    // 가시성
    private boolean visible = false;
    private boolean slotsHidden = false;

    private final List<Slot> upgradeSlots;
    private final Scrollbar scrollbar = new Scrollbar(createScrollbarStyle());

    private static Scrollbar.Style createScrollbarStyle() {
        var texture = Myotus.makeId("textures/gui/terminal_upgrade_scroll_handle.png");
        var handle = Blitter.texture(texture, 7, 15).src(0, 0, 7, 15);
        return new Scrollbar.Style(7, 15, texture, handle, handle);
    }

    public TerminalUpgradePanel(MEStorageMenu menu, int terminalScreenWidth, boolean isAe2WtlibScreen) {
        this.upgradeSlots = menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT);
        scrollbar.setCaptureMouseWheel(false);
        scrollbar.setHeight(TRACK_HEIGHT - 2);
        scrollbar.setRange(0, Math.max(0, upgradeSlots.size() - SLOT_COUNT), 1);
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
        for (Slot slot : upgradeSlots) {
            slot.x = -10000;
            slot.y = -10000;
        }
        slotsHidden = true;
    }

    @Override
    public void setPosition(Point position) {
        if (x == position.getX() && y == position.getY()) return;
        x = position.getX();
        y = position.getY();
        positionScrollbar();
        // AE2 may finish positioning its own widgets after this panel's update.
        if (visible) positionUpgradeSlots();
    }

    @Override
    public void setSize(int width, int height) {
        // 크기는 고정
    }

    @Override
    public Rect2i getBounds() {
        return new Rect2i(x, y, getPanelWidth(), PANEL_HEIGHT);
    }

    @Override
    public void populateScreen(Consumer<AbstractWidget> addWidget, Rect2i bounds, AEBaseScreen<?> screen) {
        this.screenOrigin = Point.fromTopLeft(bounds);
        positionScrollbar();
    }

    @Override
    public void updateBeforeRender() {
        if (!visible) {
            hideSlots();
            return;
        }
        slotsHidden = false;
        scrollbar.setRange(0, Math.max(0, upgradeSlots.size() - SLOT_COUNT), 1);
        positionScrollbar();

        positionUpgradeSlots();
    }

    private void positionUpgradeSlots() {
        int firstVisibleSlot = scrollbar.getCurrentScroll();
        for (int i = 0; i < upgradeSlots.size(); i++) {
            Slot slot = upgradeSlots.get(i);
            int row = i - firstVisibleSlot;
            if (row >= 0 && row < SLOT_COUNT) {
                slot.x = x + PADDING + 1;
                slot.y = y + PADDING + 1 + row * SLOT_SIZE;
            } else {
                slot.x = -10000;
                slot.y = -10000;
            }
        }
    }

    @Override
    public void drawBackgroundLayer(GuiGraphics guiGraphics, Rect2i bounds, Point mouse) {
        if (!visible) {
            return;
        }

        // The Forge 1.20.1 extra_panels atlas has a 32x32 tile with a 7px border.
        int left = screenOrigin.getX() + x;
        int top = screenOrigin.getY() + y;
        for (int i = 0; i < SLOT_COUNT; i++) {
            int srcY = i == 0 ? 0 : PADDING;
            int height = SLOT_SIZE + (i == 0 || i == SLOT_COUNT - 1 ? PADDING : 0);
            if (scrolling()) {
                // Extend the flat strip before AE2's right border without stretching the slot or corners.
                int edge = PANEL_WIDTH - PADDING;
                BACKGROUND.src(0, srcY, edge, height).dest(left, top).blit(guiGraphics);
                BACKGROUND.src(edge, srcY, 1, height).dest(left + edge, top, SCROLLBAR_GUTTER, height).blit(guiGraphics);
                BACKGROUND.src(edge, srcY, PADDING, height).dest(left + edge + SCROLLBAR_GUTTER, top).blit(guiGraphics);
            } else {
                BACKGROUND.src(0, srcY, PANEL_WIDTH, height).dest(left, top).blit(guiGraphics);
            }
            top += height;
        }

        if (scrolling()) {
            Rect2i track = scrollbar.getBounds();
            TRACK.dest(screenOrigin.getX() + track.getX(), screenOrigin.getY() + track.getY() - 1,
                    track.getWidth(), track.getHeight() + 2).blit(guiGraphics);
        }
    }

    @Override
    public void drawForegroundLayer(GuiGraphics guiGraphics, Rect2i bounds, Point mouse) {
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
                    PANEL_HEIGHT));
        }
    }

    public int getPanelWidth() {
        return PANEL_WIDTH + (scrolling() ? SCROLLBAR_GUTTER : 0);
    }

    private boolean scrolling() {
        return upgradeSlots.size() > SLOT_COUNT;
    }

    private void positionScrollbar() {
        scrollbar.setPosition(new Point(x + PANEL_WIDTH - PADDING + 1, y + PADDING + 1));
    }
}
