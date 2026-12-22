package me.myogoo.myotus.api.client;

import appeng.client.gui.AEBaseScreen;
import appeng.menu.SlotSemantic;
import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.api.ITerminalModuleCard;
import me.myogoo.myotus.api.MyotusAPI;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TerminalModuleContextTest {
    @Test
    void bindsTheMenuAndUsesOnlyTheRegisteredSemantic() {
        var menu = mock(MEStorageMenu.class);
        var screen = mock(AEBaseScreen.class);
        doReturn(menu).when(screen).getMenu();
        var stack = mock(ItemStack.class);
        var semantic = mock(SlotSemantic.class);
        var slotted = new TerminalModuleContext(screen, menu, stack, Optional.of(semantic));
        assertSame(menu, slotted.menu());
        assertSame(semantic, slotted.requireSemantic());
        var panel = new TerminalModuleContext(screen, menu, stack, Optional.empty());
        assertThrows(IllegalStateException.class, panel::requireSemantic);
        assertThrows(IllegalArgumentException.class,
                () -> new TerminalModuleContext(screen, mock(MEStorageMenu.class), stack, Optional.empty()));
    }

    @Test
    void aModuleCannotSkipCommonSetupOrUseTheUpgradeWidgetPath() {
        var card = mock(Item.class, withSettings().extraInterfaces(ITerminalModuleCard.class));
        assertThrows(IllegalStateException.class, () -> MyotusAPI.Client.registerTerminalModule(card, ctx -> fail()));
        assertThrows(IllegalArgumentException.class,
                () -> MyotusAPI.Client.registerTerminalModule(card, (screen, stack) -> fail()));
    }
}
