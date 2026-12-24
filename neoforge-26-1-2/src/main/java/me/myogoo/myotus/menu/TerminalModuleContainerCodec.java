package me.myogoo.myotus.menu;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

final class TerminalModuleContainerCodec {
    private TerminalModuleContainerCodec() {}

    static void read(ItemStack card, NonNullList<ItemStack> items) {
        items.replaceAll(ignored -> ItemStack.EMPTY);
        var contents = card.get(DataComponents.CONTAINER);
        if (contents != null) {
            var iterator = contents.allItemsCopyStream().iterator();
            for (int i = 0; i < items.size() && iterator.hasNext(); i++) {
                items.set(i, iterator.next());
            }
        }
    }

    static void write(ItemStack card, NonNullList<ItemStack> items) {
        if (card.isEmpty()) return;
        // A different addon version may expose fewer slots. Keep the original slot indices.
        var previous = card.get(DataComponents.CONTAINER);
        if (previous != null && previous.getSlots() > items.size()) {
            var merged = new java.util.ArrayList<>(items);
            for (int i = items.size(); i < previous.getSlots(); i++) merged.add(previous.getStackInSlot(i));
            card.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(merged));
            return;
        }
        if (items.stream().allMatch(ItemStack::isEmpty)) card.remove(DataComponents.CONTAINER);
        else card.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    static boolean hasStoredItems(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var contents = stack.get(DataComponents.CONTAINER);
        return contents != null && contents.nonEmptyItemCopyStream().findAny().isPresent();
    }
}
