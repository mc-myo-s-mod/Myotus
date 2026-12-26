package me.myogoo.myotus.client.compat;

import java.util.Collection;

import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.client.FloatingPanels;
import me.myogoo.myotus.client.JeiTerminalModuleTransfers;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

/** Panel exclusions and read-only lookup of JEI's native recipe handlers. */
@JeiPlugin
public final class FloatingPanelJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return Myotus.makeId("floating_panels");
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        var manager = runtime.getRecipeTransferManager();
        JeiTerminalModuleTransfers.setNativeHandlerLookup(
                (menu, category) -> manager.getRecipeTransferHandler(menu, category).isPresent());
    }

    @Override
    public void onRuntimeUnavailable() {
        JeiTerminalModuleTransfers.setNativeHandlerLookup(null);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override
            public Collection<Rect2i> getGuiExtraAreas() {
                return FloatingPanels.exclusionAreas(Minecraft.getInstance().screen);
            }
        });
    }
}
