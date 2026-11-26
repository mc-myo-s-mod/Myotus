package me.myogoo.myotus.menu;

/** Internal bridge used before dispatching terminal close callbacks. */
public interface TerminalModuleLifecycleBridge {
    boolean myotus$prepareTerminalClose();
    void myotus$dispatchTerminalClose();
}
