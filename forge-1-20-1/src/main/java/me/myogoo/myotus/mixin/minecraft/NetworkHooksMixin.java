package me.myogoo.myotus.mixin.minecraft;

import appeng.menu.me.common.MEStorageMenu;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import me.myogoo.myotus.menu.TerminalModuleSlots;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.network.NetworkHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = NetworkHooks.class, remap = false)
public abstract class NetworkHooksMixin {
    // AE2 opens Forge menus through NetworkHooks, which sends the open packet before posting PlayerContainerEvent.Open.
    @ModifyExpressionValue(
            method = "openScreen(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/MenuProvider;Ljava/util/function/Consumer;)V",
            at = @At(value = "INVOKE", remap = true, target = "Lnet/minecraft/world/MenuProvider;createMenu(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu;"))
    private static AbstractContainerMenu myotus$syncModulesBeforeTerminalOpen(AbstractContainerMenu menu,
            ServerPlayer player) {
        if (menu instanceof MEStorageMenu) {
            TerminalModuleSlots.beforeMenuOpen(player);
        }
        return menu;
    }
}
