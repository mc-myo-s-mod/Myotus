package me.myogoo.myotus.api.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PanelPlacementTest {
    @Test
    void halfOpenEdgesAllowSnappingWithoutOverlap() {
        var rect = new PanelRect(10, 20, 30, 40);
        assertTrue(rect.contains(10, 20));
        assertFalse(rect.contains(40, 59));
        assertFalse(rect.contains(39, 60));
        assertFalse(rect.intersects(new PanelRect(40, 20, 10, 10)));
        assertFalse(rect.intersects(new PanelRect(12, 22, 0, 10)));
        assertTrue(rect.intersects(new PanelRect(39, 59, 3, 3)));
        assertEquals(new PanelRect(8, 18, 34, 44), rect.padded(2));
        assertEquals(new PanelRect(12, 22, 26, 36), rect.padded(-2));
        assertEquals(new PanelRect(7, 8, 30, 40), rect.at(7, 8));
        assertThrows(IllegalArgumentException.class, () -> new PanelRect(0, 0, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new PanelRect(Integer.MAX_VALUE, 0, 2, 1));
    }

    @Test
    void fitUsesImmutableObstaclesAndNoAutomaticGaps() {
        var obstacles = new ArrayList<>(List.of(new PanelRect(15, 0, 5, 10)));
        var context = new PanelPlacement.Context(new PanelRect(0, 0, 100, 100),
                new PanelRect(30, 10, 40, 80), obstacles);
        obstacles.clear();
        assertTrue(context.fits(new PanelRect(0, 10, 30, 30)));
        assertFalse(context.fits(new PanelRect(20, 10, 11, 30)));
        assertFalse(context.fits(new PanelRect(14, 2, 4, 4)));
        assertFalse(context.fits(new PanelRect(-1, 20, 4, 4)));
        assertFalse(context.fits(new PanelRect(0, 0, 0, 0)));
        assertThrows(UnsupportedOperationException.class, () -> context.obstacles().clear());
    }

    @Test
    void openSpacesCoverEveryValidSubrectangleEvenWithOverlappingObstacles() {
        var context = new PanelPlacement.Context(new PanelRect(0, 0, 10, 9), new PanelRect(4, 2, 2, 5),
                List.of(new PanelRect(3, 4, 4, 2), new PanelRect(2, 3, 2, 2),
                        new PanelRect(-3, 0, 4, 5), new PanelRect(7, 2, 0, 5)));
        var free = context.freeSpaces(0, 0, 0);
        assertTrue(free.stream().allMatch(context::fits));
        for (int x = 0; x < 10; x++) {
            for (int y = 0; y < 9; y++) {
                for (int width = 1; width <= 10 - x; width++) {
                    for (int height = 1; height <= 9 - y; height++) {
                        var rect = new PanelRect(x, y, width, height);
                        assertEquals(context.fits(rect), free.stream().anyMatch(space -> space.contains(rect)),
                                rect::toString);
                    }
                }
            }
        }
    }

    @Test
    void greedyScoresReverseTerminalStyleGridAndBreaksTiesLeftThenRight() {
        var strategy = PanelPlacement.greedy(4, 5, 2, space -> {
            int columns = Math.min(9, (space.width() - 43) / 18);
            int rows = Math.min(8, (space.height() - 27) / 18);
            return columns >= 3 && rows >= 3
                    ? Optional.of(new PanelPlacement.Fit(43 + columns * 18, 27 + rows * 18, columns * rows))
                    : Optional.empty();
        });
        var equal = new PanelPlacement.Context(new PanelRect(0, 0, 440, 220),
                new PanelRect(132, 34, 176, 150), List.of());
        assertEquals(new PanelRect(12, 34, 115, 171), strategy.place(equal).orElseThrow());

        var moreRoomRight = new PanelPlacement.Context(new PanelRect(0, 0, 500, 220),
                equal.host(), List.of());
        assertEquals(new PanelRect(313, 34, 169, 171), strategy.place(moreRoomRight).orElseThrow());

        var occupiedLeft = new PanelPlacement.Context(equal.viewport(), equal.host(),
                List.of(new PanelRect(0, 0, 120, 220)));
        assertEquals(new PanelRect(313, 34, 115, 171), strategy.place(occupiedLeft).orElseThrow());
    }

    @Test
    void fixedFallsBackToTopThenBottomAndCanFail() {
        var strategy = PanelPlacement.fixed(60, 40);
        var context = new PanelPlacement.Context(new PanelRect(0, 0, 250, 300),
                new PanelRect(5, 110, 240, 80), List.of());
        assertEquals(new PanelRect(5, 68, 60, 40), strategy.place(context).orElseThrow());
        var blockedTop = new PanelPlacement.Context(context.viewport(), context.host(),
                List.of(new PanelRect(0, 0, 250, 109)));
        assertEquals(new PanelRect(5, 192, 60, 40), strategy.place(blockedTop).orElseThrow());
        assertTrue(PanelPlacement.fixed(248, 290).place(context).isEmpty());
    }

    @Test
    void equalScoreOnSameSideChoosesNearestAlignment() {
        var context = new PanelPlacement.Context(new PanelRect(0, 0, 200, 200),
                new PanelRect(70, 120, 60, 40), List.of(new PanelRect(0, 80, 70, 20)));
        assertEquals(new PanelRect(18, 120, 50, 40), PanelPlacement.fixed(50, 40).place(context).orElseThrow());
    }

    @Test
    void insufficientAreaAndOverlargeProposalsAreTreatedAsNoFit() {
        var context = new PanelPlacement.Context(new PanelRect(0, 0, 12, 34),
                new PanelRect(1, 1, 10, 32), List.of());
        assertTrue(context.freeSpaces(6, 0, 0).isEmpty());
        assertTrue(PanelPlacement.fixed(6, 6).place(context).isEmpty());
        assertTrue(PanelPlacement.greedy(0, 0, 0, ignored -> Optional.of(new PanelPlacement.Fit(40, 40, 1)))
                .place(context).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> PanelPlacement.greedy(-1, 0, 0, space -> Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> new PanelPlacement.Fit(1, 0, 10));
    }
}
