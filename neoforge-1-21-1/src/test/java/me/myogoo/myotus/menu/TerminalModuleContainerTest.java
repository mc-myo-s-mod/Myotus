package me.myogoo.myotus.menu;

import java.util.concurrent.atomic.AtomicInteger;

import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TerminalModuleContainerTest {
    @Test
    void persistsEditsAndReloads() {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            Item card = Items.APPLE;
            ItemStack stack = new ItemStack(card);
            var inventory = inventory(stack);
            var manager = manager(inventory, false);
            var live = manager.getOrCreate(card, 3);
            live.setItem(1, new ItemStack(Items.DIAMOND, 3));
            assertNotNull(stack.get(DataComponents.CONTAINER));
            var reopened = manager(inventory, false).getOrCreate(card, 3);
            assertEquals(3, reopened.getItem(1).getCount());
            reopened.removeItem(1, 2);
            assertEquals(1, manager(inventory, false).getOrCreate(card, 3).getItem(1).getCount());
            reopened.clearContent();
            assertNull(stack.get(DataComponents.CONTAINER));
        }
    }

    @Test
    void removalAndReplacementNeverLeakContents() {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            Item card = Items.APPLE;
            ItemStack first = new ItemStack(card);
            var inventory = inventory(first);
            var manager = manager(inventory, false);
            var live = manager.getOrCreate(card, 2);
            live.setItem(0, new ItemStack(Items.DIAMOND));
            inventory.setItemDirect(0, ItemStack.EMPTY);
            manager.syncWithInventory();
            assertFalse(live.isCardBound());
            assertFalse(live.canPlaceItem(0, new ItemStack(Items.DIAMOND)));
            assertTrue(live.isEmpty());
            live.setItem(0, new ItemStack(Items.DIAMOND));
            assertTrue(live.isEmpty());
            assertTrue(TerminalModuleContainerCodec.hasStoredItems(first));
            ItemStack second = new ItemStack(card);
            inventory.setItemDirect(0, second);
            manager.syncWithInventory();
            assertTrue(live.isEmpty());
            assertNull(second.get(DataComponents.CONTAINER));
            var contents = NonNullList.withSize(2, ItemStack.EMPTY);
            contents.set(1, new ItemStack(Items.STICK));
            ItemStack third = new ItemStack(card);
            third.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
            inventory.setItemDirect(0, third);
            manager.syncWithInventory();
            assertTrue(live.getItem(1).is(Items.STICK));
            contents.set(1, new ItemStack(Items.DIAMOND));
            third.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
            manager.syncWithInventory();
            assertTrue(live.getItem(1).is(Items.DIAMOND));
        }
    }

    @Test
    void viewersShareRevisionAndListenersCanUnsubscribe() throws Exception {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            Item card = Items.APPLE;
            var manager = manager(inventory(new ItemStack(card)), false);
            var first = manager.getOrCreate(card, 2);
            var second = manager.getOrCreate(card, 2);
            assertSame(first, second);
            AtomicInteger calls = new AtomicInteger();
            AutoCloseable handle = first.addChangeListener(calls::incrementAndGet);
            long revision = first.getRevision();
            second.setItem(0, new ItemStack(Items.STICK));
            assertEquals(revision + 1, first.getRevision());
            assertEquals(1, calls.get());
            handle.close();
            second.clearContent();
            assertEquals(1, calls.get());
            assertEquals(revision + 2, first.getRevision());
        }
    }

    @Test
    void validatesCapacityBeforeBindingAndPreservesTheLastEncodableSlot() {
        var manager = manager(inventory(new ItemStack(Items.APPLE)), false);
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
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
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
            verify(host, times(2)).saveChangedInventory(upgrades);
        }
    }

    @Test
    void preventsNestedContentsAndDifferentSizes() {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            Item card = Items.APPLE;
            var manager = manager(inventory(new ItemStack(card)), false);
            var live = manager.getOrCreate(card, 2);
            ItemStack nested = new ItemStack(card);
            assertTrue(live.canPlaceItem(0, nested));
            nested.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.STICK))));
            assertFalse(live.canPlaceItem(0, nested));
            assertTrue(live.canPlaceItem(0, new ItemStack(Items.SHULKER_BOX)));
            assertThrows(IllegalArgumentException.class, () -> manager.getOrCreate(card, 3));
            assertThrows(IllegalArgumentException.class, () -> manager.getOrCreate(card, 0));
        }
    }

    @Test
    void clientEditsNotifyWithoutWritingCard() {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            Item card = Items.APPLE;
            ItemStack stack = new ItemStack(card);
            var live = manager(inventory(stack), true).getOrCreate(card, 2);
            AtomicInteger calls = new AtomicInteger();
            live.addChangeListener(calls::incrementAndGet);
            live.setItem(0, new ItemStack(Items.STICK));
            assertEquals(1, calls.get());
            assertEquals(1, live.getRevision());
            assertFalse(live.isCardBound());
            assertNull(stack.get(DataComponents.CONTAINER));
        }
    }

    private static AppEngInternalInventory inventory(ItemStack stack) {
        var inventory = new AppEngInternalInventory(null, 1, 1, null);
        inventory.setItemDirect(0, stack);
        return inventory;
    }

    private static TerminalModuleContainerManager manager(AppEngInternalInventory inventory, boolean client) {
        return new TerminalModuleContainerManager(inventory, () -> {}, () -> client, inventory::size);
    }
}
