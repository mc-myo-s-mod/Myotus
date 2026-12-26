package me.myogoo.myotus.client;

import java.util.Optional;
import java.util.function.BiPredicate;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.AESubScreen;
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
import net.minecraft.world.item.crafting.Recipe;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adapts both JEI transfer entry points without changing ordinary recipe transfers. */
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
    static @Nullable IRecipeTransferError moduleHint(Screen screen, IRecipeLayoutDrawable<?> layout) {
        var hasHandler = nativeHandlerLookup;
        if (hasHandler == null || !(screen instanceof AEBaseScreen<?> terminal)
                || !(terminal.getMenu() instanceof MEStorageMenu menu)
                || !(Minecraft.getInstance().screen instanceof IRecipesGui)
                || hasHandler.test(menu, layout.getRecipeCategory())) {
            return null;
        }
        return layout.getRecipe() instanceof Recipe<?> recipe && TerminalModuleRecipeTransfers.hasTarget(terminal, recipe)
                ? HOLD_KEY : null;
    }

    public interface ParentScreenAccess {
        Screen myotus$getParentScreen();
    }

    public static void transfer(Screen screen, AbstractContainerMenu menu, IRecipeLayoutDrawable<?> layout,
            boolean maxTransfer, boolean doTransfer, CallbackInfoReturnable<Optional<IRecipeTransferError>> cir) {
        if (screen instanceof ParentScreenAccess recipes) screen = recipes.myotus$getParentScreen();
        if (!(screen instanceof AEBaseScreen<?> terminal) || screen instanceof AESubScreen<?, ?>
                || !(menu instanceof MEStorageMenu) || terminal.getMenu() != menu) return;
        if (!TerminalModuleTransferKey.isDown()) {
            if (!doTransfer) {
                var hint = moduleHint(terminal, layout);
                if (hint != null) cir.setReturnValue(Optional.of(hint));
            }
            return;
        }
        var recipe = layout.getRecipe() instanceof Recipe<?> vanillaRecipe ? vanillaRecipe : null;
        var result = TerminalModuleRecipeTransfers.route(terminal, recipe, maxTransfer, doTransfer);
        if (doTransfer && result.sent()) {
            cir.setReturnValue(Optional.empty());
        } else {
            cir.setReturnValue(Optional.of(new IRecipeTransferError() {
                @Override
                public Type getType() { return result.canTransfer() ? Type.COSMETIC : Type.USER_FACING; }

                @Override
                public void getTooltip(ITooltipBuilder tooltip) { tooltip.add(result.tooltip()); }
            }));
        }
    }
}
