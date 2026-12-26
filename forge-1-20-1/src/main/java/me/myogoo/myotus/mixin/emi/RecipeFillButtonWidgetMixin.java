package me.myogoo.myotus.mixin.emi;

import java.util.List;

import appeng.client.gui.AEBaseScreen;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.widget.RecipeButtonWidget;
import me.myogoo.myotus.client.TerminalModuleRecipeTransfers;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The normal EMI handler and its cached canFill state remain untouched when the modifier is released. */
@Pseudo
@Mixin(targets = "dev.emi.emi.api.widget.RecipeFillButtonWidget", remap = false)
public abstract class RecipeFillButtonWidgetMixin extends RecipeButtonWidget {
    @Unique private @Nullable TerminalModuleRecipeTransfers.Result myotus$preview;
    @Unique private AEBaseScreen<?> myotus$previewScreen;
    @Unique private long myotus$previewAt;

    protected RecipeFillButtonWidgetMixin(int x, int y, int u, int v, EmiRecipe recipe) {
        super(x, y, u, v, recipe);
    }

    @Unique
    private @Nullable AEBaseScreen<?> myotus$targetScreen() {
        return TerminalModuleRecipeTransfers.getTargetScreen(EmiApi.getHandledScreen());
    }

    @Unique
    private @Nullable TerminalModuleRecipeTransfers.Result myotus$previewForCurrentTarget() {
        var screen = myotus$targetScreen();
        if (screen == null) {
            myotus$previewScreen = null;
            myotus$preview = null;
            return null;
        }
        long now = Util.getMillis();
        // Share the lookup and any inventory preview between drawing and the tooltip, even with no target.
        if (myotus$previewScreen != screen || now - myotus$previewAt >= 50) {
            var backingRecipe = recipe.getBackingRecipe();
            myotus$preview = TerminalModuleRecipeTransfers.hasTarget(screen, backingRecipe)
                    ? TerminalModuleRecipeTransfers.route(screen, backingRecipe, false, false) : null;
            myotus$previewScreen = screen;
            myotus$previewAt = now;
        }
        return myotus$preview;
    }

    @Inject(method = "getTextureOffset", at = @At("HEAD"), cancellable = true)
    private void myotus$targetAppearance(int mouseX, int mouseY, CallbackInfoReturnable<Integer> cir) {
        var preview = myotus$previewForCurrentTarget();
        if (preview != null) cir.setReturnValue(preview.canTransfer()
                ? super.getTextureOffset(mouseX, mouseY) : 24);
    }

    @Inject(method = "getTooltip", at = @At("HEAD"), cancellable = true)
    private void myotus$targetTooltip(int mouseX, int mouseY,
            CallbackInfoReturnable<List<ClientTooltipComponent>> cir) {
        var preview = myotus$previewForCurrentTarget();
        if (preview != null) cir.setReturnValue(List.of(ClientTooltipComponent.create(
                preview.tooltip().getVisualOrderText())));
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void myotus$targetClick(int mouseX, int mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        var screen = myotus$targetScreen();
        if (screen == null) return;
        var backingRecipe = recipe.getBackingRecipe();
        if (!TerminalModuleRecipeTransfers.hasTarget(screen, backingRecipe)) {
            // A card removed since the last preview must not send the click to the host grid.
            if (myotus$previewScreen == screen && myotus$preview != null) cir.setReturnValue(true);
            return;
        }
        // Revalidate on every click; a preview is never authorization to send a request.
        var result = TerminalModuleRecipeTransfers.route(screen, backingRecipe, Screen.hasShiftDown(), true);
        if (result.sent()) {
            playButtonSound();
            Minecraft.getInstance().setScreen(screen);
        }
        cir.setReturnValue(true);
    }
}
