package me.myogoo.myotus.client;

import com.electronwill.nightconfig.core.CommentedConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import appeng.client.Point;
import appeng.menu.SlotSemantics;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.config.MyotusClientConfig;
import me.myogoo.myotus.menu.MyoSlotSemantics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.inventory.Slot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TerminalUpgradePanelTest {
    @Test
    void scrollbarAppearsOnlyWhenUpgradeSlotsExceedFive() {
        var spec = MyotusClientConfig.CLIENT.get();
        boolean configWasLoaded = spec.isLoaded();
        if (!configWasLoaded) {
            spec.setConfig(CommentedConfig.inMemory());
        }
        boolean originalShowViewCells = MyotusClientConfig.CLIENT.showViewCellSlots.get();
        try {
            MEStorageMenu menu = mock(MEStorageMenu.class);
            List<Slot> viewCells = IntStream.range(0, 5).mapToObj(i -> mock(Slot.class)).toList();
            when(menu.getSlots(SlotSemantics.VIEW_CELL)).thenReturn(viewCells);
            Point panelMouse = new Point(202, 20);

            for (boolean showViewCells : List.of(true, false)) {
                MyotusClientConfig.CLIENT.showViewCellSlots.set(showViewCells);

                List<Slot> fiveUpgrades = IntStream.range(0, 5).mapToObj(i -> mock(Slot.class)).toList();
                when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(fiveUpgrades);
                TerminalUpgradePanel fiveSlotPanel = new TerminalUpgradePanel(menu, 200, false);
                fiveSlotPanel.setVisible(true);
                fiveSlotPanel.updateBeforeRender();
                assertEquals(showViewCells ? 42 : 24, fiveSlotPanel.getPanelWidth());
                assertFalse(fiveSlotPanel.onMouseWheel(panelMouse, -1));
                for (int i = 0; i < fiveUpgrades.size(); i++) {
                    assertEquals(showViewCells ? 219 : 201, fiveUpgrades.get(i).x);
                    assertEquals(6 + i * 18, fiveUpgrades.get(i).y);
                }

                List<Slot> sixUpgrades = IntStream.range(0, 6).mapToObj(i -> mock(Slot.class)).toList();
                when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(sixUpgrades);
                TerminalUpgradePanel sixSlotPanel = new TerminalUpgradePanel(menu, 200, false);
                sixSlotPanel.setVisible(true);
                sixSlotPanel.updateBeforeRender();
                assertEquals(showViewCells ? 47 : 29, sixSlotPanel.getPanelWidth());
                assertTrue(sixSlotPanel.onMouseWheel(panelMouse, -1));
                sixSlotPanel.updateBeforeRender();
                assertEquals(-10000, sixUpgrades.get(0).x);
                assertEquals(6, sixUpgrades.get(1).y);
                assertEquals(78, sixUpgrades.get(5).y);
            }
        } finally {
            MyotusClientConfig.CLIENT.showViewCellSlots.set(originalShowViewCells);
            if (!configWasLoaded) {
                spec.setConfig(null);
            }
        }
    }

    @Test
    void scrollsFiveUpgradeRowsWithoutMovingViewCellsOrExposingHiddenSlots() {
        var spec = MyotusClientConfig.CLIENT.get();
        boolean configWasLoaded = spec.isLoaded();
        if (!configWasLoaded) {
            spec.setConfig(CommentedConfig.inMemory());
        }
        boolean originalShowViewCells = MyotusClientConfig.CLIENT.showViewCellSlots.get();
        MyotusClientConfig.CLIENT.showViewCellSlots.set(true);
        try {
            MEStorageMenu menu = mock(MEStorageMenu.class);
            List<Slot> upgrades = IntStream.range(0, 27).mapToObj(i -> mock(Slot.class)).toList();
            List<Slot> viewCells = IntStream.range(0, 5).mapToObj(i -> mock(Slot.class)).toList();
            when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(upgrades);
            when(menu.getSlots(SlotSemantics.VIEW_CELL)).thenReturn(viewCells);

            TerminalUpgradePanel panel = new TerminalUpgradePanel(menu, 200, false);
            Point panelMouse = new Point(202, 20);
            panel.setVisible(true);
            panel.updateBeforeRender();
            assertEquals(47, panel.getPanelWidth());
            assertEquals(201, viewCells.get(0).x);
            assertEquals(6, upgrades.get(0).y);
            assertEquals(78, upgrades.get(4).y);
            assertEquals(-10000, upgrades.get(5).x);

            assertFalse(panel.onMouseWheel(Point.ZERO, -1));
            assertTrue(panel.onMouseWheel(panelMouse, -1));
            panel.updateBeforeRender();
            assertEquals(-10000, upgrades.get(0).x);
            assertEquals(6, upgrades.get(1).y);
            assertEquals(78, upgrades.get(5).y);
            assertEquals(6, viewCells.get(0).y);

            for (int i = 0; i < 30; i++) {
                panel.onMouseWheel(panelMouse, -1);
            }
            panel.updateBeforeRender();
            assertEquals(-10000, upgrades.get(21).x);
            assertEquals(6, upgrades.get(22).y);
            assertEquals(78, upgrades.get(26).y);

            for (int i = 0; i < 30; i++) {
                panel.onMouseWheel(panelMouse, 1);
            }
            panel.updateBeforeRender();
            assertEquals(6, upgrades.get(0).y);
            assertEquals(-10000, upgrades.get(5).x);

            panel.setVisible(false);
            assertFalse(panel.onMouseWheel(panelMouse, 1));
            assertEquals(-10000, upgrades.get(0).x);
        } finally {
            MyotusClientConfig.CLIENT.showViewCellSlots.set(originalShowViewCells);
            if (!configWasLoaded) {
                spec.setConfig(null);
            }
        }
    }

    @Test
    void exclusionBoundsMatchDrawnPanelForWiredAndWirelessTerminals() {
        var spec = MyotusClientConfig.CLIENT.get();
        boolean configWasLoaded = spec.isLoaded();
        if (!configWasLoaded) {
            spec.setConfig(CommentedConfig.inMemory());
        }
        boolean originalShowViewCells = MyotusClientConfig.CLIENT.showViewCellSlots.get();
        try {
            MEStorageMenu menu = mock(MEStorageMenu.class);
            when(menu.getSlots(SlotSemantics.VIEW_CELL))
                    .thenReturn(IntStream.range(0, 5).mapToObj(i -> mock(Slot.class)).toList());
            for (boolean wireless : List.of(false, true)) {
                for (boolean showViewCells : List.of(false, true)) {
                    MyotusClientConfig.CLIENT.showViewCellSlots.set(showViewCells);
                    for (int slotCount : new int[] {5, 6}) {
                        List<Slot> upgrades = IntStream.range(0, slotCount)
                                .mapToObj(i -> mock(Slot.class)).toList();
                        when(menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)).thenReturn(upgrades);
                        TerminalUpgradePanel panel = new TerminalUpgradePanel(menu, 200, wireless);
                        panel.setPosition(new Point(230, 15));
                        panel.setVisible(true);
                        panel.updateBeforeRender();

                        int expectedWidth = (showViewCells ? 42 : 24) + (wireless ? 4 : 0)
                                + (slotCount > 5 ? 5 : 0);
                        assertEquals(expectedWidth, panel.getBounds().getWidth());
                        assertEquals(230 + (wireless ? 5 : 1) + (showViewCells ? 18 : 0),
                                upgrades.get(0).x);
                        assertEquals(21, upgrades.get(0).y);
                        assertFalse(panel.onMouseDown(new Point(230 + expectedWidth + 1, 16), 0));

                        List<Rect2i> zones = new ArrayList<>();
                        panel.addExclusionZones(zones, new Rect2i(100, 50, 200, 220));
                        assertEquals(1, zones.size());
                        assertEquals(330, zones.get(0).getX());
                        assertEquals(65, zones.get(0).getY());
                        assertEquals(expectedWidth, zones.get(0).getWidth());
                        assertEquals(100, zones.get(0).getHeight());
                        panel.setVisible(false);
                        zones.clear();
                        panel.addExclusionZones(zones, new Rect2i(100, 50, 200, 220));
                        assertTrue(zones.isEmpty());
                    }
                }
            }
        } finally {
            MyotusClientConfig.CLIENT.showViewCellSlots.set(originalShowViewCells);
            if (!configWasLoaded) {
                spec.setConfig(null);
            }
        }
    }
}
