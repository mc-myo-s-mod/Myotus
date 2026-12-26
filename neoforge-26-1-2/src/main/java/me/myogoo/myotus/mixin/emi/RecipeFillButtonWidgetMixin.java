package me.myogoo.myotus.mixin.emi;

import java.util.List;

import appeng.client.gui.AEBaseScreen;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.widget.RecipeButtonWidget;
import me.myogoo.myotus.client.TerminalModuleRecipeTransfers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.jetbrains.annotations.Nullable;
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

    @Unique private @Nullable TerminalModuleRecipeTransfers.Result myotus$preview;
    @Unique private AEBaseScreen<?> myotus$previewScreen;
    @Unique private int myotus$previewTick;

    @Unique
    private @Nullable TerminalModuleRecipeTransfers.Result myotus$previewForCurrentTarget() {
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(EmiApi.getHandledScreen());
        var player = Minecraft.getInstance().player;
        if (terminal == null || player == null || player.containerMenu != terminal.getMenu()) {
            myotus$previewScreen = null;
            myotus$preview = null;
            return null;
        }
        // Share the lookup and any inventory preview between drawing and the tooltip, even with no target.
        if (myotus$previewScreen != terminal || myotus$previewTick != player.tickCount) {
            var backingRecipe = recipe.getBackingRecipe();
            myotus$preview = TerminalModuleRecipeTransfers.hasTarget(terminal, backingRecipe)
                    ? TerminalModuleRecipeTransfers.route(terminal, backingRecipe, false, false) : null;
            myotus$previewScreen = terminal;
            myotus$previewTick = player.tickCount;
        }
        return myotus$preview;
    }

    @Inject(method = "getTextureOffset(II)I", at = @At("HEAD"), cancellable = true)
    private void myotus$appearance(int x, int y, CallbackInfoReturnable<Integer> cir) {
        var preview = myotus$previewForCurrentTarget();
        if (preview != null) {
            cir.setReturnValue(preview.canTransfer() ? super.getTextureOffset(x, y) : 24);
        }
    }

    @Inject(method = "getTooltip(II)Ljava/util/List;", at = @At("HEAD"), cancellable = true)
    private void myotus$tooltip(int x, int y, CallbackInfoReturnable<List<ClientTooltipComponent>> cir) {
        var preview = myotus$previewForCurrentTarget();
        if (preview != null) {
            var text = preview.tooltip().getVisualOrderText();
            cir.setReturnValue(List.of(ClientTooltipComponent.create(text)));
        }
    }

    @Inject(method = "mouseClicked(III)Z", at = @At("HEAD"), cancellable = true)
    private void myotus$transfer(int x, int y, int button, CallbackInfoReturnable<Boolean> cir) {
        var terminal = TerminalModuleRecipeTransfers.getTargetScreen(EmiApi.getHandledScreen());
        if (terminal == null) return;
        var backingRecipe = recipe.getBackingRecipe();
        if (!TerminalModuleRecipeTransfers.hasTarget(terminal, backingRecipe)) {
            // A card removed since the last preview must not send the click to the host grid.
            if (myotus$previewScreen == terminal && myotus$preview != null) cir.setReturnValue(true);
            return;
        }
        // Consume even a failed Alt click, and revalidate instead of authorizing from the preview.
        cir.setReturnValue(true);
        var client = Minecraft.getInstance();
        var result = TerminalModuleRecipeTransfers.route(terminal, backingRecipe, client.hasShiftDown(), true);
        if (result.sent()) {
            playButtonSound();
            client.setScreen(terminal);
        }
    }
}
