package me.myogoo.myotus.menu;

import appeng.menu.SlotSemantic;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.api.ITerminalModuleCard;
import me.myogoo.myotus.api.terminal.ITerminalModuleProvider;
import me.myogoo.myotus.api.terminal.TerminalModuleContainer;
import me.myogoo.myotus.api.terminal.TerminalModuleSlot;
import me.myogoo.myotus.mixin.ae2.AEBaseMenuAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/** Common registration and permanent native slot groups for terminal module cards. */
public final class TerminalModuleSlots {
    private static final Map<Item, Registration> REGISTRATIONS = new LinkedHashMap<>();
    private static List<Registration> frozenRegistrations;

    private record Registration(Item card, SlotSemantic semantic, ITerminalModuleProvider provider) {}

    public static final class State {
        private boolean initialized;
        private boolean initializing;
        private boolean closed;
        private TerminalModuleContainerManager containers;
        private final IdentityHashMap<Item, Object> moduleStates = new IdentityHashMap<>();
        private final Map<Item, List<Slot>> slots = new IdentityHashMap<>();
        private final Map<Slot, ITerminalModuleProvider> providers = new IdentityHashMap<>();
    }

    private TerminalModuleSlots() {}

    public static void setContainerManager(MEStorageMenu menu, TerminalModuleContainerManager manager) {
        state(menu).containers = Objects.requireNonNull(manager, "manager");
    }

    public static void syncContainers(MEStorageMenu menu) {
        TerminalModuleContainerManager manager = state(menu).containers;
        if (manager != null) manager.syncWithInventory();
    }

    static boolean isClosed(MEStorageMenu menu) {
        return state(menu).closed;
    }

    public static TerminalModuleContainer getOrCreateContainer(MEStorageMenu menu, Item moduleCard, int size) {
        Objects.requireNonNull(menu, "menu");
        Objects.requireNonNull(moduleCard, "moduleCard");
        if (size <= 0) throw new IllegalArgumentException("size must be positive");
        State state = state(menu);
        if (state.closed) throw new IllegalStateException("Menu is closed");
        return Objects.requireNonNull(state.containers, "container manager").getOrCreate(moduleCard, size);
    }

    public static void register(Item card) {
        register(new Registration(card, null, null));
    }

    public static void register(Item card, SlotSemantic semantic, ITerminalModuleProvider provider) {
        register(new Registration(card, Objects.requireNonNull(semantic, "semantic"),
                Objects.requireNonNull(provider, "provider")));
    }

    private static void register(Registration definition) {
        Item card = definition.card();
        requireModuleCard(card);
        if (BuiltInRegistries.ITEM.getResourceKey(card).isEmpty()) {
            throw new IllegalArgumentException("Register the module after its item has been registered");
        }
        if (frozenRegistrations != null) {
            throw new IllegalStateException("Register terminal modules before the first terminal opens");
        }
        if (REGISTRATIONS.containsKey(card)) {
            throw new IllegalArgumentException("Terminal module already registered: " + BuiltInRegistries.ITEM.getKey(card));
        }
        if (definition.semantic() != null && REGISTRATIONS.values().stream()
                .anyMatch(entry -> definition.semantic().equals(entry.semantic()))) {
            throw new IllegalArgumentException("Duplicate terminal module slot semantic: " + definition.semantic());
        }
        REGISTRATIONS.put(card, definition);
    }

    /** Empty means a registered panel without native slots, never a missing common registration. */
    public static Optional<SlotSemantic> registeredSemantic(Item card) {
        requireModuleCard(card);
        Registration definition = REGISTRATIONS.get(card);
        if (definition == null) {
            throw new IllegalStateException("Register the terminal module in common setup first: " + card);
        }
        return Optional.ofNullable(definition.semantic());
    }

    private static List<Registration> registrations() {
        if (frozenRegistrations == null) {
            return REGISTRATIONS.values().stream()
                    .filter(entry -> entry.provider() != null)
                    .sorted(Comparator.comparing(entry -> Objects.requireNonNull(
                            BuiltInRegistries.ITEM.getKey(entry.card()), "registered module item id").toString()))
                    .toList();
        }
        return frozenRegistrations;
    }

    private static State state(MEStorageMenu menu) {
        return ((TerminalModuleMenu) menu).myotus$getModuleSlots();
    }

    private static void requireModuleCard(Item card) {
        Objects.requireNonNull(card, "moduleCard");
        if (!(card instanceof ITerminalModuleCard)) {
            throw new IllegalArgumentException("Expected an ITerminalModuleCard item");
        }
    }

    public static <T> T getOrCreateState(MEStorageMenu menu, Item moduleCard, Class<T> type,
            Function<MEStorageMenu, ? extends T> factory) {
        requireModuleCard(moduleCard);
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(factory, "factory");
        State state = state(menu);
        if (state.closed) throw new IllegalStateException("Menu is closed");
        Object value = state.moduleStates.computeIfAbsent(moduleCard,
                ignored -> type.cast(Objects.requireNonNull(factory.apply(menu), "module state")));
        if (!type.isInstance(value)) {
            throw new IllegalStateException("Module " + moduleCard + " already has state " + value.getClass().getName()
                    + "; requested " + type.getName());
        }
        return type.cast(value);
    }

