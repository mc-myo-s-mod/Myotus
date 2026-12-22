package me.myogoo.myotus.api;

/**
 * A terminal card that adds a slot or GUI module, distinct from an upgrade card.
 * Register the card through {@link MyotusAPI#terminalModules()} in common setup, with a slot
 * semantic and provider for native slots, or just the item for a panel-only module.
 * In client setup, supply a {@link me.myogoo.myotus.api.client.TerminalModuleContext} factory
 * to {@link MyotusAPI.Client#registerTerminalModule}. This marker alone makes the card installable.
 */
public interface ITerminalModuleCard extends ITerminalCard {
}
