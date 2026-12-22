package me.myogoo.myotus.api.client;

import appeng.client.gui.AEBaseScreen;
import appeng.menu.SlotSemantic;
import appeng.menu.me.common.MEStorageMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.Optional;

/**
 * Creation context for one installed panel. The stack is a detached initial snapshot.
 * Use the menu for live state; never keep the context on the singleton item or factory.
 */
public record TerminalModuleContext(AEBaseScreen<?> screen, MEStorageMenu menu, ItemStack stack,
        Optional<SlotSemantic> semantic) {
    public TerminalModuleContext {
        Objects.requireNonNull(screen, "screen");
        Objects.requireNonNull(menu, "menu");
        Objects.requireNonNull(stack, "stack");
        Objects.requireNonNull(semantic, "semantic");
        if (screen.getMenu() != menu) throw new IllegalArgumentException("Mismatched terminal screen and menu");
    }

    public Item card() {
        return stack.getItem();
    }

    /** Returns the semantic from common registration; panel-only modules have none. */
    public SlotSemantic requireSemantic() {
        return semantic.orElseThrow(() -> new IllegalStateException("Module has no native slots: " + card()));
    }
}
