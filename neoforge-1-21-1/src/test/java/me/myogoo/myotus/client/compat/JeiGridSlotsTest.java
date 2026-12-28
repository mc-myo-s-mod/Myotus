package me.myogoo.myotus.client.compat;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import mezz.jei.common.util.ImmutableRect2i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JeiGridSlotsTest {
    @Test
    void paddingIsExclusiveAndOverlappingObstaclesDoNotDoubleCount() {
        var grid = new ImmutableRect2i(10, 20, 54, 18);
        assertEquals(3, JeiGridSlots.count(grid, Set.of(
                new ImmutableRect2i(0, 20, 8, 18), new ImmutableRect2i(66, 20, 22, 20),
                new ImmutableRect2i(15, 21, 0, 20), new ImmutableRect2i(12, 16, 20, 2))));
        assertEquals(1, JeiGridSlots.count(grid, Set.of(
                new ImmutableRect2i(0, 20, 9, 18), new ImmutableRect2i(27, 21, 2, 2),
                new ImmutableRect2i(20, 18, 11, 15))));
    }

    @Test
    void partialFinalCellsHaveFullHitboxesAndOversizedGridsFallBack() {
        var area = new ImmutableRect2i(-20, -20, 19, 19);
        assertEquals(3, JeiGridSlots.count(area, Set.of(new ImmutableRect2i(17, 17, 1, 1))));
        assertEquals(0, JeiGridSlots.count(new ImmutableRect2i(1, 2, 0, 4), Set.of()));
        assertEquals(-1, JeiGridSlots.count(new ImmutableRect2i(0, 0, 1801, 18), Set.of()));
    }

    @Test
    void matchesJeiSlotBySlotWithOffsetGridsTabsAndEmptyMachineWidgets() {
        Random random = new Random(455);
        for (int n = 0; n < 500; n++) {
            var grid = new ImmutableRect2i(random.nextInt(240) - 60, random.nextInt(90) - 30,
                    random.nextInt(290), random.nextInt(360));
            Set<ImmutableRect2i> areas = new HashSet<>();
            for (int i = 0; i < n % 45; i++) {
                areas.add(new ImmutableRect2i(random.nextInt(480) - 80, random.nextInt(420) - 50,
                        random.nextInt(120), random.nextInt(95)));
            }
            int expected = 0;
            for (int y = grid.getY(); y < grid.getY() + grid.getHeight(); y += 18) {
                for (int x = grid.getX(); x < grid.getX() + grid.getWidth(); x += 18) {
                    var slot = new ImmutableRect2i(x, y, 18, 18).expandBy(2);
                    if (areas.stream().noneMatch(slot::intersects)) expected++;
                }
            }
            assertEquals(expected, JeiGridSlots.count(grid, areas), "grid " + grid);
        }
    }
}
