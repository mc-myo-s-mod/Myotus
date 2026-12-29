package me.myogoo.myotus.api.client;

import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.TextureTransform;
import me.myogoo.myotus.config.MyotusConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/** Frame, drag feedback and animation shared by screen and terminal adapters. */
final class PanelDrawing {
    private static final Blitter PANEL_FRAME = Blitter.texture("guis/extra_panels.png", 128, 128);

    private PanelDrawing() {}

    static void frame(GuiGraphicsExtractor graphics, Rect2i bounds, @Nullable Component title) {
        Objects.requireNonNull(graphics, "graphics");
        Objects.requireNonNull(bounds, "bounds");
        int left = bounds.getX(), top = bounds.getY();
        int width = bounds.getWidth(), height = bounds.getHeight();
        if (width < 10 || height < 10) {
            throw new IllegalArgumentException("Panel frame requires at least 10x10 bounds");
        }
        PANEL_FRAME.src(2, 2, 1, 1).dest(left + 5, top + 5, width - 10, height - 10).blit(graphics);
        PANEL_FRAME.src(1, 0, 16, 5).dest(left + 5, top, width - 10, 5).blit(graphics);
        PANEL_FRAME.src(1, 22, 16, 5).dest(left + 5, top + height - 5, width - 10, 5).blit(graphics);
        PANEL_FRAME.src(17, 5, 5, 18).dest(left + width - 5, top + 5, 5, height - 10).blit(graphics);
        PANEL_FRAME.copy().transform(TextureTransform.MIRROR_H).dest(left, top + 5, 5, height - 10).blit(graphics);
        PANEL_FRAME.src(17, 0, 5, 5).dest(left + width - 5, top).blit(graphics);
        PANEL_FRAME.copy().transform(TextureTransform.MIRROR_H).dest(left, top).blit(graphics);
        PANEL_FRAME.src(17, 22, 5, 5).dest(left + width - 5, top + height - 5).blit(graphics);
        PANEL_FRAME.copy().transform(TextureTransform.MIRROR_H).dest(left, top + height - 5).blit(graphics);
        if (width > 18) {
            graphics.fill(left + 9, top + 2, left + width - 9, top + 3, 0xff777787);
            graphics.fill(left + 9, top + 3, left + width - 9, top + 4, 0xffeeeeff);
        }
        if (title != null && width > 12) {
            var font = Minecraft.getInstance().font;
            graphics.text(font, font.substrByWidth(title, width - 12).getString(),
                    left + 6, top + 7, 0xff404040, false);
        }
    }

    /** Draws the standard 18x18 AE2 slot frame centered behind {@code slot}. */
    static void slot(GuiGraphicsExtractor graphics, Slot slot) {
        Objects.requireNonNull(graphics, "graphics");
        Objects.requireNonNull(slot, "slot");
        PANEL_FRAME.src(0, 5, 18, 18).dest(slot.x - 1, slot.y - 1).blit(graphics);
    }

    static void draw(GuiGraphicsExtractor graphics, PanelMovement state, boolean hoverHandle, Runnable contents) {
        boolean dragging = graphics != null && state.isDragging();
        boolean showHighlights = graphics != null && state.shouldHighlightHandle(hoverHandle) && highlightsEnabled();
        boolean animate = graphics != null && state.animateFrame();
        long now = animate ? state.nanoTime.getAsLong() : 0;
        var motion = state.motion;
        var bounds = state.bounds();
        if (showHighlights && dragging && state.dropPreviewPosition != null) {
            var target = state.dropPreviewPosition;
            float weight = animate ? motion.preview(target.x(), target.y(), now) : 1;
            if (weight < 1) preview(graphics, bounds, motion.previousX(), motion.previousY(), 1 - weight);
            if (weight > 0) preview(graphics, bounds, target.x(), target.y(), weight);
        }
        float dx = animate ? motion.offsetX(now) : 0;
        float dy = animate ? motion.offsetY(now) : 0;
        float lift = dragging ? 1f : (animate ? motion.remainingLift(now) : 0f);
        boolean translated = lift > 0 || dx != 0 || dy != 0;
        if (translated) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(dx, dy);
        }
        try {
            if (lift > 0) {
                graphics.fill(bounds.x() - 1, bounds.y(), bounds.right() + 3, bounds.bottom() + 4,
                        Math.round(0x20 * lift) << 24);
                graphics.fill(bounds.x(), bounds.y() + 1, bounds.right() + 2, bounds.bottom() + 3,
                        Math.round(0x38 * lift) << 24);
                graphics.pose().translate(0, -lift);
            }
            contents.run();
            if (graphics != null) highlight(graphics, state, showHighlights);
        } finally {
            if (translated) graphics.pose().popMatrix();
        }
    }

    private static void preview(GuiGraphicsExtractor graphics, PanelRect bounds, int px, int py, float opacity) {
        int width = bounds.width(), height = bounds.height();
        graphics.fill(px, py, px + width, py + height, TerminalPanelMotion.previewColor(0x26, opacity));
        drawOutline(graphics, px, py, width, height, TerminalPanelMotion.previewColor(0xaa, opacity));
    }

    private static boolean highlightsEnabled() {
        var config = MyotusConfig.CLIENT;
        return config.get().isLoaded() ? config.highlightPanelHandle.get() : config.highlightPanelHandle.getDefault();
    }

    private static void highlight(GuiGraphicsExtractor graphics, PanelMovement state, boolean showHighlights) {
        var bounds = state.bounds();
        int bx = bounds.x(), by = bounds.y(), bw = bounds.width(), bh = bounds.height();
        if (bw > 18 && showHighlights) {
            graphics.fill(bx + 9, by + 2, bx + bw - 9, by + 3, 0xff55b6e8);
            graphics.fill(bx + 9, by + 3, bx + bw - 9, by + 4, 0xffd2f2ff);
        }
        if (state.isDragging() && state.dropPreviewPosition != null) {
            if (showHighlights) drawOutline(graphics, bx, by, bw, bh, 0xccff5555);
        } else if (state.isDragging()) {
            if (state.snappedEdgeX != 0) {
                int edge = state.snappedEdgeX < 0 ? bx : bx + bw - 1;
                graphics.fill(edge, by, edge + 1, by + bh, 0xaa63c5ff);
            }
            if (state.snappedEdgeY != 0) {
                int edge = state.snappedEdgeY < 0 ? by : by + bh - 1;
                graphics.fill(bx, edge, bx + bw, edge + 1, 0xaa63c5ff);
            }
        }
    }

    private static void drawOutline(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y, x + 1, y + height, color);
        graphics.fill(x + width - 1, y, x + width, y + height, color);
    }

}
