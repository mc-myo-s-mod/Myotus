package me.myogoo.myotus.client;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import appeng.client.Point;
import appeng.menu.SlotSemantics;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.menu.MyoSlotSemantics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.Slot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TerminalUpgradePanelTest {
    private static List<Slot> slots(int count) {
        return IntStream.range(0, count).mapToObj(i -> mock(Slot.class)).toList();
    }

    @Test
    void scrollbarAppearsOnlyWhenUpgradeSlotsExceedFive() {
        MEStorageMenu menu = mock(MEStorageMenu.class);
        Point panelMouse = new Point(202, 20);
        List<Slot> fiveUpgrades = slots(5);
        when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(fiveUpgrades);
        TerminalUpgradePanel fiveSlotPanel = new TerminalUpgradePanel(menu, 200, false);
        fiveSlotPanel.setVisible(true);
        fiveSlotPanel.updateBeforeRender();
        assertEquals(32, fiveSlotPanel.getPanelWidth());
        assertFalse(fiveSlotPanel.onMouseWheel(panelMouse, -1));
        for (int i = 0; i < fiveUpgrades.size(); i++) {
            assertEquals(208, fiveUpgrades.get(i).x);
            assertEquals(8 + i * 18, fiveUpgrades.get(i).y);
        }

        List<Slot> sixUpgrades = slots(6);
        when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(sixUpgrades);
        TerminalUpgradePanel sixSlotPanel = new TerminalUpgradePanel(menu, 200, false);
        sixSlotPanel.setVisible(true);
        sixSlotPanel.updateBeforeRender();
        assertEquals(37, sixSlotPanel.getPanelWidth());
        assertTrue(sixSlotPanel.onMouseWheel(panelMouse, -1));
        sixSlotPanel.updateBeforeRender();
        assertEquals(-10000, sixUpgrades.get(0).x);
        assertEquals(8, sixUpgrades.get(1).y);
        assertEquals(80, sixUpgrades.get(5).y);
    }

    @Test
    void scrollsFiveUpgradeRowsWithoutMovingViewCellsOrExposingHiddenSlots() {
        MEStorageMenu menu = mock(MEStorageMenu.class);
        List<Slot> upgrades = slots(27);
        List<Slot> viewCells = slots(5);
        for (int i = 0; i < viewCells.size(); i++) {
            viewCells.get(i).x = 166;
            viewCells.get(i).y = 8 + i * 18;
        }
        when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(upgrades);
        when(menu.getSlots(SlotSemantics.VIEW_CELL)).thenReturn(viewCells);

        TerminalUpgradePanel panel = new TerminalUpgradePanel(menu, 200, false);
        assertNativeViewCells(viewCells);
        Point panelMouse = new Point(202, 20);
        panel.setVisible(true);
        panel.updateBeforeRender();
        assertNativeViewCells(viewCells);
        assertEquals(37, panel.getPanelWidth());
        assertEquals(8, upgrades.get(0).y);
        assertEquals(80, upgrades.get(4).y);
        assertEquals(-10000, upgrades.get(5).x);

        assertFalse(panel.onMouseWheel(Point.ZERO, -1));
        assertTrue(panel.onMouseWheel(panelMouse, -1));
        panel.updateBeforeRender();
        assertEquals(-10000, upgrades.get(0).x);
        assertEquals(8, upgrades.get(1).y);
        assertEquals(80, upgrades.get(5).y);
        assertNativeViewCells(viewCells);

        for (int i = 0; i < 30; i++) {
            panel.onMouseWheel(panelMouse, -1);
        }
        panel.updateBeforeRender();
        assertEquals(-10000, upgrades.get(21).x);
        assertEquals(8, upgrades.get(22).y);
        assertEquals(80, upgrades.get(26).y);

        for (int i = 0; i < 30; i++) {
            panel.onMouseWheel(panelMouse, 1);
        }
        panel.updateBeforeRender();
        assertEquals(8, upgrades.get(0).y);
        assertEquals(-10000, upgrades.get(5).x);

        panel.setVisible(false);
        assertFalse(panel.onMouseWheel(panelMouse, 1));
        assertEquals(-10000, upgrades.get(0).x);
        assertNativeViewCells(viewCells);
        verify(menu, never()).getSlots(SlotSemantics.VIEW_CELL);
    }

    private static void assertNativeViewCells(List<Slot> viewCells) {
        for (int i = 0; i < viewCells.size(); i++) {
            assertEquals(166, viewCells.get(i).x);
            assertEquals(8 + i * 18, viewCells.get(i).y);
        }
    }

    @Test
    void exclusionBoundsMatchDrawnPanelForWiredAndWirelessTerminals() {
        MEStorageMenu menu = mock(MEStorageMenu.class);
        for (boolean wireless : List.of(false, true)) {
            for (int slotCount : new int[] {5, 6}) {
                List<Slot> upgrades = slots(slotCount);
                when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(upgrades);
                TerminalUpgradePanel panel = new TerminalUpgradePanel(menu, 200, wireless);
                panel.setVisible(true);
                panel.updateBeforeRender();
                // AEBaseScreen positions the panel after its widgets have already updated.
                panel.setPosition(new Point(230, 15));

                int expectedWidth = slotCount > 5 ? 37 : 32;
                assertEquals(expectedWidth, panel.getBounds().getWidth());
                assertEquals(238, upgrades.get(0).x);
                assertEquals(23, upgrades.get(0).y);
                assertFalse(panel.onMouseDown(new Point(230 + expectedWidth + 1, 16), 0));

                List<Rect2i> zones = new ArrayList<>();
                panel.addExclusionZones(zones, new Rect2i(100, 50, 200, 220));
                assertEquals(1, zones.size());
                assertEquals(330, zones.get(0).getX());
                assertEquals(65, zones.get(0).getY());
                assertEquals(expectedWidth, zones.get(0).getWidth());
                assertEquals(104, zones.get(0).getHeight());
                panel.setVisible(false);
                zones.clear();
                panel.addExclusionZones(zones, new Rect2i(100, 50, 200, 220));
                assertTrue(zones.isEmpty());
                assertFalse(panel.onMouseDown(new Point(231, 16), 0));
            }
        }
    }
}
