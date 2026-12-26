package me.myogoo.myotus.client;

import appeng.client.gui.AEBaseScreen;
import appeng.menu.me.common.MEStorageMenu;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JeiTerminalModuleTransfersTest {
    @Test
    void reservesTheButtonOnlyForModuleOnlyRecipesInTheActiveRecipeGui() {
        var client = mock(Minecraft.class);
        var menu = mock(MEStorageMenu.class);
        var terminal = mock(AEBaseScreen.class, withSettings().extraInterfaces(TerminalModuleScreen.class));
        doReturn(menu).when(terminal).getMenu();
        var layout = mock(IRecipeLayoutDrawable.class);
        var recipe = mock(RecipeHolder.class);
        var category = mock(IRecipeCategory.class);
        when(layout.getRecipe()).thenReturn(recipe);
        when(layout.getRecipeCategory()).thenReturn(category);
        var recipes = mock(Screen.class, withSettings().extraInterfaces(IRecipesGui.class));
        try (var minecraft = mockStatic(Minecraft.class);
                var key = mockStatic(TerminalModuleTransferKey.class);
                var router = mockStatic(TerminalModuleRecipeTransfers.class)) {
            minecraft.when(Minecraft::getInstance).thenReturn(client);
            JeiTerminalModuleTransfers.setNativeHandlerLookup((m, c) -> false);
            client.screen = recipes;
            assertNull(JeiTerminalModuleTransfers.moduleHint(terminal, layout), "no compatible card");
            router.when(() -> TerminalModuleRecipeTransfers.hasTarget(terminal, recipe)).thenReturn(true);
            router.clearInvocations();
            var hint = JeiTerminalModuleTransfers.moduleHint(terminal, layout);
            assertNotNull(hint);
            assertEquals(IRecipeTransferError.Type.USER_FACING, hint.getType());
            router.verify(() -> TerminalModuleRecipeTransfers.hasTarget(terminal, recipe));
            router.verifyNoMoreInteractions();
            key.verifyNoInteractions();

            client.screen = terminal;
            assertNull(JeiTerminalModuleTransfers.moduleHint(terminal, layout), "bookmark preview");
            client.screen = recipes;
            JeiTerminalModuleTransfers.setNativeHandlerLookup(null);
            assertNull(JeiTerminalModuleTransfers.moduleHint(terminal, layout), "JEI runtime unloaded");
            JeiTerminalModuleTransfers.setNativeHandlerLookup((m, c) -> m == menu && c == category);
            assertNull(JeiTerminalModuleTransfers.moduleHint(terminal, layout), "native handler wins");
        } finally {
            JeiTerminalModuleTransfers.setNativeHandlerLookup(null);
        }
    }

    @Test
    void legacyJeiUsesActualParentAndIdenticalMenuOnlyForExplicitModuleGesture() {
        var recipes = mock(Screen.class, withSettings().extraInterfaces(IRecipesGui.class));
        var parent = mock(AEBaseScreen.class);
        var menu = mock(MEStorageMenu.class);
        doReturn(menu).when(parent).getMenu();
        when(((IRecipesGui) recipes).getParentScreen()).thenReturn(Optional.of(parent));
        try (var router = mockStatic(TerminalModuleRecipeTransfers.class)) {
            assertNull(JeiTerminalModuleTransfers.getLegacyTarget(recipes, menu));
            router.when(() -> TerminalModuleRecipeTransfers.getTargetScreen(parent)).thenReturn(parent);
            assertSame(parent, JeiTerminalModuleTransfers.getLegacyTarget(recipes, menu));
            assertNull(JeiTerminalModuleTransfers.getLegacyTarget(recipes, mock(MEStorageMenu.class)));
            when(((IRecipesGui) recipes).getParentScreen()).thenReturn(Optional.empty());
            assertNull(JeiTerminalModuleTransfers.getLegacyTarget(recipes, menu));
        }
    }

    @Test
    void previewsWithoutSendingAndForwardsTheClickIncludingShift() {
        var terminal = mock(AEBaseScreen.class);
        var layout = mock(IRecipeLayoutDrawable.class);
        var recipe = mock(RecipeHolder.class);
        when(layout.getRecipe()).thenReturn(recipe);
        var card = mock(Item.class);
        try (var router = mockStatic(TerminalModuleRecipeTransfers.class)) {
            router.when(() -> TerminalModuleRecipeTransfers.route(terminal, recipe, false, false))
                    .thenReturn(new TerminalModuleRecipeTransfers.Result(card, null, false));
            var preview = JeiTerminalModuleTransfers.transfer(terminal, layout, false, false).orElseThrow();
            assertEquals(IRecipeTransferError.Type.COSMETIC, preview.getType());
            router.verify(() -> TerminalModuleRecipeTransfers.route(terminal, recipe, false, false));
            router.verifyNoMoreInteractions();

            router.when(() -> TerminalModuleRecipeTransfers.route(terminal, recipe, true, true))
                    .thenReturn(new TerminalModuleRecipeTransfers.Result(card, null, true));
            assertTrue(JeiTerminalModuleTransfers.transfer(terminal, layout, true, true).isEmpty());
            router.verify(() -> TerminalModuleRecipeTransfers.route(terminal, recipe, true, true));
            router.verifyNoMoreInteractions();
        }
    }

    @Test
    void rejectsViewerOnlyRecipesWithoutFallingBackToNativeTransfer() {
        var terminal = mock(AEBaseScreen.class);
        var layout = mock(IRecipeLayoutDrawable.class);
        when(layout.getRecipe()).thenReturn(new Object());
        var unavailable = Component.translatable("myotus.recipe_transfer.server_recipe_required");
        try (var router = mockStatic(TerminalModuleRecipeTransfers.class)) {
            for (boolean doTransfer : new boolean[] {false, true}) {
                router.when(() -> TerminalModuleRecipeTransfers.route(terminal, null, false, doTransfer))
                        .thenReturn(new TerminalModuleRecipeTransfers.Result(null, unavailable, false));
                var error = JeiTerminalModuleTransfers.transfer(terminal, layout, false, doTransfer).orElseThrow();
                assertEquals(IRecipeTransferError.Type.USER_FACING, error.getType());
                router.verify(() -> TerminalModuleRecipeTransfers.route(terminal, null, false, doTransfer));
            }
            router.verifyNoMoreInteractions();
        }
    }
}
