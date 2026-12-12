package me.myogoo.myotus.menu;

import appeng.menu.me.common.MEStorageMenu;
import me.myogoo.myotus.api.ITerminalCard;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.*;

/** Exercises shared card open/tick/removal/close lifecycle and idempotency. */
class TerminalCardLifecycleTest {
    @Test
    void restoredUnavailableCardNeverReceivesOpenTickRemovalOrMenuClose() {
        Fixture fixture = fixture(false);
        TerminalCardLifecycle.dispatchUpgradeOpen(fixture.menu(), fixture.state());
        TerminalCardLifecycle.dispatchUpgradeTick(fixture.menu(), fixture.state());
        fixture.closeMenu();
        fixture.removeCard();
        verify(fixture.card(), never()).onTerminalOpen(any(), any());
        verify(fixture.card(), never()).onTerminalTick(any(), any());
        verify(fixture.card(), never()).onTerminalClose(any(), any());
    }

    @Test
    void availableCardReceivesOpenTickAndRemovalCallbacks() {
        Fixture fixture = fixture(true);
        TerminalCardLifecycle.dispatchUpgradeOpen(fixture.menu(), fixture.state());
        TerminalCardLifecycle.dispatchUpgradeTick(fixture.menu(), fixture.state());
        fixture.removeCard();
        verify(fixture.card()).onTerminalOpen(fixture.menu(), fixture.stack());
        verify(fixture.card()).onTerminalTick(fixture.menu(), fixture.stack());
        verify(fixture.card()).onTerminalClose(fixture.menu(), fixture.stack());
    }

    @Test
    void availableCardReceivesInsertedOpenAndInstalledMenuCloseCallbacks() {
        Fixture fixture = fixture(true);
        TerminalCardLifecycle.checkUpgradeSlotChanges(fixture.menu(), fixture.state());
        fixture.closeMenu();
        verify(fixture.card()).onTerminalOpen(fixture.menu(), fixture.stack());
        verify(fixture.card()).onTerminalClose(fixture.menu(), fixture.stack());
    }

    @Test
    void removalImmediatelyBeforeCloseIsDispatchedExactlyOnce() {
        Fixture fixture = fixture(true);
        TerminalCardLifecycle.dispatchUpgradeOpen(fixture.menu(), fixture.state());
        when(fixture.slot().getItem()).thenReturn(ItemStack.EMPTY);
        fixture.closeMenu();
        fixture.closeMenu();
        verify(fixture.card(), times(1)).onTerminalClose(fixture.menu(), fixture.stack());
    }

    @Test
    void failedCardCloseDoesNotSkipLaterCardsOrRetryOnRepeatedClose() throws Exception {
        Fixture broken = fixture(true);
        Fixture healthy = fixture(true);
        doReturn(List.of(broken.slot(), healthy.slot())).when(broken.menu()).getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT);
        doThrow(new IllegalStateException("injected close failure")).when(broken.card())
                .onTerminalClose(broken.menu(), broken.stack());
        broken.closeMenu();
        broken.closeMenu();
        verify(broken.card()).onTerminalClose(broken.menu(), broken.stack());
        verify(healthy.card()).onTerminalClose(broken.menu(), healthy.stack());
    }

    private static Fixture fixture(boolean available) {
        MEStorageMenu menu = mock(MEStorageMenu.class, withSettings().extraInterfaces(TerminalModuleMenu.class));
        when(((TerminalModuleMenu) menu).myotus$getModuleSlots()).thenReturn(new TerminalModuleSlots.State());
        Item item = mock(Item.class, withSettings().extraInterfaces(ITerminalCard.class));
        ITerminalCard card = (ITerminalCard) item;
        when(card.isAvailable()).thenReturn(available);
        ItemStack stack = mock(ItemStack.class);
        when(stack.getItem()).thenReturn(item);
        when(stack.is(item)).thenReturn(true);
        when(stack.copy()).thenReturn(stack);
        Slot slot = mock(Slot.class);
        when(slot.getItem()).thenReturn(stack);
        doReturn(List.of(slot)).when(menu).getSlots(MyoSlotSemantics.MYO_UPGRADE_SLOT);
        return new Fixture(menu, new TerminalCardLifecycle.State(), slot, stack, card);
    }

    private record Fixture(MEStorageMenu menu, TerminalCardLifecycle.State state, Slot slot,
            ItemStack stack, ITerminalCard card) {
        void removeCard() {
            when(slot.getItem()).thenReturn(ItemStack.EMPTY);
            TerminalCardLifecycle.checkUpgradeSlotChanges(menu, state);
        }

        void closeMenu() {
            TerminalCardLifecycle.dispatchMenuClose(menu, state);
        }
    }
}
