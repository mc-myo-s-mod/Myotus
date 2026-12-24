package me.myogoo.myotus.menu;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;

final class TerminalModuleContainerCodec {
    private static final String KEY = "myotus_module_container";
    private TerminalModuleContainerCodec() {}

    static void read(ItemStack card, NonNullList<ItemStack> target) {
        target.clear();
        if (!card.isEmpty() && card.hasTag() && card.getTag().contains(KEY, Tag.TAG_COMPOUND)) {
            ContainerHelper.loadAllItems(card.getTag().getCompound(KEY), target);
        }
    }

    static void write(ItemStack card, NonNullList<ItemStack> items) {
        if (card.isEmpty()) return;
        CompoundTag inv = new CompoundTag();
        ContainerHelper.saveAllItems(inv, items, true);
        var saved = inv.getList("Items", Tag.TAG_COMPOUND);
        CompoundTag tag = card.getTag();
        // A newer (or older) addon can expose fewer slots. It only owns the visible prefix.
        if (tag != null && tag.contains(KEY, Tag.TAG_COMPOUND)) {
            var previous = tag.getCompound(KEY).getList("Items", Tag.TAG_COMPOUND);
            for (int i = 0; i < previous.size(); i++) {
                var entry = previous.getCompound(i);
                if (Byte.toUnsignedInt(entry.getByte("Slot")) >= items.size()) saved.add(entry.copy());
            }
        }
        if (saved.isEmpty()) {
            if (tag != null) {
                tag.remove(KEY);
                if (tag.isEmpty()) card.setTag(null);
            }
        } else {
            card.getOrCreateTag().put(KEY, inv);
        }
    }

    static boolean hasStoredItems(ItemStack stack) {
        return !stack.isEmpty() && stack.hasTag() && stack.getTag().contains(KEY, Tag.TAG_COMPOUND)
                && !stack.getTag().getCompound(KEY).getList("Items", Tag.TAG_COMPOUND).isEmpty();
    }
}
