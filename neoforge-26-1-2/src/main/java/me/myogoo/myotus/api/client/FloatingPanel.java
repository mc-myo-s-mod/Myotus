package me.myogoo.myotus.api.client;

import java.util.List;

import me.myogoo.myotus.config.MyotusConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Client-only, slotless overlay for an ordinary container screen. Create a fresh instance
 * per attachment. Bounds, obstacles, pointer callbacks and rendering are in absolute GUI
 * pixels. Draw inside bounds(); the front panel owns the pointer and tooltip.
 *
 * @see FloatingPanels#attach
 */
public abstract class FloatingPanel extends PanelState {
    static final Positions SAVED = Positions.in(FMLPaths.CONFIGDIR.get());

    protected FloatingPanel(PanelPlacement placement) {
        super(placement, new PanelMovement(0, 0, MyotusConfig.CLIENT.animatePanelMovement::get,
                System::nanoTime, MyotusConfig.CLIENT.snapPanelMovement::get), SAVED);
    }

    protected FloatingPanel(int width, int height) {
        this(PanelPlacement.fixed(width, height));
    }

    /** Override to replace the default frame. */
    protected void renderBackground(GuiGraphicsExtractor graphics) {
        drawFrame(graphics, bounds());
    }

    public static void drawFrame(GuiGraphicsExtractor graphics, PanelRect bounds) {
        if (bounds.width() >= 10 && bounds.height() >= 10) {
            PanelDrawing.frame(graphics, new Rect2i(bounds.x(), bounds.y(), bounds.width(), bounds.height()), null);
        }
    }

    /** Non-hovered panels receive off-screen mouse coordinates. */
    protected abstract void renderContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick);

    /** A left click on the tab requests expansion. */
    protected void renderCollapsed(GuiGraphicsExtractor graphics) {
        var r = bounds();
        drawFrame(graphics, r);
        graphics.text(Minecraft.getInstance().font, "+", r.x() + r.width() / 2 - 3,
                r.y() + r.height() / 2 - 4, 0xff404040, false);
    }

    protected List<Component> tooltip(int mouseX, int mouseY) { return List.of(); }

    final void draw(GuiGraphicsExtractor graphics, int x, int y, float partialTick, boolean hovered) {
        PanelDrawing.draw(graphics, movement, hovered && !isCollapsed() && !isMoving() && canStartDrag(x, y), () -> {
            if (isCollapsed()) {
                renderCollapsed(graphics);
            } else {
                renderBackground(graphics);
                renderContent(graphics, hovered ? x : -10000, hovered ? y : -10000, partialTick);
            }
        });
    }
}
