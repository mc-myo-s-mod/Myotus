package me.myogoo.myotus.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import me.myogoo.myotus.api.client.FloatingPanels;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    // render caches hoveredSlot for keyboard actions; findSlot performs a separate pointer hit test.
    @WrapOperation(method = {"render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            "findSlot(DD)Lnet/minecraft/world/inventory/Slot;"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z"),
            require = 2, expect = 2)
    private boolean myotus$excludeCoveredSlot(AbstractContainerScreen<?> screen, Slot slot, double x, double y,
            Operation<Boolean> original) {
        return original.call(screen, slot, x, y) && !FloatingPanels.covers(screen, x, y);
    }

    // A drag that started on the host still needs its release, but a panel is not a drop-to-world area.
    @ModifyExpressionValue(method = "mouseReleased(DDI)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hasClickedOutside(DDIII)Z"),
            require = 1)
    private boolean myotus$protectOutsideRelease(boolean outside, double x, double y, int button) {
        return outside && !FloatingPanels.covers((AbstractContainerScreen<?>)(Object)this, x, y);
    }
}
