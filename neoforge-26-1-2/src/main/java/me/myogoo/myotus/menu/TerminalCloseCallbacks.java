package me.myogoo.myotus.menu;

import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.ITerminalCard;
import me.myogoo.myotus.api.terminal.ITerminalModuleProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Internal boundary for add-on callbacks: one bad card must not interrupt menu teardown. */
public final class TerminalCloseCallbacks {
    private TerminalCloseCallbacks() {}

    public static void closeInstalledCards(MEStorageMenu menu) {
        for (Slot slot : menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || !(stack.getItem() instanceof ITerminalCard card)) continue;
            ItemStack before = stack.copy();
            closeCard(menu, card, stack);
            ItemStack current = slot.getItem();
            if (!ItemStack.matches(before, current)) slot.set(current);
        }
    }

    public static void closeCard(MEStorageMenu menu, ITerminalCard card, ItemStack stack) {
        Item item = stack.getItem();
        try {
            if (card.isAvailable()) card.onTerminalClose(menu, stack);
        } catch (RuntimeException e) {
            Myotus.LOGGER.error("Failed to close terminal card {}", BuiltInRegistries.ITEM.getKey(item), e);
        }
    }

    /** A card inserted just before close still receives open before the final close pass. */
    public static void openBeforeClose(MEStorageMenu menu, ITerminalCard card, ItemStack stack) {
        Item item = stack.getItem();
        try {
            if (card.isAvailable()) card.onTerminalOpen(menu, stack);
        } catch (RuntimeException e) {
            Myotus.LOGGER.error("Failed to open terminal card {} during menu close", BuiltInRegistries.ITEM.getKey(item), e);
        }
    }

    static void closeProvider(MEStorageMenu menu, Item card, ITerminalModuleProvider provider) {
        try {
            provider.onMenuClose(menu);
        } catch (RuntimeException e) {
            Myotus.LOGGER.error("Failed to close terminal module provider {} for {}",
                    provider.getClass().getName(), BuiltInRegistries.ITEM.getKey(card), e);
        }
    }
}
