package me.myogoo.myotus.mixin.minecraft;

import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.api.ITerminalCard;
import me.myogoo.myotus.menu.MyoSlotSemantics;
import me.myogoo.myotus.menu.TerminalModuleSlots;
import me.myogoo.myotus.menu.TerminalModuleLifecycleBridge;
import me.myogoo.myotus.menu.TerminalModuleMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {
    @Inject(method = "addSlotListener", at = @At("HEAD"))
    private void myotus$initializeModuleSlots(ContainerListener listener, CallbackInfo ci) {
        if ((Object) this instanceof MEStorageMenu menu) {
            TerminalModuleSlots.initialize(menu);
        }
    }

    @Inject(method = "canTakeItemForPickAll(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/inventory/Slot;)Z", at = @At("HEAD"), cancellable = true)
    private void myotus$guardPickAll(ItemStack carried, Slot slot, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof MEStorageMenu menu && TerminalModuleSlots.isModuleSlot(menu, slot)
                && !TerminalModuleSlots.canTakeItemForPickAll(menu, slot, carried)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "removed", at = @At("HEAD"))
    void myotus$dispatchUpgradeClose(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer && (Object) this instanceof MEStorageMenu menu) {
            if (!((TerminalModuleLifecycleBridge) menu).myotus$prepareTerminalClose()) return;
            for (Slot slot : menu.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT)) {
                ItemStack stack = slot.getItem();
                if (!stack.isEmpty() && stack.getItem() instanceof ITerminalCard card && card.isAvailable()) {
                    ItemStack before = stack.copy();
                    card.onTerminalClose(menu, stack);
                    ItemStack current = slot.getItem();
                    if (!ItemStack.matches(before, current)) {
                        slot.set(current);
                    }
                }
            }
            TerminalModuleSlots.onMenuClose(menu);
        } else if ((Object) this instanceof MEStorageMenu menu) {
            ((TerminalModuleMenu) menu).myotus$clearModuleContainerManager();
        }
    }
}
