package me.myogoo.myotus.mixin.ae2;

import appeng.client.gui.me.common.MEStorageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = MEStorageScreen.class, remap = false)
public interface MEStorageScreenAccessor {
    @Invoker("getVisibleRows")
    int myotus$getVisibleRows();
}
