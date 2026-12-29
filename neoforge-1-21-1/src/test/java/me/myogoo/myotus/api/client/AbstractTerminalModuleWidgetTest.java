package me.myogoo.myotus.api.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import appeng.client.Point;
import appeng.menu.SlotSemantic;
import appeng.menu.SlotSemantics;
import appeng.menu.me.common.MEStorageMenu;
import com.mojang.blaze3d.vertex.PoseStack;
import me.myogoo.myotus.client.TerminalModuleLayout;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AbstractTerminalModuleWidgetTest {
    @Test
    void blockedDragHighlightsToggleTogetherWithoutChangingTheLanding() {
        var widget = new Probe(40, 30, null, false, new AtomicLong());
        widget.layout(new Point(0, 20), new Rect2i(0, 0, 300, 150), bounds ->
                bounds.getX() + bounds.getWidth() <= 100 || bounds.getX() >= 150);
        widget.setSnapTargets(List.of(new Rect2i(100, 0, 50, 150)));
        assertTrue(widget.onMouseDown(new Point(2, 22), 0));
        assertTrue(widget.onMouseDrag(new Point(112, 22), 0));

        for (boolean enabled : new boolean[]{true, false}) {
            widget.setHandleHighlightEnabled(enabled);
            var graphics = mock(GuiGraphics.class);
            when(graphics.pose()).thenReturn(new PoseStack());
            widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
            var count = enabled ? times(1) : never();
            verify(graphics, count).fill(119, 22, 141, 23, 0xff55b6e8);
            verify(graphics, count).fill(110, 20, 150, 21, 0xccff5555);
            verify(graphics, count).fill(150, 20, 190, 50, 0x2663c5ff);
            verify(graphics, count).fill(150, 20, 190, 21, 0xaa63c5ff);
        }
        assertTrue(widget.onMouseUp(Point.ZERO, 0));
        assertEquals(150, widget.getBounds().getX());
    }

    @Test
    void snappedPanelKeepsItsLiftUntilReleaseThenSettlesWithoutMovingSlots() {
        var clock = new AtomicLong();
        var pose = new PoseStack();
        var graphics = mock(GuiGraphics.class);
        when(graphics.pose()).thenReturn(pose);
        var widget = new AbstractTerminalModuleWidget(40, 30, () -> true, clock::get, () -> true) {
            float renderedY;

            @Override
            protected void drawPanelBackground(GuiGraphics graphics) {
                renderedY = getY() + pose.last().pose().m31();
            }
        };
        widget.layout(Point.ZERO, new Rect2i(0, 0, 300, 200), bounds -> true);
        widget.setSnapTargets(List.of(new Rect2i(80, 100, 100, 50)));
        assertTrue(widget.onMouseDown(new Point(2, 2), 0));
        assertTrue(widget.onMouseDrag(new Point(102, 76), 0));
        clock.set(100_000_000L);
        widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
        assertEquals(69f, widget.renderedY);
        assertTrue(widget.onMouseUp(new Point(102, 76), 0));
        for (float expected : new float[]{69f, 69.5f, 70f}) {
            widget.updateBeforeRender();
            widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
            assertEquals(expected, widget.renderedY);
            assertEquals(70, widget.getBounds().getY());
            assertFalse(widget.isMoving());
            assertEquals(0f, pose.last().pose().m31());
            clock.addAndGet(60_000_000L);
        }
    }

    @Test
    void dragOnlyOffsetsRenderingAndRestoresThePose() {
        var clock = new AtomicLong();
        var pose = new PoseStack();
        var graphics = mock(GuiGraphics.class);
        when(graphics.pose()).thenReturn(pose);
        for (boolean animate : new boolean[]{true, false}) {
            var widget = new AbstractTerminalModuleWidget(40, 30, () -> animate, clock::get, () -> false) {
                float renderedX, renderedY;

                @Override
                protected void drawPanelBackground(GuiGraphics graphics) {
                    renderedX = pose.last().pose().m30();
                    renderedY = pose.last().pose().m31();
                }
            };
            clock.set(0);
            widget.layout(Point.ZERO, new Rect2i(0, 0, 300, 150), bounds -> bounds.getX() <= 60);
            assertTrue(widget.onMouseDown(new Point(2, 2), 0));
            widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
            assertEquals(-1f, widget.renderedY);
            assertEquals(0, widget.getBounds().getY());
            assertEquals(0f, pose.last().pose().m31());
            assertTrue(widget.onMouseDrag(new Point(102, 2), 0));
            clock.set(20_000_000L);
            widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
            assertEquals(100, widget.getBounds().getX());
            assertEquals(animate ? -0.625f : 0f, widget.renderedX);
            assertEquals(-1f, widget.renderedY);
            assertEquals(0f, pose.last().pose().m30());
            assertEquals(0f, pose.last().pose().m31());
            assertTrue(widget.onMouseUp(Point.ZERO, 0));
            widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
            assertEquals(animate ? -0.625f : 0f, widget.renderedX);
            assertEquals(0f, widget.renderedY);
            clock.set(40_000_000L);
            widget.render(graphics, Point.ZERO, 1, slot -> {}, slot -> {});
            assertEquals(0f, widget.renderedX);
        }
    }

    @Test
    void tenModulesFitOnBothSidesWithoutCoveringTheTerminalOrEachOther() {
        var viewport = new Rect2i(-382, -135, 960, 540);
        var terminal = new Rect2i(0, 0, 176, 269);
        var obstacles = List.of(new Rect2i(-18, 0, 18, 185), new Rect2i(173, 0, 65, 100));
        var panels = List.of(panel(28, 100), panel(112, 86), panel(104, 56), panel(122, 116),
                panel(122, 94), panel(134, 54), panel(112, 74), panel(134, 138), panel(134, 142), panel(122, 138));

        TerminalModuleLayout.layout(panels, viewport, terminal, 185, obstacles);

        var placed = new ArrayList<Rect2i>();
        for (var panel : panels) {
            var bounds = panel.getBounds();
            assertTrue(panel.isVisible(), "hidden panel " + placed.size());
            assertTrue(viewport.contains(bounds.getX(), bounds.getY()));
            assertTrue(viewport.contains(bounds.getX() + bounds.getWidth() - 1, bounds.getY() + bounds.getHeight() - 1));
            assertSeparated(bounds, terminal, 0);
            obstacles.forEach(obstacle -> assertSeparated(bounds, obstacle, 0));
            placed.forEach(other -> assertSeparated(bounds, other, 2));
            placed.add(bounds);
        }
        assertTrue(placed.stream().anyMatch(r -> r.getX() + r.getWidth() <= terminal.getX()));
        assertTrue(placed.stream().anyMatch(r -> r.getX() >= terminal.getX() + terminal.getWidth()));
    }

    @Test
    void crowdedColumnStaggersHeadersWhenTheOtherSideIsBlocked() {
        var panels = List.of(panel(70, 80), panel(70, 80), panel(70, 80));
        var viewport = new Rect2i(-100, 0, 330, 160);
        var terminal = new Rect2i(0, 0, 176, 160);
        TerminalModuleLayout.layout(panels, viewport, terminal, 80, List.of(new Rect2i(176, 0, 54, 100)));

        for (int i = 0; i < panels.size(); i++) {
            var panel = panels.get(i);
            assertTrue(panel.isVisible());
            assertEquals(-94, panel.getBounds().getX());
            assertEquals(i * 40, panel.getBounds().getY());
        }
    }

    @Test
    void smallGroupKeepsInventoryRowAndHonorsSavedPositionsAfterResize() {
        var terminal = new Rect2i(0, 0, 176, 269);
        var viewport = new Rect2i(-382, -135, 960, 540);
        var first = panel(40, 30);
        var store = mockPositionStore(null);
        var second = new Probe(60, 30, store, false, new AtomicLong());
        var panels = List.of(first, second);
        TerminalModuleLayout.layout(panels, viewport, terminal, 185, List.of());
        assertEquals(-126, first.getBounds().getX());
        assertEquals(-84, second.getBounds().getX());
        assertEquals(179, first.getBounds().getY());
        assertEquals(179, second.getBounds().getY());

        when(store.get()).thenReturn(Optional.of(new Point(220, 50)));
        TerminalModuleLayout.layout(panels, new Rect2i(-220, -50, 640, 360), terminal, 185, List.of());
        assertEquals(220, second.getBounds().getX());
        assertEquals(50, second.getBounds().getY());
        verify(store, never()).set(any());
    }

    private static Probe panel(int width, int height) {
        return new Probe(width, height, null, false, new AtomicLong());
    }

    private static void assertSeparated(Rect2i a, Rect2i b, int gap) {
        assertTrue(a.getX() + a.getWidth() + gap <= b.getX() || b.getX() + b.getWidth() + gap <= a.getX()
                || a.getY() + a.getHeight() + gap <= b.getY() || b.getY() + b.getHeight() + gap <= a.getY(),
                () -> "Expected gap of at least " + gap + " between " + a + " and " + b);
    }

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
        clock.set(16_000_000L);
        widget.updateBeforeRender();
        assertEquals(71, widget.getBounds().getX());
        assertTrue(widget.onMouseDown(new Point(73, 12), 0));
        assertFalse(widget.isDragging());
        clock.set(80_000_000L);
        widget.updateBeforeRender();
        assertEquals(85, widget.getBounds().getX());
        clock.set(144_000_000L);
        widget.updateBeforeRender();
        assertEquals(99, widget.getBounds().getX());
        assertTrue(widget.isMoving());
        zones.clear();
        widget.addExclusionZones(zones, new Rect2i(100, 0, 100, 100));
        assertEquals(90, zones.getFirst().getX());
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
        var store = mockPositionStore(null);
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
        verify(store, never()).set(any());
    }
    @Test
    void resizeToUnplaceableCancelsDragWithoutSaving() {
        var store = mockPositionStore(null);
        var widget = new Probe(40, 30, store, true, new AtomicLong());
        widget.layout(new Point(10, 10), new Rect2i(0, 0, 200, 100), bounds -> true);
        assertTrue(widget.onMouseDown(new Point(12, 12), 0));
        assertTrue(widget.onMouseDrag(new Point(82, 12), 0));
        widget.layout(Point.ZERO, new Rect2i(0, 0, 20, 20), bounds -> false);
        assertFalse(widget.isDragging());
        assertFalse(widget.isVisible());
        widget.onMouseUp(Point.ZERO, 0);
        verify(store, never()).set(any());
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
        var savedPosition = mockPositionStore(new Point(350, 80));
        var widget = new Probe(40, 30, savedPosition, false, new AtomicLong());

        widget.layout(Point.ZERO, new Rect2i(0, 0, 400, 120), bounds -> true);
        assertEquals(350, widget.getBounds().getX());
        widget.setSize(100, 80);
        widget.layout(Point.ZERO, new Rect2i(0, 0, 400, 120), bounds -> true);
        assertEquals(300, widget.getBounds().getX());
        widget.setPosition(new Point(100, 20));

        verify(savedPosition, never()).set(any());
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
        when(graphics.pose()).thenReturn(new PoseStack());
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
        assertEquals(130, widget.getBounds().getX());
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
                null, () -> false, System::nanoTime, () -> false) {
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

    @Test
    void explicitPositionStoreTakesPrecedenceOverCardDefault() {
        var cardStore = mockPositionStore(new Point(10, 20));
        var viewport = new Rect2i(0, 0, 300, 150);
        var widget = new Probe(40, 30, null, false, new AtomicLong());
        widget.bindDefaultPositionStore(cardStore);
        widget.layout(Point.ZERO, viewport, bounds -> true);
        assertEquals(10, widget.getBounds().getX());
        assertEquals(20, widget.getBounds().getY());

        var custom = new Probe(40, 30, mockPositionStore(new Point(60, 40)), false, new AtomicLong());
        custom.bindDefaultPositionStore(cardStore);
        custom.layout(Point.ZERO, viewport, bounds -> true);
        assertEquals(60, custom.getBounds().getX());
        assertEquals(40, custom.getBounds().getY());
    }

    private static TerminalModulePositionStore mockPositionStore(Point value) {
        var store = mock(TerminalModulePositionStore.class);
        when(store.get()).thenReturn(Optional.ofNullable(value));
        return store;
    }

    private static final class Probe extends AbstractTerminalModuleWidget {
        private final AtomicInteger updates = new AtomicInteger();
        private final AtomicInteger contentDowns = new AtomicInteger();
        private boolean initialized = true;

        private Probe(int width, int height, TerminalModulePositionStore savedPosition,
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
