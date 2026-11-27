package me.myogoo.myotus.menu;

import java.util.concurrent.atomic.AtomicInteger;

import appeng.util.inv.AppEngInternalInventory;
import me.myogoo.myotus.api.ITerminalModuleCard;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TerminalModuleContainerTest {
    private static class Card extends Item implements ITerminalModuleCard {
        Card() { super(new Item.Properties()); }
    }

    @Test
    void persistsEditsAndReloads() {
        Item card = new Card();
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

    @Test
    void removalAndReplacementNeverLeakContents() {
        Item card = new Card();
        ItemStack first = new ItemStack(card);
        var inventory = inventory(first);
        var manager = manager(inventory, false);
        var live = manager.getOrCreate(card, 2);
        live.setItem(0, new ItemStack(Items.DIAMOND));
        inventory.setItemDirect(0, ItemStack.EMPTY);
        manager.syncWithInventory();
        assertFalse(live.isCardBound());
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
    }

    @Test
    void viewersShareRevisionAndListenersCanUnsubscribe() throws Exception {
        Item card = new Card();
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

    @Test
    void preventsNestedContentsAndDifferentSizes() {
        Item card = new Card();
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

    @Test
    void clientEditsNotifyWithoutWritingCard() {
        Item card = new Card();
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

    private static AppEngInternalInventory inventory(ItemStack stack) {
        var inventory = new AppEngInternalInventory(null, 1, 1, null);
        inventory.setItemDirect(0, stack);
        return inventory;
    }

    private static TerminalModuleContainerManager manager(AppEngInternalInventory inventory, boolean client) {
        return new TerminalModuleContainerManager(inventory, () -> {}, () -> client, () -> 1);
    }
}
