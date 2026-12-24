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
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;

public final class TerminalModuleContainerManager {
    private final AppEngInternalInventory inventory;
    private final Runnable saveHost;
    private final BooleanSupplier isClientSide;
    private final IntSupplier activeSlots;
    private final Map<Item, LiveModuleContainer> containers = new HashMap<>();

    public TerminalModuleContainerManager(AppEngInternalInventory inventory, Runnable saveHost,
            BooleanSupplier isClientSide, IntSupplier activeSlots) {
        this.inventory = inventory;
        this.saveHost = saveHost;
        this.isClientSide = isClientSide;
        this.activeSlots = activeSlots;
    }

    public TerminalModuleContainer getOrCreate(Item card, int size) {
        Objects.requireNonNull(card, "moduleCard");
        ModuleContainerSize.validate(size);
        LiveModuleContainer existing = containers.get(card);
        if (existing != null && existing.getContainerSize() != size)
            throw new IllegalArgumentException("Container size differs from existing container");
        if (existing == null) {
            existing = new LiveModuleContainer(card, size);
            containers.put(card, existing);
        }
        syncWithInventory();
        return existing;
    }

    public void syncWithInventory() {
        if (isClientSide.getAsBoolean()) return;
        for (LiveModuleContainer container : List.copyOf(containers.values())) {
            int found = -1;
            if (TerminalUpgradeHelper.isVisibleUpgradeCard(container.card)) {
                for (int i = 0; i < Math.min(inventory.size(), activeSlots.getAsInt()); i++) {
                    if (inventory.getStackInSlot(i).is(container.card)) { found = i; break; }
                }
            }
            ItemStack stack = found < 0 ? ItemStack.EMPTY : inventory.getStackInSlot(found);
            ItemContainerContents stored = stack.isEmpty() ? null : stack.get(DataComponents.CONTAINER);
            if (found != container.boundSlot || stack != container.boundStack
                    || !Objects.equals(stored, container.storedSnapshot)) {
                container.boundSlot = found;
                container.boundStack = stack;
                container.storedSnapshot = stored;
                TerminalModuleContainerCodec.read(stack, container.items);
                container.changed();
            }
        }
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
            items = NonNullList.withSize(size, ItemStack.EMPTY);
        }

        @Override public int getContainerSize() { return items.size(); }
        @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
        @Override public ItemStack getItem(int slot) { return items.get(slot); }
        @Override public ItemStack removeItem(int slot, int amount) {
            ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
            if (!removed.isEmpty()) setChanged();
            return removed;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) {
            ItemStack removed = ContainerHelper.takeItem(items, slot);
            if (!removed.isEmpty()) setChanged();
            return removed;
        }
        @Override public void setItem(int slot, ItemStack stack) { items.set(slot, stack); setChanged(); }
        @Override public void clearContent() { items.replaceAll(ignored -> ItemStack.EMPTY); setChanged(); }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) {
            return (isClientSide.getAsBoolean() || isCardBound()) && !TerminalModuleContainerCodec.hasStoredItems(stack);
        }
        @Override public AutoCloseable addChangeListener(Runnable listener) {
            listeners.add(Objects.requireNonNull(listener, "listener"));
            return () -> listeners.remove(listener);
        }
        @Override public long getRevision() { return revision; }
        @Override public boolean isCardBound() { return !isClientSide.getAsBoolean() && boundSlot >= 0; }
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
