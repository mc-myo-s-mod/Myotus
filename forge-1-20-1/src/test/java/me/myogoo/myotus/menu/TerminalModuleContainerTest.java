package me.myogoo.myotus.menu;

import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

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
    void validatesCapacityBeforeBindingAndPreservesTheLastEncodableSlot() {
        var manager = manager(new AppEngInternalInventory(null, 1), false);
        assertThrows(IllegalArgumentException.class, () -> manager.getOrCreate(Items.APPLE, 257));
        assertEquals(256, manager.getOrCreate(Items.APPLE, 256).getContainerSize());

        var card = new ItemStack(Items.APPLE);
        var slots = net.minecraft.core.NonNullList.withSize(256, ItemStack.EMPTY);
        slots.set(255, new ItemStack(Items.DIAMOND));
        TerminalModuleContainerCodec.write(card, slots);
        TerminalModuleContainerCodec.write(card, net.minecraft.core.NonNullList.withSize(1, ItemStack.EMPTY));
        TerminalModuleContainerCodec.read(card, slots);
        assertTrue(slots.get(255).is(Items.DIAMOND));
        assertTrue(slots.get(0).isEmpty());
    }

    @Test
    void smallerPanelEditsPreserveHiddenSlotsUntilTheLargerLayoutReturns() {
        var card = new ItemStack(Items.APPLE);
        var original = net.minecraft.core.NonNullList.withSize(4, ItemStack.EMPTY);
        original.set(0, new ItemStack(Items.STICK));
        original.set(3, new ItemStack(Items.DIAMOND, 7));
        TerminalModuleContainerCodec.write(card, original);

        var smaller = net.minecraft.core.NonNullList.withSize(2, ItemStack.EMPTY);
        TerminalModuleContainerCodec.read(card, smaller);
        assertTrue(smaller.get(0).is(Items.STICK));
        smaller.set(1, new ItemStack(Items.APPLE, 2));
        TerminalModuleContainerCodec.write(card, smaller);
        TerminalModuleContainerCodec.read(card, original);
        assertEquals(2, original.get(1).getCount());
        assertTrue(original.get(2).isEmpty());
        assertTrue(original.get(3).is(Items.DIAMOND));
        assertEquals(7, original.get(3).getCount());

        smaller.clear();
        TerminalModuleContainerCodec.write(card, smaller);
        assertTrue(TerminalModuleContainerCodec.hasStoredItems(card));
        TerminalModuleContainerCodec.read(card, original);
        assertTrue(original.get(0).isEmpty());
        assertTrue(original.get(1).isEmpty());
        assertEquals(7, original.get(3).getCount());
        original.clear();
        TerminalModuleContainerCodec.write(card, original);
        assertFalse(TerminalModuleContainerCodec.hasStoredItems(card));
    }

    @Test
    void listenerFailureDoesNotPreventSavingUpgradeBindings() {
        var host = mock(InternalInventoryHost.class);
        var upgrades = new AppEngInternalInventory(host, 1);
        var manager = manager(upgrades, false);
        doAnswer(invocation -> {
            manager.syncWithInventory();
            return null;
        }).when(host).onChangeInventory(upgrades, 0);

        var container = manager.getOrCreate(Items.APPLE, 1);
        AtomicInteger changes = new AtomicInteger();
        container.addChangeListener(() -> { throw new IllegalStateException("Faulty addon listener"); });
        container.addChangeListener(changes::incrementAndGet);

        upgrades.setItemDirect(0, new ItemStack(Items.APPLE));
        assertTrue(container.isCardBound());
        upgrades.setItemDirect(0, ItemStack.EMPTY);
        assertFalse(container.isCardBound());
        assertEquals(2, changes.get());
        verify(host, times(2)).saveChanges();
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
