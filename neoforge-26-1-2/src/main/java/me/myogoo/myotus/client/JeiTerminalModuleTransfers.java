package me.myogoo.myotus.client;

import java.util.Optional;

import appeng.client.gui.AEBaseScreen;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/** Adapts a JEI preview or click after the caller has identified an explicit module gesture. */
public final class JeiTerminalModuleTransfers {
    private JeiTerminalModuleTransfers() {}

    /** Older JEI passes only a menu to the transfer utility. Never use a different screen's panel state. */
    public static @Nullable AEBaseScreen<?> getLegacyTarget(@Nullable Screen screen, AbstractContainerMenu menu) {
        if (screen instanceof IRecipesGui recipes) screen = recipes.getParentScreen().orElse(null);
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(screen);
        return terminal != null && terminal.getMenu() == menu ? terminal : null;
    }

    public static Optional<IRecipeTransferError> transfer(AEBaseScreen<?> terminal, IRecipeLayoutDrawable<?> layout,
            boolean maxTransfer, boolean doTransfer) {
        // Vanilla layouts carry a holder. Viewer-only recipes have no server identity to transfer.
        var recipe = layout.getRecipe() instanceof RecipeHolder<?> holder ? holder : null;
        var result = TerminalModuleRecipeTransfers.route(terminal, recipe, maxTransfer, doTransfer);
        if (result.sent()) return Optional.empty();
        return Optional.of(new IRecipeTransferError() {
            @Override
            public Type getType() {
                return result.canTransfer() ? Type.COSMETIC : Type.USER_FACING;
            }

            @Override
            public void getTooltip(ITooltipBuilder tooltip) {
                tooltip.add(result.tooltip());
            }
        });
    }
}
