package me.myogoo.myotus.menu;

import java.util.concurrent.atomic.AtomicInteger;

import appeng.util.inv.AppEngInternalInventory;
import me.myogoo.myotus.api.terminal.TerminalModuleContainer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TerminalModuleContainerTest {
    @BeforeAll
    static void bindComponents() {
        BuiltInRegistries.ITEM.listElements().forEach(holder -> {
            if (!holder.areComponentsBound()) holder.bindComponents(DataComponents.COMMON_ITEM_COMPONENTS);
        });
    }

    @Test
    void persistsEditsAndReloadsWithoutLeavingEmptyComponents() {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            var inventory = new AppEngInternalInventory(2);
            var card = new ItemStack(Items.APPLE);
            inventory.setItemDirect(0, card);
            AtomicInteger saves = new AtomicInteger();
            var manager = new TerminalModuleContainerManager(inventory, saves::incrementAndGet, () -> false, inventory::size);
            var container = manager.getOrCreate(Items.APPLE, 2);
            container.setItem(1, new ItemStack(Items.DIAMOND, 3));
            assertTrue(TerminalModuleContainerCodec.hasStoredItems(card));
            var reopened = new TerminalModuleContainerManager(inventory, () -> {}, () -> false, inventory::size)
                    .getOrCreate(Items.APPLE, 2);
            assertEquals(3, reopened.getItem(1).getCount());
            assertEquals(2, container.removeItem(1, 2).getCount());
            assertEquals(1, new TerminalModuleContainerManager(inventory, () -> {}, () -> false, inventory::size)
                    .getOrCreate(Items.APPLE, 2).getItem(1).getCount());
            container.clearContent();
            assertFalse(card.has(DataComponents.CONTAINER));
            assertEquals(3, saves.get());
        }
    }

    @Test
    void removalAndReplacementKeepEachCardsContents() {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            var inventory = new AppEngInternalInventory(1);
            var first = new ItemStack(Items.APPLE);
            inventory.setItemDirect(0, first);
            var manager = new TerminalModuleContainerManager(inventory, () -> {}, () -> false, inventory::size);
            var container = manager.getOrCreate(Items.APPLE, 1);
            AtomicInteger changes = new AtomicInteger();
            container.addChangeListener(changes::incrementAndGet);
            container.setItem(0, new ItemStack(Items.DIAMOND));
            inventory.setItemDirect(0, ItemStack.EMPTY);
            manager.syncWithInventory();
            assertFalse(container.isCardBound());
            assertTrue(container.isEmpty());
            assertFalse(container.canPlaceItem(0, new ItemStack(Items.DIAMOND)));
            container.setItem(0, new ItemStack(Items.DIAMOND));
            assertTrue(container.isEmpty());
            assertTrue(TerminalModuleContainerCodec.hasStoredItems(first));
            var second = new ItemStack(Items.APPLE);
            inventory.setItemDirect(0, second);
            manager.syncWithInventory();
            assertTrue(container.isEmpty());
            container.setItem(0, new ItemStack(Items.GOLD_INGOT));
            inventory.setItemDirect(0, first);
            manager.syncWithInventory();
            assertTrue(container.getItem(0).is(Items.DIAMOND));
            inventory.setItemDirect(0, second);
            manager.syncWithInventory();
            assertTrue(container.getItem(0).is(Items.GOLD_INGOT));
            assertEquals(7, changes.get());
        }
    }

    @Test
    void reloadsContentsChangedOnSameCardStack() {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            var inventory = new AppEngInternalInventory(1);
            var card = new ItemStack(Items.APPLE);
            inventory.setItemDirect(0, card);
            var manager = new TerminalModuleContainerManager(inventory, () -> {}, () -> false, inventory::size);
            var container = manager.getOrCreate(Items.APPLE, 1);
            card.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND))));
            manager.syncWithInventory();
            assertSame(card, inventory.getStackInSlot(0));
            assertTrue(container.getItem(0).is(Items.DIAMOND));
        }
    }

    @Test
    void sharedContainerNotifiesAndUnregisters() throws Exception {
        try (var visible = mockStatic(TerminalUpgradeHelper.class, CALLS_REAL_METHODS)) {
            visible.when(() -> TerminalUpgradeHelper.isVisibleUpgradeCard(Items.APPLE)).thenReturn(true);
            var inventory = new AppEngInternalInventory(1);
            inventory.setItemDirect(0, new ItemStack(Items.APPLE));
            var manager = new TerminalModuleContainerManager(inventory, () -> {}, () -> false, inventory::size);
            TerminalModuleContainer first = manager.getOrCreate(Items.APPLE, 1);
            TerminalModuleContainer second = manager.getOrCreate(Items.APPLE, 1);
            assertSame(first, second);
            AtomicInteger calls = new AtomicInteger();
            AutoCloseable handle = first.addChangeListener(calls::incrementAndGet);
            long revision = first.getRevision();
            second.setItem(0, new ItemStack(Items.DIAMOND));
            assertEquals(revision + 1, first.getRevision());
            assertEquals(1, calls.get());
            handle.close();
            second.clearContent();
            assertEquals(1, calls.get());
        }
    }

    @Test
    void rejectsStoredContentsAndDifferentSizes() {
        var inventory = new AppEngInternalInventory(1);
        var manager = new TerminalModuleContainerManager(inventory, () -> {}, () -> true, inventory::size);
        var container = manager.getOrCreate(Items.APPLE, 1);
        var card = new ItemStack(Items.APPLE);
        assertTrue(container.canPlaceItem(0, card));
        var items = net.minecraft.core.NonNullList.withSize(1, ItemStack.EMPTY);
        items.set(0, new ItemStack(Items.DIAMOND));
        TerminalModuleContainerCodec.write(card, items);
        assertFalse(container.canPlaceItem(0, card));
        var larger = net.minecraft.core.NonNullList.withSize(3, ItemStack.EMPTY);
        larger.set(2, new ItemStack(Items.DIAMOND));
        TerminalModuleContainerCodec.write(card, larger);
        TerminalModuleContainerCodec.read(card, items);
        assertTrue(items.get(0).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> manager.getOrCreate(Items.APPLE, 2));
        assertThrows(IllegalArgumentException.class, () -> manager.getOrCreate(Items.APPLE, 0));
    }

    @Test
    void clientChangesNotifyWithoutWritingCard() throws Exception {
        var inventory = new AppEngInternalInventory(1);
        var card = new ItemStack(Items.APPLE);
        inventory.setItemDirect(0, card);
        var manager = new TerminalModuleContainerManager(inventory, () -> fail("client saved host"), () -> true, inventory::size);
        var container = manager.getOrCreate(Items.APPLE, 1);
        AtomicInteger calls = new AtomicInteger();
        try (var ignored = container.addChangeListener(calls::incrementAndGet)) {
            container.setItem(0, new ItemStack(Items.DIAMOND));
            assertEquals(1, calls.get());
            assertEquals(1, container.getRevision());
            assertFalse(container.isCardBound());
            assertFalse(card.has(DataComponents.CONTAINER));
        }
    }
}
