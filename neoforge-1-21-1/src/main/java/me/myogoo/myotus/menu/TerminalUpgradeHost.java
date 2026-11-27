package me.myogoo.myotus.menu;

import appeng.util.inv.AppEngInternalInventory;

public interface TerminalUpgradeHost {
    AppEngInternalInventory myotus$getUpgradeInventory();
    TerminalModuleContainerManager myotus$getModuleContainerManager();
}
