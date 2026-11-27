package me.myogoo.myotus.menu;

import appeng.util.inv.AppEngInternalInventory;
import me.myogoo.myotus.api.terminal.TerminalModuleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.mockito.MockedStatic;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

class TerminalModuleContainerTest {
    private MockedStatic<TerminalUpgradeHelper> upgradeHelper;

    @BeforeEach
    void mockUpgradeCard() {
        upgradeHelper = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS);
        upgradeHelper.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
    }

    @AfterEach
    void closeUpgradeHelper() {
        upgradeHelper.close();
    }

    @Test
    void persistsReloadsAndCleansEmptyCard() {
        Item card = Items.APPLE;
        AppEngInternalInventory upgrades = new AppEngInternalInventory(null, 1);
        ItemStack stack = new ItemStack(card);
        upgrades.setItemDirect(0, stack);
        TerminalModuleContainer first = manager(upgrades, false).getOrCreate(card, 2);
        first.setItem(0, new ItemStack(Items.DIAMOND, 3));
        TerminalModuleContainer reloaded = manager(upgrades, false).getOrCreate(card, 2);
        assertEquals(3, reloaded.getItem(0).getCount());
        reloaded.removeItem(0, 1);
        assertEquals(2, manager(upgrades, false).getOrCreate(card, 2).getItem(0).getCount());
        reloaded.clearContent();
        assertFalse(stack.hasTag());
    }

    @Test
    void unbindAndReplaceKeepEachCardsOwnItems() {
        Item card = Items.APPLE;
        AppEngInternalInventory upgrades = new AppEngInternalInventory(null, 1);
        ItemStack first = new ItemStack(card);
        upgrades.setItemDirect(0, first);
        TerminalModuleContainerManager manager = manager(upgrades, false);
        TerminalModuleContainer container = manager.getOrCreate(card, 1);
        container.setItem(0, new ItemStack(Items.DIAMOND));
        upgrades.setItemDirect(0, ItemStack.EMPTY);
        manager.syncWithInventory();
        assertTrue(container.isEmpty());
        assertTrue(TerminalModuleContainerCodec.hasStoredItems(first));
        ItemStack second = new ItemStack(card);
        upgrades.setItemDirect(0, second);
        manager.syncWithInventory();
        assertTrue(container.isEmpty());
        container.setItem(0, new ItemStack(Items.EMERALD));
        upgrades.setItemDirect(0, first);
        manager.syncWithInventory();
        assertTrue(container.getItem(0).is(Items.DIAMOND));
        upgrades.setItemDirect(0, second);
        manager.syncWithInventory();
        assertTrue(container.getItem(0).is(Items.EMERALD));
    }

    @Test
    void viewersShareChangesAndListenersCanUnregister() throws Exception {
        Item card = Items.APPLE;
        AppEngInternalInventory upgrades = new AppEngInternalInventory(null, 1);
        upgrades.setItemDirect(0, new ItemStack(card));
        TerminalModuleContainerManager manager = manager(upgrades, false);
        TerminalModuleContainer a = manager.getOrCreate(card, 1);
        TerminalModuleContainer b = manager.getOrCreate(card, 1);
        AtomicInteger calls = new AtomicInteger();
        AutoCloseable handle = b.addChangeListener(calls::incrementAndGet);
        long revision = b.getRevision();
        a.setItem(0, new ItemStack(Items.DIAMOND));
        assertSame(a, b);
        assertTrue(b.getItem(0).is(Items.DIAMOND));
        assertEquals(revision + 1, b.getRevision());
        assertEquals(1, calls.get());
        handle.close();
        a.clearContent();
        assertEquals(1, calls.get());
    }

    @Test
    void rejectsNestedStorageAndSizeMismatch() {
        Item card = Items.APPLE;
        AppEngInternalInventory upgrades = new AppEngInternalInventory(null, 1);
        upgrades.setItemDirect(0, new ItemStack(card));
        TerminalModuleContainerManager manager = manager(upgrades, false);
        TerminalModuleContainer container = manager.getOrCreate(card, 1);
        ItemStack nested = new ItemStack(card);
        assertTrue(container.canPlaceItem(0, nested));
        var items = net.minecraft.core.NonNullList.withSize(1, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.DIAMOND));
        TerminalModuleContainerCodec.write(nested, items);
        assertFalse(container.canPlaceItem(0, nested));
        assertTrue(container.canPlaceItem(0, new ItemStack(Items.SHULKER_BOX)));
        assertThrows(IllegalArgumentException.class, () -> manager.getOrCreate(card, 2));
        assertThrows(IllegalArgumentException.class, () -> manager.getOrCreate(card, 0));
    }

    @Test
    void clientEditsNotifyWithoutWritingCard() throws Exception {
        Item card = Items.APPLE;
        AppEngInternalInventory upgrades = new AppEngInternalInventory(null, 1);
        ItemStack stack = new ItemStack(card);
        upgrades.setItemDirect(0, stack);
        TerminalModuleContainer container = manager(upgrades, true).getOrCreate(card, 1);
        AtomicInteger calls = new AtomicInteger();
        container.addChangeListener(calls::incrementAndGet);
        long revision = container.getRevision();
        container.setItem(0, new ItemStack(Items.DIAMOND));
        assertFalse(stack.hasTag());
        assertFalse(container.isCardBound());
        assertEquals(revision + 1, container.getRevision());
        assertEquals(1, calls.get());
    }

    private static TerminalModuleContainerManager manager(AppEngInternalInventory upgrades, boolean client) {
        return new TerminalModuleContainerManager(() -> upgrades, () -> {}, () -> client, upgrades::size);
    }
}
