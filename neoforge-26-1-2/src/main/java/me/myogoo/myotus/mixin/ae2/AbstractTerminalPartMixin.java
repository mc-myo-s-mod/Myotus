package me.myogoo.myotus.mixin.ae2;

import java.util.List;

import appeng.parts.reporting.AbstractTerminalPart;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import me.myogoo.myotus.menu.PlayerUpgradeContainer;
import me.myogoo.myotus.menu.TerminalUpgradeHost;
import me.myogoo.myotus.menu.TerminalModuleContainerManager;
import me.myogoo.myotus.menu.TerminalUpgradeSlotFilter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractTerminalPart.class, remap = false)
public abstract class AbstractTerminalPartMixin implements TerminalUpgradeHost {

    @Unique
    private static final String MYOTUS_UPGRADES_NBT = "myotusUpgrades";

    @Unique
    private AppEngInternalInventory myotus$upgradeInventory;

    @Unique
    private TerminalModuleContainerManager myotus$moduleContainers;

    @Override
    public AppEngInternalInventory myotus$getUpgradeInventory() {
        if (myotus$upgradeInventory == null) {
            myotus$upgradeInventory = new AppEngInternalInventory(
                    (InternalInventoryHost) (Object) this,
                    PlayerUpgradeContainer.SIZE,
                    1,
                    TerminalUpgradeSlotFilter.INSTANCE);
        }
        return myotus$upgradeInventory;
    }

    @Inject(method = "onChangeInventory(Lappeng/util/inv/AppEngInternalInventory;I)V", at = @At("TAIL"))
    private void myotus$onUpgradeInventoryChange(AppEngInternalInventory inventory, int slot, CallbackInfo ci) {
        if (inventory == myotus$upgradeInventory && myotus$moduleContainers != null) {
            myotus$moduleContainers.syncWithInventory();
        }
    }

    @Override
    public TerminalModuleContainerManager myotus$getModuleContainerManager() {
        if (myotus$moduleContainers == null) {
            var inventory = myotus$getUpgradeInventory();
            var host = (InternalInventoryHost) (Object) this;
            myotus$moduleContainers = new TerminalModuleContainerManager(inventory,
                    () -> host.saveChangedInventory(inventory), host::isClientSide);
        }
        return myotus$moduleContainers;
    }

    @Inject(method = "readFromNBT(Lnet/minecraft/world/level/storage/ValueInput;)V", at = @At("TAIL"))
    private void myotus$readUpgradeInventory(ValueInput input, CallbackInfo ci) {
        myotus$getUpgradeInventory().readFromNBT(input, MYOTUS_UPGRADES_NBT);
        if (myotus$moduleContainers != null) myotus$moduleContainers.syncWithInventory();
    }

    @Inject(method = "writeToNBT(Lnet/minecraft/world/level/storage/ValueOutput;)V", at = @At("TAIL"))
    private void myotus$writeUpgradeInventory(ValueOutput output, CallbackInfo ci) {
        myotus$getUpgradeInventory().writeToNBT(output, MYOTUS_UPGRADES_NBT);
    }

    @Inject(method = "addAdditionalDrops(Ljava/util/List;Z)V", at = @At("TAIL"))
    private void myotus$addUpgradeDrops(List<ItemStack> drops, boolean wrenched, CallbackInfo ci) {
        for (ItemStack stack : myotus$getUpgradeInventory()) {
            if (!stack.isEmpty()) {
                drops.add(stack.copy());
            }
        }
    }

    @Inject(method = "clearContent()V", at = @At("TAIL"))
    private void myotus$clearUpgradeInventory(CallbackInfo ci) {
        myotus$getUpgradeInventory().clear();
    }
}
