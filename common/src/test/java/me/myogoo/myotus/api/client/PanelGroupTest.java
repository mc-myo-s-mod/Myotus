package me.myogoo.myotus.api.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import me.myogoo.myotus.api.client.PanelMovement.Pos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PanelGroupTest {
    private static final PanelRect VIEWPORT = new PanelRect(0, 0, 300, 220);
    private static final PanelRect HOST = new PanelRect(100, 60, 100, 100);
    private static final String KEY = "test/machine:menu";

    private final PanelGroup<Probe> group = new PanelGroup<>();
    private final Map<String, Pos> saved = new HashMap<>();
    private final AtomicLong clock = new AtomicLong();
    private final PanelState.Positions positions = new PanelState.Positions() {
        @Override
        public Pos read(String key) {
            return saved.get(key);
        }

        @Override
        public void write(String key, Pos offset) {
            if (offset == null) saved.remove(key);
            else saved.put(key, offset);
        }
    };

    @Test
    void handleHighlightIsLocalAndIndependentOfDragging() {
        Probe custom = attach("custom", at(10, 10));
        Probe standard = attach("standard", at(180, 10));
        layout();
        assertTrue(custom.movement.shouldHighlightHandle(true));
        assertFalse(custom.movement.shouldHighlightHandle(false));
        custom.setHandleHighlightEnabled(false);
        assertFalse(custom.movement.shouldHighlightHandle(true));
        assertTrue(standard.movement.shouldHighlightHandle(true));
        assertTrue(group.mouseDown(16, 12, 0));
        assertTrue(group.mouseDrag(30, 25, 0, false));
        assertTrue(custom.isDragging());
        assertFalse(custom.movement.shouldHighlightHandle(false));
        custom.setHandleHighlightEnabled(true);
        assertTrue(custom.movement.shouldHighlightHandle(false));
        assertTrue(group.mouseUp(30, 25, 0));
        assertFalse(custom.movement.shouldHighlightHandle(false));
    }

    @Test
    void overlapSelectsFrontPanelAndClickRaisesPanelForTheNextHit() {
        Probe lower = attach("lower", at(10, 10));
        Probe upper = attach("upper", at(30, 10));
        layout();
        assertSame(upper, group.at(35, 24));
        assertTrue(group.mouseScroll(35, 24, 0.5, -1));
        assertEquals(List.of("wheel:0.5:-1.0"), upper.events);
        assertTrue(lower.events.isEmpty());

        click(15, 24);
        assertTrue(lower.isFocused());
        assertFalse(upper.isFocused());
        assertEquals(List.of(upper, lower), group.layers());
        assertSame(lower, group.at(35, 24));
        click(35, 24);
        assertEquals(List.of("down:1", "up:1", "down:1", "up:1"), lower.events);

        assertFalse(group.mouseDown(250, 200, 1));
        assertFalse(lower.isFocused());
        assertFalse(group.mouseScroll(250, 200, 0, -1));
    }

    @Test
    void onlyPanelOriginatedGesturesAreCapturedAcrossHostSlots() {
        Probe panel = attach("panel", at(10, 10));
        layout();
        assertFalse(group.mouseDown(140, 100, 0));
        assertFalse(group.mouseDrag(16, 24, 0, false));
        assertFalse(group.mouseUp(16, 24, 0));

        assertTrue(group.mouseDown(16, 24, 1));
        assertTrue(group.blocks(140, 100));
        assertTrue(group.mouseDrag(140, 100, 1, false));
        assertFalse(group.mouseDrag(140, 100, 0, false));
        assertTrue(group.mouseUp(140, 100, 1));
        assertFalse(group.blocks(140, 100));
        assertEquals(List.of("down:1", "drag:1", "up:1"), panel.events);
    }

    @Test
    void keyboardRepeatsAndReleaseStayWithOriginalOwnerAfterFocusChanges() {
        Probe first = attach("first", at(8, 12));
        Probe second = attach("second", at(54, 12));
        layout();
        click(12, 24);
        assertTrue(group.keyPressed(65, 0, 2));
        assertTrue(group.charTyped('한', 0));
        click(60, 24);
        assertTrue(group.keyPressed(65, 0, 2));
        assertTrue(group.keyReleased(65, 0, 2));
        assertTrue(group.charTyped(0x1F408, 0));
        assertFalse(group.keyPressed(256, 0, 0));
        assertFalse(group.keyReleased(256, 0, 0));
        assertEquals(List.of("down:1", "up:1", "key:65", "char:54620", "key:65", "release:65"), first.events);
        assertEquals(List.of("down:1", "up:1", "char:128008", "key:256"), second.events);
    }

    @Test
    void removalCancelsCallbacksButConsumesPairedInputUntilRelease() {
        Probe removed = attach("old", at(8, 12));
        Probe next = attach("next", at(54, 12));
        layout();
        assertTrue(group.mouseDown(10, 24, 1));
        assertTrue(group.keyPressed(65, 0, 0));
        assertTrue(group.remove("old"));
        assertTrue(group.mouseDown(60, 24, 0));
        assertTrue(group.mouseUp(60, 24, 0));
        assertTrue(group.keyPressed(65, 0, 0));
        assertTrue(group.keyReleased(65, 0, 0));
        assertTrue(group.mouseDrag(150, 100, 1, false));
        assertTrue(group.mouseUp(150, 100, 1));
        assertFalse(group.mouseUp(150, 100, 1));
        assertFalse(group.keyReleased(65, 0, 0));
        assertEquals(List.of("down:1", "key:65", "removed"), removed.events);
        assertEquals(List.of("down:0", "up:0"), next.events);
        assertNull(group.get("old"));
        assertFalse(removed.isVisible());
        assertFalse(removed.isFocused());
    }

    @Test
    void snapPreviewAndEndAnimationKeepExclusionStableAndUpdateLayout() {
        Probe panel = attach("panel", fixed());
        panel.setPositionKey("test", "machine:menu");
        layout();
        PanelRect start = panel.bounds();
        assertEquals(new PanelRect(58, 60, 40, 36), start);

        assertTrue(group.mouseDown(60, 62, 0));
        assertTrue(group.mouseDrag(57, 62, 0, false));
        layout();
        assertEquals(new PanelRect(60, 60, 40, 36), panel.bounds());
        assertEquals(panel.bounds(), panel.contentBounds);
        assertEquals(start, panel.movement.exclusion());
        assertTrue(group.mouseDrag(84, 62, 0, true));
        layout();
        assertEquals(new Pos(60, 60), panel.movement.dropPreviewPosition);
        assertEquals(new PanelRect(82, 60, 40, 36), panel.contentBounds);
        assertEquals(start, panel.movement.exclusion());
        assertTrue(saved.isEmpty());

        assertTrue(group.mouseUp(84, 62, 0));
        assertEquals(new Pos(-40, 0), saved.get(KEY));
        assertTrue(panel.isMoving());
        clock.set(80_000_000);
        layout();
        assertEquals(new PanelRect(71, 60, 40, 36), panel.contentBounds);
        assertEquals(start, panel.movement.exclusion());
        clock.set(160_000_000);
        layout();
        assertFalse(panel.isMoving());
        assertEquals(new PanelRect(60, 60, 40, 36), panel.bounds());
        assertEquals(panel.bounds(), panel.contentBounds);
        assertEquals(panel.bounds(), panel.movement.exclusion());
    }

    @Test
    void savedOffsetIsRelativeToCurrentHostAndResetSelectsAutomaticPlacement() {
        saved.put(KEY, new Pos(-44, 9));
        Probe panel = attach("panel", fixed());
        panel.setPositionKey("test", "machine:menu");
        layout();
        assertEquals(new PanelRect(56, 69, 40, 36), panel.bounds());
        group.layout(VIEWPORT, HOST.at(130, 73), List.of());
        assertEquals(new PanelRect(86, 82, 40, 36), panel.bounds());
        assertEquals(new Pos(-44, 9), saved.get(KEY));
        panel.resetPosition();
        group.layout(VIEWPORT, HOST.at(130, 73), List.of());
        assertEquals(new PanelRect(88, 73, 40, 36), panel.bounds());
        assertFalse(saved.containsKey(KEY));
    }

    @Test
    void restoreAcceptsExactFitEvenIfAutomaticMarginsWouldForceCollapse() {
        saved.put(KEY, new Pos(-40, 30));
        Probe panel = attach("panel", fixed());
        panel.setPositionKey("test", "machine:menu");
        var viewport = new PanelRect(0, 0, 200, 120);
        var host = new PanelRect(40, 0, 120, 120);
        assertTrue(fixed().place(new PanelPlacement.Context(viewport, host, List.of())).isEmpty());
        group.layout(viewport, host, List.of());
        assertTrue(panel.isVisible());
        assertFalse(panel.isCollapsed());
        assertEquals(new PanelRect(0, 30, 40, 36), panel.bounds());
    }

    @Test
    void resizeFallbackAndCollapseKeepSavedPositionForWhenItFitsAgain() {
        saved.put(KEY, new Pos(-40, 0));
        Probe panel = attach("panel", fixed());
        panel.setPositionKey("test", "machine:menu");
        layout();
        assertEquals(new PanelRect(60, 60, 40, 36), panel.bounds());

        group.layout(new PanelRect(70, 50, 180, 150), HOST, List.of());
        assertEquals(new PanelRect(202, 60, 40, 36), panel.bounds());
        assertEquals(new Pos(-40, 0), saved.get(KEY));
        group.layout(new PanelRect(70, 50, 160, 128), HOST, List.of());
        assertTrue(panel.isVisible());
        assertTrue(panel.isCollapsed());
        assertEquals(23, panel.bounds().width());
        assertEquals(14, panel.bounds().height());
        assertEquals(new Pos(-40, 0), saved.get(KEY));

        layout();
        assertFalse(panel.isCollapsed());
        assertEquals(new PanelRect(60, 60, 40, 36), panel.bounds());
        panel.setCollapsed(true);
        layout();
        assertTrue(panel.isCollapsed());
        assertTrue(group.mouseDown(panel.bounds().x() + 1, panel.bounds().y() + 1, 0));
        assertTrue(group.mouseUp(250, 180, 0));
        layout();
        assertFalse(panel.isCollapsed());
        assertEquals(new Pos(-40, 0), saved.get(KEY));
    }

    @Test
    void extremeSavedCoordinatesDoNotOverflowOrOverwriteStoredOffset() {
        Pos invalid = new Pos(Integer.MAX_VALUE - HOST.x(), Integer.MIN_VALUE);
        saved.put(KEY, invalid);
        Probe panel = attach("panel", fixed());
        panel.setPositionKey("test", "machine:menu");
        layout();
        assertEquals(new PanelRect(58, 60, 40, 36), panel.bounds());
        assertEquals(invalid, saved.get(KEY));
    }

    @Test
    void resizingDuringHeaderDragDoesNotSynthesizeAContentRelease() {
        Probe panel = attach("panel", fixed());
        layout();
        assertTrue(group.mouseDown(60, 62, 0));
        group.mouseDrag(29, 40, 0, true);
        panel.setPlacement(PanelPlacement.fixed(45, 40));
        layout();
        assertFalse(panel.isDragging());
        assertTrue(group.mouseDrag(40, 41, 0, true));
        assertTrue(group.mouseUp(40, 41, 0));
        assertTrue(panel.events.isEmpty());
        assertTrue(saved.isEmpty());
    }

    @Test
    void onlyOptedInOverlaysCanRestoreAndInteractAboveHostSlots() {
        saved.put(KEY, new Pos(9, 5));
        Probe panel = attach("panel", fixed());
        panel.setPositionKey("test", "machine:menu");
        layout();
        assertNull(group.at(111, 80));
        panel.setAllowOverlap(true);
        layout();
        assertEquals(new PanelRect(109, 65, 40, 36), panel.bounds());
        assertSame(panel, group.at(111, 80));
        panel.setAllowOverlap(false);
        layout();
        assertNull(group.at(111, 80));
        assertEquals(new Pos(9, 5), saved.get(KEY));
    }

    @Test
    void snapCommitsImmediatelyAndRegrabbingCancelsTheVisualReturn() {
        Probe panel = attach("panel", fixed());
        panel.setPositionKey("test", "machine:menu");
        layout();
        assertTrue(group.mouseDown(60, 62, 0));
        assertTrue(group.mouseDrag(6, 5, 0, false));
        clock.set(10_000_000L);
        float followY = panel.movement.motion.offsetY(clock.get());
        assertTrue(followY > 0);
        assertTrue(group.mouseUp(6, 5, 0));
        layout();
        assertEquals(new Pos(-100, -60), saved.get(KEY));
        assertEquals(panel.bounds(), panel.movement.exclusion());
        assertFalse(panel.isMoving());
        assertTrue(panel.movement.animateFrame());
        assertEquals(followY, panel.movement.motion.offsetY(clock.get()));
        assertEquals(1f, panel.movement.motion.remainingLift(clock.get()));

        assertTrue(group.mouseDown(2, 2, 0));
        assertFalse(panel.movement.motion.isSettling());
        assertTrue(group.mouseDrag(6, 5, 0, true));
        assertTrue(group.mouseUp(6, 5, 0));
        assertFalse(panel.movement.animateFrame());
        assertEquals(new Pos(-96, -57), saved.get(KEY));
    }

    @Test
    void disabledAnimationStillSnapsButDoesNotSettle() {
        var panel = new Probe(fixed(), new PanelMovement(40, 36, () -> false, clock::get, () -> true), positions);
        group.attach("panel", panel);
        layout();
        assertTrue(group.mouseDown(60, 62, 0));
        assertTrue(group.mouseDrag(6, 5, 0, false));
        assertTrue(group.mouseUp(6, 5, 0));
        assertEquals(new PanelRect(0, 0, 40, 36), panel.bounds());
        assertFalse(panel.movement.motion.isSettling());
    }

    @Test
    void snapsToTheViewportAndPeersButShiftAllowsPixelPlacement() {
        Probe panel = attach("first", fixed());
        attach("second", at(35, 170));
        layout();
        group.mouseDown(60, 62, 0);
        group.mouseDrag(6, 5, 0, false);
        assertEquals(new PanelRect(0, 0, 40, 36), panel.bounds());
        group.mouseDrag(6, 5, 0, true);
        assertEquals(new PanelRect(4, 3, 40, 36), panel.bounds());
        group.mouseDrag(81, 171, 0, false);
        assertEquals(new PanelRect(75, 170, 40, 36), panel.bounds());
        group.mouseUp(81, 171, 0);
    }

    @Test
    void losingFocusCanDismissTheClickedPanelWithoutLeakingTheRestOfTheGesture() {
        Probe first = attach("first", at(8, 12));
        Probe popup = attach("popup", at(54, 12));
        layout();
        click(12, 24);
        first.onBlur = () -> group.remove("popup");
        assertTrue(group.mouseDown(60, 24, 0));
        assertTrue(group.mouseDrag(111, 80, 0, false));
        assertTrue(group.mouseUp(111, 80, 0));
        assertFalse(group.mouseUp(111, 80, 0));
        assertEquals(List.of("removed"), popup.events);
        assertFalse(group.keyPressed(65, 0, 0));
    }

    @Test
    void releaseLayoutCallbackCanResetThePositionWithoutTheDragOverwritingIt() {
        var panel = new Probe(fixed(), new PanelMovement(40, 36, () -> false, clock::get, () -> false), positions);
        panel.setPositionKey("test", "machine:menu");
        group.attach("panel", panel);
        layout();
        group.mouseDown(60, 62, 0);
        group.mouseDrag(84, 62, 0, true);
        assertEquals(new Pos(60, 60), panel.movement.dropPreviewPosition);
        panel.onNextLayout = panel::resetPosition;
        assertTrue(group.mouseUp(84, 62, 0));
        layout();
        assertTrue(saved.isEmpty());
        assertEquals(new PanelRect(58, 60, 40, 36), panel.bounds());
    }

    private static PanelPlacement fixed() {
        return PanelPlacement.fixed(40, 36);
    }

    private static PanelPlacement at(int x, int y) {
        return context -> Optional.of(new PanelRect(x, y, 40, 36));
    }

    private Probe attach(String id, PanelPlacement placement) {
        var panel = new Probe(placement, new PanelMovement(40, 36, () -> true, clock::get, () -> true), positions);
        group.attach(id, panel);
        return panel;
    }

    private void layout() {
        group.layout(VIEWPORT, HOST, List.of());
    }

    private void click(int x, int y) {
        assertTrue(group.mouseDown(x, y, 1));
        assertTrue(group.mouseUp(x, y, 1));
    }

    private static final class Probe extends PanelState {
        final List<String> events = new ArrayList<>();
        PanelRect contentBounds;
        Runnable onBlur;
        Runnable onNextLayout;

        Probe(PanelPlacement placement, PanelMovement movement, Positions positions) {
            super(placement, movement, positions);
        }

        @Override protected void focusChanged(boolean focused) {
            if (!focused && onBlur != null) onBlur.run();
        }
        @Override protected void onLayout() {
            contentBounds = bounds();
            var callback = onNextLayout;
            onNextLayout = null;
            if (callback != null) callback.run();
        }
        @Override protected void onRemoved() { events.add("removed"); }
        @Override protected void mouseDown(double x, double y, int button) { events.add("down:" + button); }
        @Override protected void mouseDrag(double x, double y, int button) { events.add("drag:" + button); }
        @Override protected void mouseUp(double x, double y, int button) { events.add("up:" + button); }
        @Override protected void mouseScroll(double x, double y, double h, double v) {
            events.add("wheel:" + h + ":" + v);
        }
        @Override protected boolean keyPressed(int key, int scan, int mods) {
            events.add("key:" + key);
            return key == 65;
        }
        @Override protected boolean keyReleased(int key, int scan, int mods) {
            events.add("release:" + key);
            return true;
        }
        @Override protected boolean charTyped(int codePoint, int mods) {
            events.add("char:" + codePoint);
            return true;
        }
    }
}
