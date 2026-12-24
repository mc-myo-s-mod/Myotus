package me.myogoo.myotus.menu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import appeng.util.inv.AppEngInternalInventory;
import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.terminal.TerminalModuleContainer;
import me.myogoo.myotus.config.MyotusConfig;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;

/** Internal host state shared by all menus viewing the same upgrade inventory. */
public final class TerminalModuleContainerManager {
    private final AppEngInternalInventory inventory;
    private final Runnable saveHost;
    private final BooleanSupplier isClientSide;
    private final IntSupplier activeSlots;
    private final Map<Item, LiveModuleContainer> containers = new HashMap<>();

    public TerminalModuleContainerManager(AppEngInternalInventory inventory, Runnable saveHost, BooleanSupplier isClientSide) {
        this(inventory, saveHost, isClientSide, MyotusConfig.SERVER.terminalUpgradeSlots::get);
    }

    public TerminalModuleContainerManager(AppEngInternalInventory inventory, Runnable saveHost, BooleanSupplier isClientSide, IntSupplier activeSlots) {
        this.inventory = inventory;
        this.saveHost = saveHost;
        this.isClientSide = isClientSide;
        this.activeSlots = activeSlots;
    }

    public TerminalModuleContainer getOrCreate(Item card, int size) {
        Objects.requireNonNull(card, "moduleCard");
        ModuleContainerSize.validate(size);
        var existing = containers.get(card);
        if (existing != null && existing.getContainerSize() != size) {
            throw new IllegalArgumentException("Container size differs for module card");
        }
        if (existing == null) {
            existing = new LiveModuleContainer(card, size);
            containers.put(card, existing);
        }
        syncWithInventory();
        return existing;
    }

    public void syncWithInventory() {
        for (var container : List.copyOf(containers.values())) container.sync();
    }

    private final class LiveModuleContainer implements TerminalModuleContainer {
        private final Item card;
        private final NonNullList<ItemStack> items;
        private final List<Runnable> listeners = new ArrayList<>();
        private int boundSlot = -1;
        private ItemStack boundStack = ItemStack.EMPTY;
        private @Nullable ItemContainerContents storedSnapshot;
        private long revision;
        private boolean syncing;

        private LiveModuleContainer(Item card, int size) {
            this.card = card;
            this.items = NonNullList.withSize(size, ItemStack.EMPTY);
        }

        private void sync() {
            int found = -1;
            if (!isClientSide.getAsBoolean() && TerminalUpgradeHelper.isVisibleUpgradeCard(card)) {
                int limit = Math.min(inventory.size(), activeSlots.getAsInt());
                for (int i = 0; i < limit; i++) {
                    if (inventory.getStackInSlot(i).is(card)) { found = i; break; }
                }
            }
            ItemStack stack = found < 0 ? ItemStack.EMPTY : inventory.getStackInSlot(found);
            ItemContainerContents stored = stack.isEmpty() ? null : stack.get(DataComponents.CONTAINER);
            if (found != boundSlot || stack != boundStack || !Objects.equals(stored, storedSnapshot)) {
                boundSlot = found;
                boundStack = stack;
                storedSnapshot = stored;
                TerminalModuleContainerCodec.read(stack, items);
                changed();
            }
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

        @Override public AutoCloseable addChangeListener(Runnable listener) {
            listeners.add(Objects.requireNonNull(listener, "listener"));
            return () -> listeners.remove(listener);
        }
        @Override public long getRevision() { return revision; }
        @Override public boolean isCardBound() { return boundSlot != -1; }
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
            if (isClientSide.getAsBoolean()) { changed(); return; }
            if (boundSlot != -1) {
                if (inventory.getStackInSlot(boundSlot) != boundStack || boundStack.isEmpty()
                        || boundStack.getItem() != card) {
                    syncWithInventory();
                    return;
                }
                syncing = true;
                try {
                    TerminalModuleContainerCodec.write(boundStack, items);
                    storedSnapshot = boundStack.get(DataComponents.CONTAINER);
                    saveHost.run();
                } finally { syncing = false; }
            } else items.replaceAll(ignored -> ItemStack.EMPTY);
            changed();
        }
    }
}
