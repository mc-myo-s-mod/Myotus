package me.myogoo.myotus.client;

import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.client.FloatingPanels;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Routes only claimed panel interactions; unrelated container screens keep vanilla behavior. */
@EventBusSubscriber(modid = Myotus.MODID, value = Dist.CLIENT)
public final class FloatingPanelEvents {
    private FloatingPanelEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void init(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            FloatingPanels.init(screen);
        }
    }

    @SubscribeEvent
    public static void close(ScreenEvent.Closing event) {
        FloatingPanels.close(event.getScreen());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeRender(ScreenEvent.Render.Pre event) {
        FloatingPanels.beforeRender(event.getScreen(), event.getMouseX(), event.getMouseY());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            FloatingPanels.render(screen, event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mouseDown(ScreenEvent.MouseButtonPressed.Pre event) {
        if (FloatingPanels.mouseDown(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mouseUp(ScreenEvent.MouseButtonReleased.Pre event) {
        if (FloatingPanels.mouseUp(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mouseDrag(ScreenEvent.MouseDragged.Pre event) {
        if (FloatingPanels.mouseDrag(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getMouseButton())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mouseScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (FloatingPanels.mouseScroll(event.getScreen(), event.getMouseX(), event.getMouseY(),
                event.getScrollDeltaX(), event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (FloatingPanels.keyPressed(event.getScreen(), event.getKeyCode(), event.getScanCode(), event.getModifiers())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (FloatingPanels.keyReleased(event.getScreen(), event.getKeyCode(), event.getScanCode(), event.getModifiers())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void charTyped(ScreenEvent.CharacterTyped.Pre event) {
        // CharacterEvent in 26.1.2 carries a code point, not a modifier mask.
        if (FloatingPanels.charTyped(event.getScreen(), event.getCodePoint(), 0)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tooltip(RenderTooltipEvent.Pre event) {
        if (FloatingPanels.blocksTooltip(Minecraft.getInstance().screen)) {
            event.setCanceled(true);
        }
    }
}
