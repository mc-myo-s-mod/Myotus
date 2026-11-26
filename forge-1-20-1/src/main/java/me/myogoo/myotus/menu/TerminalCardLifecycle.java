package me.myogoo.myotus.menu;

import java.util.IdentityHashMap;
import java.util.Map;

import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.api.ITerminalCard;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Stateful per-menu upgrade/module card lifecycle tracker shared by terminal mixins. */
public final class TerminalCardLifecycle {
    public static final class State {
        private final Map<Slot, ItemStack> prevUpgradeItems = new IdentityHashMap<>();
        private boolean started;
        private boolean closed;
    }

    private TerminalCardLifecycle() {}

    public static boolean prepareTerminalClose(MEStorageMenu menu, State state) {
        if (state.closed) {
            return false;
        }
        state.closed = true;
        if (state.started) {
            checkUpgradeSlotChanges(menu, state);
        }
        return true;
    }

    public static void dispatchUpgradeOpen(MEStorageMenu menu, State state) {
        state.started = true;
        for (Slot slot : menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)) {
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && stack.getItem() instanceof ITerminalCard card && card.isAvailable()) {
                ItemStack before = stack.copy();
                card.onTerminalOpen(menu, stack);
                persistCallbackChanges(state, slot, before);
            } else {
                state.prevUpgradeItems.put(slot, stack.copy());
            }
        }
    }

    public static void checkUpgradeSlotChanges(MEStorageMenu menu, State state) {
        for (Slot slot : menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)) {
            ItemStack prevStack = state.prevUpgradeItems.getOrDefault(slot, ItemStack.EMPTY);
            ItemStack nowStack = slot.getItem();
            if (ItemStack.isSameItem(prevStack, nowStack)) {
                state.prevUpgradeItems.put(slot, nowStack.copy());
                continue;
            }
            if (!prevStack.isEmpty() && prevStack.getItem() instanceof ITerminalCard oldCard && oldCard.isAvailable()) {
                oldCard.onTerminalClose(menu, prevStack.copy());
            }
            if (!nowStack.isEmpty() && nowStack.getItem() instanceof ITerminalCard newCard && newCard.isAvailable()) {
                ItemStack before = nowStack.copy();
                newCard.onTerminalOpen(menu, nowStack);
                persistCallbackChanges(state, slot, before);
                continue;
            }
            state.prevUpgradeItems.put(slot, nowStack.copy());
        }
    }

    public static void dispatchUpgradeTick(MEStorageMenu menu, State state) {
        for (Slot slot : menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)) {
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && stack.getItem() instanceof ITerminalCard card && card.isAvailable()) {
                ItemStack before = stack.copy();
                card.onTerminalTick(menu, stack);
                persistCallbackChanges(state, slot, before);
            }
        }
    }

    public static void dispatchMenuClose(MEStorageMenu menu, State state) {
        if (!prepareTerminalClose(menu, state)) {
            return;
        }
        for (Slot slot : menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)) {
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && stack.getItem() instanceof ITerminalCard card && card.isAvailable()) {
                ItemStack before = stack.copy();
                card.onTerminalClose(menu, stack);
                ItemStack current = slot.getItem();
                if (!ItemStack.matches(before, current)) {
                    slot.set(current);
                }
            }
        }
        TerminalModuleSlots.onMenuClose(menu);
    }

    private static void persistCallbackChanges(State state, Slot slot, ItemStack before) {
        ItemStack current = slot.getItem();
        if (!ItemStack.matches(before, current)) {
            slot.set(current);
        }
        state.prevUpgradeItems.put(slot, current.copy());
    }
}
