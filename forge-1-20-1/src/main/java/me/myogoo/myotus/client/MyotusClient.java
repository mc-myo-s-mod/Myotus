package me.myogoo.myotus.client;

import me.myogoo.myotus.Myotus;
import me.myogoo.myotus.api.MyotusAPI;
import me.myogoo.myotus.client.dev.TerminalModuleTestWidget;
import me.myogoo.myotus.init.MyoItems;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = Myotus.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MyotusClient {
    private MyotusClient() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(MyotusConfigTab::initialize);
        if (Myotus.DEV_MODE) {
            event.enqueueWork(() -> MyotusAPI.Client.registerTerminalModule(MyoItems.MYOTUS_UPGRADE_CARD.get(),
                    (screen, stack) -> new TerminalModuleTestWidget()));
        }
        if (ModList.get().isLoaded("inventoryessentials")) {
            event.enqueueWork(InventoryEssentialsIntegration::register);
        }
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KeyBindings.TRANSFER_TO_MODULE);
        event.register(KeyBindings.OPEN_TERMINAL_SETTING);
        event.register(KeyBindings.TOGGLE_UPGRADE_TERMINAL_PANEL);
    }
}
