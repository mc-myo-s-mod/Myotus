package me.myogoo.myotus.mixin.inventorysorter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import cpw.mods.inventorysorter.Action;
import me.myogoo.myotus.client.SortBlacklist;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "cpw.mods.inventorysorter.KeyHandler", remap = false)
abstract class InventorySorterClientMixin {
    @WrapOperation(
            method = "onInputEvent(Lnet/neoforged/neoforge/client/event/ScreenEvent;Ljava/util/function/BiPredicate;)V",
            at = @At(value = "INVOKE", target = "Lcpw/mods/inventorysorter/Action;isActive()Z", remap = false),
            remap = false)
    private boolean myotus$blockBlacklistedSort(Action action, Operation<Boolean> original, ScreenEvent event) {
        return original.call(action) && (action != Action.SORT || !SortBlacklist.isBlacklisted(event.getScreen()));
    }
}
