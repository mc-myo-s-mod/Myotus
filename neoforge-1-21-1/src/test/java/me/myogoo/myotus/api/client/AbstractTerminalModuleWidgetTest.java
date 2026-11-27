package me.myogoo.myotus.api.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import appeng.client.Point;
import appeng.menu.SlotSemantic;
import appeng.menu.SlotSemantics;
import appeng.menu.me.common.MEStorageMenu;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AbstractTerminalModuleWidgetTest {
    @Test
    void blockedDropGlidesAndSettlesAtNearestEdgeWithFrozenExclusion() {
        var clock = new AtomicLong();
        var widget = new Probe(40, 30, null, true, clock);
        var obstacle = new Rect2i(60, 0, 40, 100);
        var viewport = new Rect2i(-100, 0, 300, 100);
        widget.layout(new Point(-10, 10), viewport, bounds -> bounds.getX() + bounds.getWidth() <= 60
                || bounds.getX() >= 100);
        widget.setSnapTargets(List.of(obstacle));
        widget.onMouseDown(new Point(-8, 12), 0);
        widget.onMouseDrag(new Point(72, 12), 0);
        assertEquals(70, widget.getBounds().getX());
        assertFalse(widget.isMoving());
        widget.layout(Point.ZERO, viewport, bounds -> bounds.getX() + bounds.getWidth() <= 60
                || bounds.getX() >= 100);
        assertEquals(70, widget.getBounds().getX());
        widget.onMouseUp(Point.ZERO, 0);
        assertTrue(widget.isMoving());
        List<Rect2i> zones = new ArrayList<>();
        widget.addExclusionZones(zones, new Rect2i(100, 0, 100, 100));
        assertEquals(90, zones.getFirst().getX());
        clock.set(80_000_000L);
        widget.updateBeforeRender();
        assertEquals(96, widget.getBounds().getX());
        clock.set(160_000_000L);
        widget.updateBeforeRender();
        assertEquals(100, widget.getBounds().getX());
    }

    @Test
    void shiftBypassKeepsRawPosition() {
        var widget = new AbstractTerminalModuleWidget(40, 30, () -> false, System::nanoTime, () -> true) {
            @Override protected boolean isSnapBypassed() { return true; }
        };
        widget.setSnapTargets(List.of(new Rect2i(100, 0, 40, 30)));
        widget.onMouseDown(new Point(2, 2), 0);
        widget.onMouseDrag(new Point(59, 2), 0);
        assertEquals(57, widget.getBounds().getX());
    }

    @Test
    void blockedDropReturnsToLastValidPositionWithoutSavingUnchangedPosition() {
        var clock = new AtomicLong();
        var store = mockConfigValue(List.of());
        var widget = new Probe(40, 30, store, true, clock);
        widget.layout(new Point(10, 10), new Rect2i(0, 0, 200, 100), bounds -> bounds.getX() == 10);
        widget.onMouseDown(new Point(12, 12), 0);
        widget.onMouseDrag(new Point(102, 12), 0);
        assertEquals(100, widget.getBounds().getX());
        widget.onMouseUp(Point.ZERO, 0);
        assertTrue(widget.isMoving());
        clock.set(160_000_000L);
        widget.updateBeforeRender();
        assertEquals(10, widget.getBounds().getX());
        verify(store, never()).save();
    }
    @Test
    void resizeToUnplaceableCancelsDragWithoutSaving() {
        var store = mockConfigValue(List.of());
        var widget = new Probe(40, 30, store, true, new AtomicLong());
        widget.layout(new Point(10, 10), new Rect2i(0, 0, 200, 100), bounds -> true);
        assertTrue(widget.onMouseDown(new Point(12, 12), 0));
        assertTrue(widget.onMouseDrag(new Point(82, 12), 0));
        widget.layout(Point.ZERO, new Rect2i(0, 0, 20, 20), bounds -> false);
        assertFalse(widget.isDragging());
        assertFalse(widget.isVisible());
        widget.onMouseUp(Point.ZERO, 0);
        verify(store, never()).set(org.mockito.ArgumentMatchers.anyList());
        verify(store, never()).save();
    }

    @Test
    void layoutDuringDragFallsBackToValidDefaultWhenPreviousPositionIsBlocked() {
        var clock = new AtomicLong();
        var widget = new Probe(40, 30, null, true, clock);
        var viewport = new Rect2i(0, 0, 200, 100);
        widget.layout(new Point(10, 10), viewport, bounds -> true);
        assertTrue(widget.onMouseDown(new Point(12, 12), 0));
        assertTrue(widget.onMouseDrag(new Point(82, 12), 0));
        widget.layout(Point.ZERO, viewport, bounds -> bounds.getX() == 0 && bounds.getY() == 0);
        assertTrue(widget.isDragging());
        assertTrue(widget.isVisible());
        assertEquals(80, widget.getBounds().getX());
        widget.onMouseUp(Point.ZERO, 0);
        assertTrue(widget.isMoving());
        clock.set(160_000_000L);
        widget.updateBeforeRender();
        assertEquals(0, widget.getBounds().getX());
        assertEquals(0, widget.getBounds().getY());
    }

    @Test
    void constructionDoesNotDispatchSubclassHooksAndDragHandleSkipsContentInput() {
        var widget = new Probe(40, 30, null, false, new AtomicLong());

        assertEquals(0, widget.updates.get());
        assertThrows(IllegalArgumentException.class, () -> widget.setSize(0, 30));
        assertThrows(IllegalArgumentException.class, () -> new Probe(40, -1, null, false, new AtomicLong()));
        widget.setPosition(new Point(10, 20));
        assertEquals(1, widget.updates.get());

        assertTrue(widget.onMouseDown(new Point(20, 35), 0));
        assertEquals(1, widget.contentDowns.get());
        assertTrue(widget.onMouseDown(new Point(20, 25), 0));
        assertEquals(1, widget.contentDowns.get());
    }

    @Test
    void hiddenAndMovingWidgetsDoNotDispatchContentInput() {
        var hidden = new Probe(40, 30, null, true, new AtomicLong());
        hidden.layout(Point.ZERO, new Rect2i(0, 0, 10, 10), bounds -> false);
        assertFalse(hidden.isVisible());
        assertFalse(hidden.onMouseDown(Point.ZERO, 0));
        var widget = new Probe(40, 30, null, true, new AtomicLong());
        widget.layout(Point.ZERO, new Rect2i(0, 0, 300, 100), bounds -> bounds.getX() < 50);
        assertTrue(widget.onMouseDown(new Point(2, 2), 0));
        assertTrue(widget.onMouseDrag(new Point(100, 2), 0));
        assertEquals(98, widget.getBounds().getX());
        widget.onMouseUp(Point.ZERO, 0);
        assertTrue(widget.isMoving());
        assertTrue(widget.onMouseDown(new Point(100, 2), 0));
        assertFalse(widget.onMouseWheel(new Point(100, 2), 1));
        assertEquals(0, widget.contentDowns.get());
    }

    @Test
    void layoutMovementAndResizeDoNotPersistTemporaryPositions() {
        var savedPosition = mockConfigValue(List.of(350, 80));
        var widget = new Probe(40, 30, savedPosition, false, new AtomicLong());

        widget.layout(Point.ZERO, new Rect2i(0, 0, 400, 120), bounds -> true);
        assertEquals(350, widget.getBounds().getX());
        widget.setSize(100, 80);
        widget.layout(Point.ZERO, new Rect2i(0, 0, 400, 120), bounds -> true);
        assertEquals(300, widget.getBounds().getX());
        widget.setPosition(new Point(100, 20));

        verify(savedPosition, never()).set(org.mockito.ArgumentMatchers.anyList());
        verify(savedPosition, never()).save();
    }

    @Test
    void exclusionBoundsStayAtDragStartThroughMovementAnimation() {
        var clock = new AtomicLong();
        var widget = new Probe(40, 30, null, true, clock);
        widget.layout(new Point(-1, 20), new Rect2i(-20, 0, 300, 100), bounds -> bounds.getX() < 50);
        widget.onMouseDown(new Point(4, 22), 0);
        widget.onMouseDrag(new Point(100, 22), 0);
        assertEquals(95, widget.getBounds().getX());
        widget.onMouseUp(Point.ZERO, 0);
        assertTrue(widget.isMoving());
        List<Rect2i> zones = new ArrayList<>();
        widget.addExclusionZones(zones, new Rect2i(100, 50, 200, 100));
        assertEquals(99, zones.get(0).getX());
        clock.set(160_000_000L);
        widget.updateBeforeRender();
        assertEquals(-1, widget.getBounds().getX());
    }

    @Test
    void slotlessWidgetDoesNotClaimNativeSlots() {
        var widget = new Probe(40, 30, null, false, new AtomicLong());
        assertFalse(widget.ownsSlot(mock(Slot.class)));
    }

    @Test
    void blockedDragShowsNearestLandingAndSettlesAfterRelease() {
        var clock = new AtomicLong();
        var widget = new Probe(40, 30, null, true, clock);
        Rect2i obstacle = new Rect2i(100, 0, 50, 100);
        widget.layout(new Point(0, 20), new Rect2i(0, 0, 300, 150), bounds ->
                !(bounds.getX() < 150 && bounds.getX() + bounds.getWidth() > 100
                        && bounds.getY() < 100 && bounds.getY() + bounds.getHeight() > 0));
        widget.setSnapTargets(List.of(obstacle));
        widget.onMouseDown(new Point(2, 22), 0);
        widget.onMouseDrag(new Point(112, 22), 0);
        assertEquals(110, widget.getBounds().getX());
        GuiGraphics graphics = mock(GuiGraphics.class);
        widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
        verify(graphics).fill(150, 20, 190, 50, 0x2663c5ff);
        widget.layout(Point.ZERO, new Rect2i(0, 0, 300, 150), bounds ->
                !(bounds.getX() < 150 && bounds.getX() + bounds.getWidth() > 100
                        && bounds.getY() < 100 && bounds.getY() + bounds.getHeight() > 0));
        assertEquals(110, widget.getBounds().getX());
        widget.onMouseUp(Point.ZERO, 0);
        assertTrue(widget.isMoving());
        clock.set(80_000_000L);
        widget.updateBeforeRender();
        assertEquals(145, widget.getBounds().getX());
        clock.set(160_000_000L);
        widget.updateBeforeRender();
        assertEquals(150, widget.getBounds().getX());
    }


    @Test
    void slotWidgetManagesSlotOwnershipVisibilityAndClickPassThrough() {
        SlotSemantic semantic = SlotSemantics.register("myotus_test_abstract_slot_widget", false);
        Slot activeSlot = new Slot(new net.minecraft.world.SimpleContainer(1), 0, 0, 0);
        Slot inactiveSlot = mock(Slot.class);
        when(inactiveSlot.isActive()).thenReturn(false);
        MEStorageMenu menu = mock(MEStorageMenu.class);
        when(menu.getSlots(semantic)).thenReturn(List.of(activeSlot, inactiveSlot));

        var widget = new AbstractSlotTerminalModuleWidget(menu, semantic, 40, 40,
                (TerminalModulePositionStore) null, () -> false, System::nanoTime, () -> false) {
            @Override
            protected void updateSlotPositions() {
                getSlots().get(0).x = getX() + 6;
                getSlots().get(0).y = getY() + 10;
                getSlots().get(1).x = getX() + 6;
                getSlots().get(1).y = getY() + 28;
            }
        };

        assertTrue(widget.ownsSlot(activeSlot));
        assertTrue(widget.ownsSlot(inactiveSlot));
        assertFalse(widget.ownsSlot(mock(Slot.class)));

        widget.layout(new Point(10, 20), new Rect2i(0, 0, 200, 200), bounds -> true);
        assertEquals(16, activeSlot.x);
        assertEquals(30, activeSlot.y);
        assertEquals(-10000, inactiveSlot.x);
        assertEquals(-10000, inactiveSlot.y);

        assertFalse(widget.onMouseDown(new Point(20, 35), 0), "Active slot area must pass clicks through");
        assertTrue(widget.onMouseDown(new Point(38, 35), 0), "Non-slot background must be consumed");

        widget.layout(Point.ZERO, new Rect2i(0, 0, 10, 10), bounds -> false);
        assertFalse(widget.isVisible());
        assertEquals(-10000, activeSlot.x);
        assertEquals(-10000, activeSlot.y);
    }

    @SuppressWarnings("unchecked")
    private static ModConfigSpec.ConfigValue<List<Integer>> mockConfigValue(List<Integer> value) {
        var configValue = mock(ModConfigSpec.ConfigValue.class);
        when(configValue.get()).thenReturn(value);
        return configValue;
    }

    private static final class Probe extends AbstractTerminalModuleWidget {
        private final AtomicInteger updates = new AtomicInteger();
        private final AtomicInteger contentDowns = new AtomicInteger();
        private boolean initialized = true;

        private Probe(int width, int height, ModConfigSpec.ConfigValue<List<Integer>> savedPosition,
                boolean animate, AtomicLong clock) {
            super(width, height, savedPosition, () -> animate, clock::get, () -> false);
        }

        @Override
        protected void updateContent() {
            assertTrue(initialized, "subclass hooks must not run during base construction");
            updates.incrementAndGet();
        }

        @Override
        protected int dragHandleHeight() {
            return 10;
        }

        @Override
        protected boolean onContentMouseDown(Point mouse, int button) {
            contentDowns.incrementAndGet();
            return true;
        }

        @Override
        protected boolean onContentMouseDrag(Point mouse, int button) {
            return true;
        }

        @Override
        protected boolean onContentMouseWheel(Point mouse, double delta) {
            return true;
        }
    }
}
