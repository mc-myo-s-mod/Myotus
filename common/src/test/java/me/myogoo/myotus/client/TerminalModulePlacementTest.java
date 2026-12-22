package me.myogoo.myotus.client;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerminalModulePlacementTest {
    private record Rect(int x, int y, int width, int height) {}
    private record Position(int index, int x, int y) {}

    private static final TerminalModulePlacement<Rect> PLACEMENT = new TerminalModulePlacement<>(
            Rect::x, Rect::y, Rect::width, Rect::height);
    private static final Rect TERMINAL = new Rect(0, 0, 176, 160);

    @Test
    void exactFitUsesLeftRowAndClampsToViewport() {
        var positions = new ArrayList<Position>();
        PLACEMENT.layout(List.of(new Rect(0, 0, 40, 30), new Rect(0, 0, 30, 20)),
                new Rect(-110, 0, 400, 120), TERMINAL, 180, List.of(new Rect(-36, 0, 36, 60)),
                (index, x, y) -> positions.add(new Position(index, x, y)));

        assertEquals(List.of(new Position(0, -110, 90), new Position(1, -68, 90)), positions);
    }

    @Test
    void fillsTheLeftColumnBeforeTheRightInRegistrationOrder() {
        var positions = new ArrayList<Position>();
        var panel = new Rect(0, 0, 70, 60);
        PLACEMENT.layout(List.of(panel, panel, panel), new Rect(-94, 0, 344, 160), TERMINAL, 80, List.of(),
                (index, x, y) -> positions.add(new Position(index, x, y)));

        assertEquals(List.of(new Position(0, -94, 0), new Position(1, -94, 62), new Position(2, 178, 0)), positions);
    }

    @Test
    void staggersHeadersWhenTheOnlyColumnOverflows() {
        var positions = new ArrayList<Position>();
        var panel = new Rect(0, 0, 70, 80);
        PLACEMENT.layout(List.of(panel, panel, panel), new Rect(-94, 0, 344, 160), TERMINAL, 80,
                List.of(new Rect(176, 0, 54, 100)), (index, x, y) -> positions.add(new Position(index, x, y)));

        assertEquals(List.of(new Position(0, -94, 0), new Position(1, -94, 40), new Position(2, -94, 80)), positions);
    }

    @Test
    void blocksIntersectionsButAllowsTouchingEdgesAndEmptyObstacles() {
        var obstacles = List.of(new Rect(-50, 0, 30, 50), new Rect(-10, 0, 0, 50));
        assertTrue(PLACEMENT.canPlace(new Rect(-20, 0, 20, 10), TERMINAL, obstacles));
        assertFalse(PLACEMENT.canPlace(new Rect(-21, 0, 20, 10), TERMINAL, obstacles));
        assertFalse(PLACEMENT.canPlace(new Rect(-19, 0, 20, 10), TERMINAL, obstacles));
    }
}
