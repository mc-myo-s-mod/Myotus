package me.myogoo.myotus.client;

import appeng.client.Point;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.widgets.Scrollbar;
import me.myogoo.myotus.Myotus;
import net.minecraft.client.gui.GuiGraphics;

/** AE2 scroll behavior with the Myotus handle and a pixel-aligned, five-row track. */
public final class TerminalScrollbar extends Scrollbar {
    public static final int WIDTH = 7;
    private static final int TRACK_HEIGHT = 90;
    private static final Blitter TRACK = Blitter.texture(
            Myotus.makeId("textures/gui/terminal_upgrade_scroll_track.png"), WIDTH, TRACK_HEIGHT);

    public TerminalScrollbar() {
        super(createStyle());
        setCaptureMouseWheel(false);
    }

    private static Style createStyle() {
        var texture = Myotus.makeId("textures/gui/terminal_upgrade_scroll_handle.png");
        var handle = Blitter.texture(texture, WIDTH, 15).src(0, 0, WIDTH, 15);
        return new Style(WIDTH, 15, texture, handle, handle);
    }

    public void drawTrack(GuiGraphics graphics, Point origin) {
        var track = getBounds();
        int x = origin.getX() + track.getX();
        int y = origin.getY() + track.getY() - 1;
        int height = track.getHeight() + 2;
        // Preserve the bottom cap instead of scaling it away on short terminals.
        TRACK.src(0, 0, WIDTH, height - 1).dest(x, y).blit(graphics);
        TRACK.src(0, TRACK_HEIGHT - 1, WIDTH, 1).dest(x, y + height - 1).blit(graphics);
    }
}
