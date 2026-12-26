package me.myogoo.myotus.mixin.invtweaks;

import com.llamalad7.mixinextras.sugar.Local;
import me.myogoo.myotus.integration.sort.SortBlacklistRegistration;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "invtweaks.util.Sorting", remap = false)
public abstract class InventoryTweaksSortingMixin {
    // Refoxed 1.4 adds a comparator. Only the player is needed for the server-side menu check.
    @Inject(method = {
            "executeSort(Lnet/minecraft/world/entity/player/Player;ZLjava/lang/String;)V",
            "executeSort(Lnet/minecraft/world/entity/player/Player;ZLjava/lang/String;Ljava/util/Comparator;)V"
    }, at = @At("HEAD"), cancellable = true, require = 1)
    private static void myotus$skipBlacklistedMenu(CallbackInfo ci, @Local(argsOnly = true) Player player) {
        if (player instanceof ServerPlayer serverPlayer
                && SortBlacklistRegistration.isMenuBlacklisted(serverPlayer.containerMenu)) {
            ci.cancel();
        }
    }
}
