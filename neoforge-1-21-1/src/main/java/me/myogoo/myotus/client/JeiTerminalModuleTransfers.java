package me.myogoo.myotus.client;

import java.util.Optional;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.AESubScreen;
import appeng.menu.me.common.MEStorageMenu;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adapts both JEI transfer entry points without changing ordinary recipe transfers. */
public final class JeiTerminalModuleTransfers {
    private JeiTerminalModuleTransfers() {}

    public interface ParentScreenAccess {
        Screen myotus$getParentScreen();
    }

    /** Empty means this is not a module gesture: JEI must run its original handler. */
    public static Optional<TerminalModuleRecipeTransfers.Result> route(Screen screen, AbstractContainerMenu menu,
            IRecipeLayoutDrawable<?> layout, boolean maxTransfer, boolean doTransfer) {
        if (!TerminalModuleTransferKey.isDown()) return Optional.empty();
        if (screen instanceof ParentScreenAccess recipes) screen = recipes.myotus$getParentScreen();
        if (!(screen instanceof AEBaseScreen<?> terminal) || screen instanceof AESubScreen<?, ?>
                || !(menu instanceof MEStorageMenu) || terminal.getMenu() != menu) return Optional.empty();
        var recipe = layout.getRecipe() instanceof RecipeHolder<?> holder ? holder : null;
        return Optional.of(TerminalModuleRecipeTransfers.route(terminal, recipe, maxTransfer, doTransfer));
    }

    /** JEI 19's legacy transfer and the modern preview both return optional errors. */
    public static void transfer(Screen screen, AbstractContainerMenu menu, IRecipeLayoutDrawable<?> layout,
            boolean maxTransfer, boolean doTransfer, CallbackInfoReturnable<Optional<IRecipeTransferError>> callback) {
        route(screen, menu, layout, maxTransfer, doTransfer)
                .map(JeiTerminalModuleTransfers::transferError).ifPresent(callback::setReturnValue);
    }

    private static Optional<IRecipeTransferError> transferError(TerminalModuleRecipeTransfers.Result result) {
        if (result.sent()) return Optional.empty();
        return Optional.of(new IRecipeTransferError() {
            @Override
            public Type getType() { return result.canTransfer() ? Type.COSMETIC : Type.USER_FACING; }

            @Override
            public void getTooltip(ITooltipBuilder tooltip) { tooltip.add(result.tooltip()); }
        });
    }
}
