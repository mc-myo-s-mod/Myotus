package me.myogoo.myotus.mixin.minecraft;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Slot.class)
public interface SlotAccessor {
    @Invoker("onSwapCraft")
    void myotus$onSwapCraft(int amount);
}
