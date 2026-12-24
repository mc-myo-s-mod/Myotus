package me.myogoo.myotus.mixin.emi;

import java.util.List;

import appeng.client.gui.AEBaseScreen;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.widget.RecipeButtonWidget;
import me.myogoo.myotus.client.TerminalModuleRecipeTransfers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PF-EMI caches native canFill at construction. Never change that cache for a temporary modifier. */
@Pseudo
@Mixin(targets = "dev.emi.emi.api.widget.RecipeFillButtonWidget", remap = false)
public abstract class RecipeFillButtonWidgetMixin extends RecipeButtonWidget {
    protected RecipeFillButtonWidgetMixin(int x, int y, int u, int v, EmiRecipe recipe) {
        super(x, y, u, v, recipe);
    }

    @Unique private TerminalModuleRecipeTransfers.Result myotus$preview;
    @Unique private AEBaseScreen<?> myotus$previewScreen;
    @Unique private int myotus$previewTick;

    @Unique
    private TerminalModuleRecipeTransfers.Result myotus$preview(AEBaseScreen<?> terminal) {
        // A provider can scan the whole ME network. Share one dry run per button and client tick.
        var player = Minecraft.getInstance().player;
        if (player == null || player.containerMenu != terminal.getMenu()) {
            return TerminalModuleRecipeTransfers.route(terminal, null, false, false);
        }
        if (myotus$preview == null || myotus$previewScreen != terminal || myotus$previewTick != player.tickCount) {
            myotus$preview = TerminalModuleRecipeTransfers.route(terminal, recipe.getBackingRecipe(), false, false);
            myotus$previewScreen = terminal;
            myotus$previewTick = player.tickCount;
        }
        return myotus$preview;
    }

    @Inject(method = "getTextureOffset(II)I", at = @At("HEAD"), cancellable = true)
    private void myotus$appearance(int x, int y, CallbackInfoReturnable<Integer> cir) {
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(EmiApi.getHandledScreen());
        if (terminal != null) {
            cir.setReturnValue(myotus$preview(terminal).canTransfer() ? super.getTextureOffset(x, y) : 24);
        }
    }

    @Inject(method = "getTooltip(II)Ljava/util/List;", at = @At("HEAD"), cancellable = true)
    private void myotus$tooltip(int x, int y, CallbackInfoReturnable<List<ClientTooltipComponent>> cir) {
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(EmiApi.getHandledScreen());
        if (terminal != null) {
            var text = myotus$preview(terminal).tooltip().getVisualOrderText();
            cir.setReturnValue(List.of(ClientTooltipComponent.create(text)));
        }
    }

    @Inject(method = "mouseClicked(III)Z", at = @At("HEAD"), cancellable = true)
    private void myotus$transfer(int x, int y, int button, CallbackInfoReturnable<Boolean> cir) {
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(EmiApi.getHandledScreen());
        if (terminal == null) return;
        // Consume even a failed Alt click, and revalidate instead of authorizing from the preview.
        cir.setReturnValue(true);
        var client = Minecraft.getInstance();
        var result = TerminalModuleRecipeTransfers.route(terminal, recipe.getBackingRecipe(), client.hasShiftDown(), true);
        if (result.sent()) {
            playButtonSound();
            client.setScreen(terminal);
        }
    }
}
