package me.myogoo.myotus.menu;

import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import appeng.api.inventories.InternalInventory;
import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.terminal.TerminalModuleContainer;
import me.myogoo.myotus.config.MyotusServerConfig;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Internal host-owned container registry. */
public final class TerminalModuleContainerManager {
    private final Supplier<AppEngInternalInventory> inventorySupplier;
    private final Runnable saveHost;
    private final BooleanSupplier isClientSide;
    private final IntSupplier activeSlots;
    private final Map<Item, LiveModuleContainer> containers = new HashMap<>();

    public TerminalModuleContainerManager(Supplier<AppEngInternalInventory> inventorySupplier, Runnable saveHost,
            BooleanSupplier isClientSide) {
        this(inventorySupplier, saveHost, isClientSide, () -> MyotusServerConfig.SERVER.terminalUpgradeSlots.get());
    }

    public TerminalModuleContainerManager(Supplier<AppEngInternalInventory> inventorySupplier, Runnable saveHost,
            BooleanSupplier isClientSide, IntSupplier activeSlots) {
        this.inventorySupplier = inventorySupplier;
        this.saveHost = saveHost;
        this.isClientSide = isClientSide;
        this.activeSlots = activeSlots;
    }

    TerminalModuleContainer getOrCreate(Item card, int size) {
        Objects.requireNonNull(card, "moduleCard");
        ModuleContainerSize.validate(size);
        LiveModuleContainer existing = containers.get(card);
        if (existing != null && existing.getContainerSize() != size) {
            throw new IllegalArgumentException("Container size does not match existing container");
        }
        LiveModuleContainer result = containers.computeIfAbsent(card, ignored -> new LiveModuleContainer(card, size));
        result.sync();
        return result;
    }

    public void syncWithInventory() {
        for (LiveModuleContainer container : List.copyOf(containers.values())) container.sync();
    }

    public static InternalInventoryHost observingHost(InternalInventoryHost delegate, Runnable onChange) {
        return new InternalInventoryHost() {
            @Override public void saveChanges() { delegate.saveChanges(); }
            @Override public boolean isClientSide() { return delegate.isClientSide(); }
            @Override public void onChangeInventory(InternalInventory inventory, int slot) {
                delegate.onChangeInventory(inventory, slot);
                onChange.run();
            }
        };
    }

    private final class LiveModuleContainer implements TerminalModuleContainer {
        private final Item card;
        private final NonNullList<ItemStack> items;
        private final List<Runnable> listeners = new ArrayList<>();
        private int boundSlot = -1;
        private ItemStack boundStack = ItemStack.EMPTY;
        private CompoundTag storedSnapshot;
        private long revision;
        private boolean syncing;

        private LiveModuleContainer(Item card, int size) {
            this.card = card;
            this.items = NonNullList.withSize(size, ItemStack.EMPTY);
        }

        private void sync() {
            if (syncing) return;
            AppEngInternalInventory inventory = inventorySupplier.get();
            int found = -1;
            ItemStack stack = ItemStack.EMPTY;
            int limit = Math.min(inventory.size(), activeSlots.getAsInt());
            if (TerminalUpgradeHelper.isVisibleUpgradeCard(card)) {
                for (int i = 0; i < limit; i++) {
                    ItemStack candidate = inventory.getStackInSlot(i);
                    if (candidate.is(card)) { found = i; stack = candidate; break; }
                }
            }
            CompoundTag stored = storedData(stack);
            if (found == boundSlot && stack == boundStack && Objects.equals(stored, storedSnapshot)) return;
            syncing = true;
            try {
                boundSlot = found;
                boundStack = stack;
                TerminalModuleContainerCodec.read(stack, items);
                storedSnapshot = stored;
            } finally {
                syncing = false;
            }
            changed();
        }

        private void changed() {
            revision++;
            for (Runnable listener : List.copyOf(listeners)) {
                try {
                    listener.run();
                } catch (RuntimeException e) {
                    // A listener can run before AE2 persists the upgrade inventory.
                    Myotus.LOGGER.error("Terminal module container listener failed for {}",
                            BuiltInRegistries.ITEM.getKey(card), e);
                }
            }
        }

        private CompoundTag storedData(ItemStack stack) {
            return !stack.isEmpty() && stack.hasTag()
                    && stack.getTag().contains("myotus_module_container", Tag.TAG_COMPOUND)
                    ? stack.getTag().getCompound("myotus_module_container").copy() : null;
        }

        @Override public AutoCloseable addChangeListener(Runnable listener) {
            listeners.add(Objects.requireNonNull(listener, "listener"));
            return () -> listeners.remove(listener);
        }
        @Override public long getRevision() { return revision; }
        @Override public boolean isCardBound() { return !isClientSide.getAsBoolean() && boundSlot != -1; }
        @Override public int getContainerSize() { return items.size(); }
        @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
        @Override public ItemStack getItem(int slot) { return items.get(slot); }
        @Override public ItemStack removeItem(int slot, int amount) {
            ItemStack result = ContainerHelper.removeItem(items, slot, amount);
            if (!result.isEmpty()) setChanged();
            return result;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) {
            ItemStack result = ContainerHelper.takeItem(items, slot);
            if (!result.isEmpty()) setChanged();
            return result;
        }
        @Override public void setItem(int slot, ItemStack stack) { items.set(slot, stack); setChanged(); }
        @Override public void clearContent() { items.replaceAll(ignored -> ItemStack.EMPTY); setChanged(); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) {
            return (isClientSide.getAsBoolean() || isCardBound()) && !TerminalModuleContainerCodec.hasStoredItems(stack);
        }
        @Override public void setChanged() {
            if (syncing) return;
            if (!isClientSide.getAsBoolean()) {
                AppEngInternalInventory inventory = inventorySupplier.get();
                if (boundSlot != -1 && (inventory.getStackInSlot(boundSlot) != boundStack
                        || boundStack.isEmpty() || !boundStack.is(card))) {
                    sync();
                    return;
                }
                if (boundSlot == -1) {
                    items.replaceAll(ignored -> ItemStack.EMPTY);
                } else {
                    syncing = true;
                    try {
                        TerminalModuleContainerCodec.write(boundStack, items);
                        storedSnapshot = storedData(boundStack);
                        saveHost.run();
                    } finally {
                        syncing = false;
                    }
                }
            }
            changed();
        }
    }
}
