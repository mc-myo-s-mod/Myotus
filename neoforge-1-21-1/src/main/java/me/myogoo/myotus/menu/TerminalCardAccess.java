package me.myogoo.myotus.menu;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import appeng.menu.me.common.MEStorageMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Single-card access without exposing an upgrade slot or its mutable backing stack. */
public final class TerminalCardAccess {
    private TerminalCardAccess() {}

    public static Optional<ItemStack> installedCard(MEStorageMenu menu, Item card) {
        Slot slot = installedSlot(menu, card);
        return slot == null ? Optional.empty() : Optional.of(slot.getItem().copy());
    }

    public static boolean canEditInstalledCard(MEStorageMenu menu, Item card) {
        return editableSlot(menu, card) != null;
    }

    public static boolean updateInstalledCard(MEStorageMenu menu, Item card, Consumer<ItemStack> edit) {
        Objects.requireNonNull(edit, "edit");
        Slot slot = editableSlot(menu, card);
        if (slot == null) return false;

        ItemStack live = slot.getItem();
        ItemStack before = live.copy();
        ItemStack draft = before.copy();
        edit.accept(draft);

        // The callback may have closed the menu or replaced the card, even with an identical one.
        if (!draft.is(card) || draft.getCount() != before.getCount() || editableSlot(menu, card) != slot
                || slot.getItem() != live || !ItemStack.matches(before, live)) return false;
        // Slot.set persists the host inventory. Never install a stack the callback can still mutate.
        if (!ItemStack.matches(before, draft)) slot.set(draft.copy());
        return true;
    }

    private static @Nullable Slot installedSlot(MEStorageMenu menu, Item card) {
        if (!TerminalUpgradeHelper.isVisibleUpgradeCard(card)) return null;
        for (Slot slot : menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)) {
            if (slot.isActive() && slot.getItem().is(card)) return slot;
        }
        return null;
    }

    private static @Nullable Slot editableSlot(MEStorageMenu menu, Item card) {
        if (!(menu.getPlayer() instanceof ServerPlayer player) || player.containerMenu != menu
                || player.hasDisconnected() || !player.isAlive() || player.isSpectator()
                || TerminalModuleSlots.isClosed(menu) || !menu.isValidMenu() || !menu.stillValid(player)) return null;
        Slot slot = installedSlot(menu, card);
        return slot != null && slot.mayPickup(player) ? slot : null;
    }
}
