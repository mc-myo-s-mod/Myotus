package me.myogoo.myotus.mixin.jei;

import java.util.Optional;

import me.myogoo.myotus.client.JeiTerminalModuleTransfers;
import me.myogoo.myotus.client.TerminalModuleRecipeTransfers;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "mezz.jei.common.transfer.RecipeTransferService", remap = false)
public abstract class RecipeTransferServiceMixin {
    // Use JEI's entry points rather than depending on how it implements preview/commit internally.
    @Inject(method = "transferRecipe(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;Lmezz/jei/api/gui/IRecipeLayoutDrawable;Lnet/minecraft/world/entity/player/Player;Z)Z",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void myotus$routeModuleTransfer(AbstractContainerScreen<?> screen, IRecipeLayoutDrawable<?> layout,
            Player player, boolean maxTransfer, CallbackInfoReturnable<Boolean> cir) {
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(screen);
        if (terminal != null) {
            cir.setReturnValue(JeiTerminalModuleTransfers.transfer(terminal, layout, maxTransfer, true).isEmpty());
        }
    }

    @Inject(method = "getTransferRecipeError(Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;Lmezz/jei/api/gui/IRecipeLayoutDrawable;Lnet/minecraft/world/entity/player/Player;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void myotus$previewModuleTransfer(AbstractContainerScreen<?> screen, IRecipeLayoutDrawable<?> layout,
            Player player, CallbackInfoReturnable<Optional<IRecipeTransferError>> cir) {
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(screen);
        if (terminal != null) {
            cir.setReturnValue(JeiTerminalModuleTransfers.transfer(terminal, layout, false, false));
        } else {
            var hint = JeiTerminalModuleTransfers.moduleHint(screen, layout);
            if (hint != null) cir.setReturnValue(Optional.of(hint));
        }
    }
}
