package me.myogoo.myotus.api.terminal;

import net.minecraft.world.Container;

/**
 * Live storage backed by an installed terminal module card. Placement rejects stacks containing
 * non-empty Myotus module container data to prevent recursive nesting.
 */
public interface TerminalModuleContainer extends Container {
    /** Registers a content or binding listener; close the handle to unregister it. */
    AutoCloseable addChangeListener(Runnable listener);
    long getRevision();
    /** True when an installed card currently backs this container on the server. */
    boolean isCardBound();
}
