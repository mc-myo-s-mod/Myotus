package me.myogoo.myotus.mixin.jei;

import java.util.Optional;

import me.myogoo.myotus.client.JeiTerminalModuleTransfers;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "mezz.jei.common.transfer.RecipeTransferUtil", remap = false)
public abstract class RecipeTransferUtilMixin {
    // 29.33 routes both preview and click here. The method was removed when RecipeTransferService took over.
    @Inject(method = "transferRecipe(Lmezz/jei/api/recipe/transfer/IRecipeTransferManager;Lnet/minecraft/world/inventory/AbstractContainerMenu;Lmezz/jei/api/gui/IRecipeLayoutDrawable;Lnet/minecraft/world/entity/player/Player;ZZ)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void myotus$routeLegacyTransfer(IRecipeTransferManager manager, AbstractContainerMenu menu,
            IRecipeLayoutDrawable<?> layout, Player player, boolean maxTransfer, boolean doTransfer,
            CallbackInfoReturnable<Optional<IRecipeTransferError>> cir) {
        var terminal = JeiTerminalModuleTransfers.getLegacyTarget(Minecraft.getInstance().screen, menu);
        if (terminal != null) {
            cir.setReturnValue(JeiTerminalModuleTransfers.transfer(terminal, layout, maxTransfer, doTransfer));
        }
    }
}
