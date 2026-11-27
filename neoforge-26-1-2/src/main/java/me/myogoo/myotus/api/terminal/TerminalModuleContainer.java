package me.myogoo.myotus.api.terminal;

import net.minecraft.world.Container;

/** A live module inventory, backed by the installed card on the server. */
public interface TerminalModuleContainer extends Container {
    /** Registers an observer; close the returned handle when it is no longer needed. */
    AutoCloseable addChangeListener(Runnable listener);
    /** Returns the revision of content and card binding changes. */
    long getRevision();
    /** Returns whether an active server-side card currently backs this inventory. */
    boolean isCardBound();
}
