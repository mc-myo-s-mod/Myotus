package me.myogoo.myotus.client;

import java.util.Optional;
import java.util.function.BiPredicate;

import appeng.client.gui.AEBaseScreen;
import appeng.menu.me.common.MEStorageMenu;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/** Adapts a JEI preview or click after the caller has identified an explicit module gesture. */
public final class JeiTerminalModuleTransfers {
    private static @Nullable BiPredicate<MEStorageMenu, IRecipeCategory<?>> nativeHandlerLookup;
    private static final IRecipeTransferError HOLD_KEY = new IRecipeTransferError() {
        @Override
        public Type getType() { return Type.USER_FACING; }

        @Override
        public void getTooltip(ITooltipBuilder tooltip) {
            tooltip.add(Component.translatable("myotus.recipe_transfer.hold_for_module",
                    Component.keybind(KeyBindings.TRANSFER_TO_MODULE.getName())));
        }
    };

    private JeiTerminalModuleTransfers() {}

    public static void setNativeHandlerLookup(@Nullable BiPredicate<MEStorageMenu, IRecipeCategory<?>> lookup) {
        nativeHandlerLookup = lookup;
    }

    // JEI only positions visible buttons during initial layout. Never replace a native handler's error.
    public static @Nullable IRecipeTransferError moduleHint(Screen screen, IRecipeLayoutDrawable<?> layout) {
        var hasHandler = nativeHandlerLookup;
        if (hasHandler == null || !(screen instanceof AEBaseScreen<?> terminal)
                || !(terminal.getMenu() instanceof MEStorageMenu menu)
                || !(Minecraft.getInstance().screen instanceof IRecipesGui)
                || hasHandler.test(menu, layout.getRecipeCategory())) {
            return null;
        }
        return layout.getRecipe() instanceof RecipeHolder<?> recipe && TerminalModuleRecipeTransfers.hasTarget(terminal, recipe)
                ? HOLD_KEY : null;
    }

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
