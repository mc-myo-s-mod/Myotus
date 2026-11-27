package me.myogoo.myotus.api.terminal;

import net.minecraft.world.Container;

public interface TerminalModuleContainer extends Container {
    AutoCloseable addChangeListener(Runnable listener);
    long getRevision();
    boolean isCardBound();
}
