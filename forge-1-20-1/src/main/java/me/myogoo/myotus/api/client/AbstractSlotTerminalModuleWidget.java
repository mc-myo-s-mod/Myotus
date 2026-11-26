package me.myogoo.myotus.api.client;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

import appeng.client.Point;
import appeng.menu.SlotSemantic;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.config.MyotusClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

/** Shared native-slot ownership, visibility and layered rendering for terminal modules. */
public abstract class AbstractSlotTerminalModuleWidget extends AbstractTerminalModuleWidget {
    private final List<Slot> slots;

    protected AbstractSlotTerminalModuleWidget(MEStorageMenu menu, SlotSemantic semantic, int width, int height) {
        this(menu, semantic, width, height, (TerminalModulePositionStore) null);
    }

    protected AbstractSlotTerminalModuleWidget(MEStorageMenu menu, SlotSemantic semantic, int width, int height,
            @Nullable TerminalModulePositionStore store) {
        this(menu, semantic, width, height, store, null, null, null);
    }

    protected AbstractSlotTerminalModuleWidget(MEStorageMenu menu, SlotSemantic semantic, int width, int height,
            @Nullable TerminalModulePositionStore store, @Nullable BooleanSupplier animate,
            @Nullable LongSupplier nanoTime, @Nullable BooleanSupplier snap) {
        super(width, height, store, animate == null ? () -> MyotusClientConfig.CLIENT.animatePanelMovement.get() : animate,
                nanoTime == null ? System::nanoTime : nanoTime,
                snap == null ? () -> MyotusClientConfig.CLIENT.snapPanelMovement.get() : snap);
        slots = List.copyOf(menu.getSlots(semantic));
    }

    @Deprecated
    protected AbstractSlotTerminalModuleWidget(MEStorageMenu menu, SlotSemantic semantic, int width, int height,
            @Nullable ForgeConfigSpec.ConfigValue<List<Integer>> savedPosition, BooleanSupplier animate,
            LongSupplier nanoTime, BooleanSupplier snap) {
        super(width, height, savedPosition, animate, nanoTime, snap);
        slots = List.copyOf(menu.getSlots(semantic));
    }

    @Override
    public final boolean ownsSlot(Slot slot) { return slots.contains(slot); }

    protected final List<Slot> getSlots() { return slots; }

    @Override
    protected final void updateContent() {
        for (Slot slot : slots) slot.x = slot.y = -10000;
        if (isVisible()) updateSlotPositions();
        for (Slot slot : slots) if (!isVisible() || !slot.isActive()) slot.x = slot.y = -10000;
    }

    protected List<Slot> visibleSlots() { return slots; }

    protected abstract void updateSlotPositions();

    @Override
    protected void renderContent(GuiGraphics graphics, Point mouse, float layerHeight,
            Consumer<Slot> renderSlot, Consumer<Slot> renderHighlight) {
        graphics.pose().pushPose();
        try {
            graphics.pose().scale(1, 1, layerHeight / 1000);
            for (Slot slot : visibleSlots()) if (slot.isActive()) renderSlot.accept(slot);
            graphics.flush();
        } finally { graphics.pose().popPose(); }
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(0, 0, layerHeight * .4f);
            for (Slot slot : visibleSlots()) if (slot.isActive()) renderHighlight.accept(slot);
            graphics.flush();
        } finally { graphics.pose().popPose(); }
    }

    @Override
    protected boolean onContentMouseDown(Point mouse, int button) {
        for (Slot slot : visibleSlots()) {
            if (slot.isActive() && mouse.getX() >= slot.x && mouse.getX() < slot.x + 16
                    && mouse.getY() >= slot.y && mouse.getY() < slot.y + 16) {
                return false;
            }
        }
        return true;
    }
}
