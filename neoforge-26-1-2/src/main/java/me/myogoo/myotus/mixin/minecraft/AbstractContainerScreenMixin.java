package me.myogoo.myotus.mixin.minecraft;

import appeng.client.Point;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.myogoo.myotus.client.TerminalModuleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @Shadow
    protected int leftPos;
    @Shadow
    protected int topPos;

    @WrapOperation(method = "getHoveredSlot(DD)Lnet/minecraft/world/inventory/Slot;", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z"))
    private boolean myotus$onlyHoverFrontModule(AbstractContainerScreen<?> screen, Slot slot, double mouseX,
            double mouseY, Operation<Boolean> original) {
        if (screen instanceof TerminalModuleScreen bridge) {
            Point point = new Point((int) Math.round(mouseX - leftPos), (int) Math.round(mouseY - topPos));
            if (!bridge.myotus$getModuleWidgets().isSlotAccessible(slot, point)) {
                return false;
            }
        }
        return original.call(screen, slot, mouseX, mouseY);
    }
}