    public static <T> Optional<T> getState(MEStorageMenu menu, Item moduleCard, Class<T> type) {
        requireModuleCard(moduleCard);
        Objects.requireNonNull(type, "type");
        Object value = state(menu).moduleStates.get(moduleCard);
        return type.isInstance(value) ? Optional.of(type.cast(value)) : Optional.empty();
    }

    public static boolean canTakeItemForPickAll(MEStorageMenu menu, Slot slot, ItemStack carried) {
        ITerminalModuleProvider provider = state(menu).providers.get(slot);
        return provider == null || provider.canTakeItemForPickAll(menu, nativeSlot(slot), carried);
    }

    public static void onMenuClose(MEStorageMenu menu) {
        State state = state(menu);
        if (state.closed) return;
        state.closed = true;
        try {
            registrations().forEach(entry -> TerminalCloseCallbacks.closeProvider(menu, entry.card(), entry.provider()));
        } finally {
            state.moduleStates.clear();
            state.containers = null;
        }
    }

    public static void onClientMenuClose(MEStorageMenu menu) {
        State state = state(menu);
        state.closed = true;
        state.moduleStates.clear();
        state.containers = null;
    }

    /** Runs after the concrete constructor, before contents synchronization, on both sides. */
    public static void initialize(MEStorageMenu menu) {
        State state = state(menu);
        if (state.initialized) return;
        if (state.initializing) throw new IllegalStateException("A module factory reentered menu initialization");
        state.initializing = true;
        try {
            initialize(menu, state);
        } finally {
            state.initializing = false;
        }
    }

    private static void initialize(MEStorageMenu menu, State state) {
        if (frozenRegistrations == null) frozenRegistrations = registrations();
        Map<Slot, Boolean> used = new IdentityHashMap<>();
        menu.slots.forEach(slot -> used.put(slot, true));
        Map<Registration, List<Slot>> prepared = new LinkedHashMap<>();
        for (Registration registration : registrations()) {
            if (!menu.getSlots(registration.semantic()).isEmpty()) {
                throw new IllegalArgumentException("The module slot semantic is already used by this menu");
            }
            List<Slot> managed = new ArrayList<>();
            for (Slot nativeSlot : Objects.requireNonNull(registration.provider().createSlots(menu), "module slots")) {
                Objects.requireNonNull(nativeSlot, "module slot");
                if (used.put(nativeSlot, true) != null) {
                    throw new IllegalArgumentException("A module factory reused a slot in this menu");
                }
                TerminalModuleSlot slot;
                if (nativeSlot instanceof TerminalModuleSlot guarded) {
                    if (guarded.getMenu() != menu || guarded.getModuleCard() != registration.card()
                            || used.put(guarded.getDelegate(), true) != null) {
                        throw new IllegalArgumentException("Module slot owner, card or delegate does not match");
                    }
                    slot = guarded;
                } else {
                    slot = new TerminalModuleSlot(menu, nativeSlot, registration.card());
                }
                managed.add(slot);
            }
            prepared.put(registration, List.copyOf(managed));
        }
        prepared.forEach((registration, slots) -> {
            state.slots.put(registration.card(), slots);
            for (Slot slot : slots) {
                ((AEBaseMenuAccessor) menu).myotus$addModuleSlot(slot, registration.semantic());
                state.providers.put(slot, registration.provider());
            }
        });
        state.initialized = true;
    }

    public static List<Slot> slots(MEStorageMenu menu, Item card) {
        return state(menu).slots.getOrDefault(card, List.of());
    }

    public static boolean isModuleSlot(MEStorageMenu menu, Slot slot) {
        return slot instanceof TerminalModuleSlot guarded && guarded.getMenu() == menu;
    }

    public static Slot nativeSlot(Slot slot) {
        return slot instanceof TerminalModuleSlot guarded ? guarded.getDelegate() : slot;
    }

    public static boolean isInteractionAllowed(MEStorageMenu menu, Slot slot, Player player) {
        return isModuleSlot(menu, slot) && ((TerminalModuleSlot) slot).isInteractionAllowed(player);
    }

    public static void beforeMenuOpen(ServerPlayer player) {
        registrations().forEach(entry -> entry.provider().beforeMenuOpen(player));
    }

    public static boolean isLayoutValid(MEStorageMenu menu) {
        return !state(menu).initialized
                || registrations().stream().allMatch(entry -> entry.provider().isLayoutValid(menu));
    }

    public static ItemStack getCloneStack(MEStorageMenu menu, Slot slot) {
        if (!isInteractionAllowed(menu, slot, menu.getPlayer()) || !slot.mayPickup(menu.getPlayer())) {
            return ItemStack.EMPTY;
        }
        ITerminalModuleProvider provider = state(menu).providers.get(slot);
        if (provider != null) {
            return Objects.requireNonNull(provider.getCloneStack(((TerminalModuleSlot) slot).getDelegate()),
                    "module clone stack");
        }
        ItemStack stack = slot.getItem();
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(stack.getMaxStackSize());
    }
}
