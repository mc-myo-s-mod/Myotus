package me.myogoo.myotus.mixin.ae2;

import appeng.api.storage.ITerminalHost;
import appeng.menu.AEBaseMenu;
import appeng.menu.me.common.MEStorageMenu;
import appeng.menu.slot.AppEngSlot;
import appeng.menu.slot.RestrictedInputSlot;
import appeng.util.inv.AppEngInternalInventory;
import me.myogoo.myotus.config.MyotusServerConfig;
import me.myogoo.myotus.menu.MyoSlotSemantics;
import me.myogoo.myotus.menu.PlayerUpgradeContainer;
import me.myogoo.myotus.menu.TerminalUpgradeHost;
import me.myogoo.myotus.menu.TerminalModuleMenu;
import me.myogoo.myotus.menu.TerminalCardLifecycle;
import me.myogoo.myotus.menu.TerminalModuleLifecycleBridge;
import me.myogoo.myotus.menu.TerminalModuleSlots;
import me.myogoo.myotus.menu.TerminalModuleContainerManager;
import me.myogoo.myotus.menu.TerminalUpgradeSlotFilter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MEStorageMenu.class, remap = false)
public abstract class MEStorageMenuMixin extends AEBaseMenu implements TerminalModuleMenu, TerminalModuleLifecycleBridge {

    @Unique
    private final TerminalModuleSlots.State myotus$moduleSlots = new TerminalModuleSlots.State();

    @Override
    public TerminalModuleSlots.State myotus$getModuleSlots() {
        return myotus$moduleSlots;
    }

    @Unique
    private final TerminalCardLifecycle.State myotus$cardLifecycle = new TerminalCardLifecycle.State();

    @Unique
    private long myotus$lastUpgradeTick = Long.MIN_VALUE;

    @Unique
    private boolean myotus$upgradeLifecycleStarted;

    @Override
    public boolean myotus$prepareTerminalClose() {
        return TerminalCardLifecycle.prepareTerminalClose((MEStorageMenu) (Object) this, myotus$cardLifecycle);
    }

    @Override
    public void myotus$dispatchTerminalClose() {
        TerminalCardLifecycle.dispatchMenuClose((MEStorageMenu) (Object) this, myotus$cardLifecycle);
    }

    private MEStorageMenuMixin(MenuType<?> menuType, int id, Inventory playerInventory, Object host) {
        super(menuType, id, playerInventory, host);
    }

    @Inject(method = "<init>(Lnet/minecraft/world/inventory/MenuType;ILnet/minecraft/world/entity/player/Inventory;Lappeng/api/storage/ITerminalHost;Z)V", at = @At("TAIL"))
    private void myotus$ensureSidePanelSlots(MenuType<?> menuType, int id, Inventory ip, ITerminalHost host,
            boolean bindInventory, CallbackInfo ci) {
        if (this.getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT).isEmpty()) {
            myotus$addCustomUpgradeSlots(host);
        }
    }

    @Inject(method = "broadcastChanges", remap = true, at = @At("HEAD"), cancellable = true)
    private void myotus$onBroadcastChanges(CallbackInfo ci) {
        TerminalModuleSlots.syncContainers((MEStorageMenu) (Object) this);
        if (this.getPlayer().level().isClientSide()) {
            return;
        }

        if (!TerminalModuleSlots.isLayoutValid((MEStorageMenu) (Object) this)) {
            // Slot IDs stay fixed while open; reopen after a module changes its native slot layout.
            getPlayer().closeContainer();
            ci.cancel();
            return;
        }

        MEStorageMenu menu = (MEStorageMenu) (Object) this;
        if (!myotus$upgradeLifecycleStarted) {
            myotus$upgradeLifecycleStarted = true;
            TerminalCardLifecycle.dispatchUpgradeOpen(menu, myotus$cardLifecycle);
        } else {
            TerminalCardLifecycle.checkUpgradeSlotChanges(menu, myotus$cardLifecycle);
        }

        long gameTime = this.getPlayer().level().getGameTime();
        if (myotus$lastUpgradeTick == gameTime) {
            return;
        }
        myotus$lastUpgradeTick = gameTime;
        TerminalCardLifecycle.dispatchUpgradeTick(menu, myotus$cardLifecycle);
    }

    @Unique
    private void myotus$addCustomUpgradeSlots(ITerminalHost host) {
        // Placed terminal parts keep upgrades in the part NBT so AE2 can drop them when removed.
        // Item-backed terminals keep the previous per-player storage.
        AppEngInternalInventory upgradeInv;
        TerminalModuleContainerManager containers;
        if (host instanceof TerminalUpgradeHost upgradeHost) {
            upgradeInv = upgradeHost.myotus$getUpgradeInventory();
            containers = upgradeHost.myotus$getModuleContainerManager();
        } else {
            upgradeInv = (this.getPlayer() instanceof ServerPlayer serverPlayer)
                    ? new PlayerUpgradeContainer(serverPlayer, host)
                    : new AppEngInternalInventory(null, PlayerUpgradeContainer.SIZE, 1,
                            TerminalUpgradeSlotFilter.INSTANCE);
            containers = upgradeInv instanceof PlayerUpgradeContainer playerUpgrades
                    ? playerUpgrades.getModuleContainerManager()
                    : new TerminalModuleContainerManager(() -> upgradeInv, () -> {}, () -> true);
        }
        TerminalModuleSlots.setContainerManager((MEStorageMenu) (Object) this, containers);

        int slotCount = Math.min(MyotusServerConfig.SERVER.terminalUpgradeSlots.get(), upgradeInv.size());
        for (int i = 0; i < slotCount; i++) {
            var slot = new AppEngSlot(upgradeInv, i);
            slot.setIcon(RestrictedInputSlot.PlacableItemType.UPGRADES.icon);
            slot.setNotDraggable();
            this.addSlot(slot, MyoSlotSemantics.MYO_UPGRADE_SLOT);
        }
    }


}
