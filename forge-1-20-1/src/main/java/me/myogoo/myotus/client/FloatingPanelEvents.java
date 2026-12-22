package me.myogoo.myotus.client;

import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.client.FloatingPanels;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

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
                0.0, event.getScrollDelta())) {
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
        if (FloatingPanels.charTyped(event.getScreen(), event.getCodePoint(), event.getModifiers())) {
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
