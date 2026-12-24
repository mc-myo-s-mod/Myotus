package me.myogoo.myotus.mixin.emi;

import appeng.client.gui.AEBaseScreen;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import me.myogoo.myotus.client.TerminalModuleRecipeTransfers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** PF-EMI omits the fill button altogether for recipes with no native handler (e.g. smithing). */
@Pseudo
@Mixin(targets = "dev.emi.emi.screen.RecipeDisplay", remap = false)
public abstract class RecipeDisplayMixin {
    @ModifyExpressionValue(method = "<init>(Ldev/emi/emi/api/recipe/EmiRecipe;)V",
            at = @At(value = "INVOKE", target = "Ldev/emi/emi/registry/EmiRecipeFiller;isSupported(Ldev/emi/emi/api/recipe/EmiRecipe;)Z"))
    private boolean myotus$includeModuleRecipes(boolean supported, EmiRecipe recipe) {
        return supported || (EmiApi.getHandledScreen() instanceof AEBaseScreen<?> terminal
                && TerminalModuleRecipeTransfers.hasTarget(terminal, recipe.getBackingRecipe()));
    }
}
