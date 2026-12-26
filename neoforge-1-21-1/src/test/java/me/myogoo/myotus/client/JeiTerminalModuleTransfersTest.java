package me.myogoo.myotus.client;

import java.util.Optional;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.AESubScreen;
import appeng.menu.me.common.MEStorageMenu;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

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
    void ordinaryTransfersWrongMenusAndSubscreensKeepJeiInControl() {
        var menu = mock(MEStorageMenu.class);
        var screen = mock(AEBaseScreen.class);
        var layout = mock(IRecipeLayoutDrawable.class);
        when(screen.getMenu()).thenReturn(menu);
        try (var key = mockStatic(TerminalModuleTransferKey.class);
                var router = mockStatic(TerminalModuleRecipeTransfers.class)) {
            var callback = callback();
            JeiTerminalModuleTransfers.transfer(screen, menu, layout, false, true, callback);
            assertFalse(callback.isCancelled());
            key.when(TerminalModuleTransferKey::isDown).thenReturn(true);
            JeiTerminalModuleTransfers.transfer(screen, mock(MEStorageMenu.class), layout, false, true, callback);
            JeiTerminalModuleTransfers.transfer(mock(AESubScreen.class), menu, layout, false, true, callback);
            assertFalse(callback.isCancelled());
            router.verifyNoInteractions();
        }
    }

    @Test
    void previewClickAndFailureRetainFlagsAndJeiErrorSemantics() {
        var menu = mock(MEStorageMenu.class);
        var screen = mock(AEBaseScreen.class);
        var layout = mock(IRecipeLayoutDrawable.class);
        var recipe = mock(RecipeHolder.class);
        var card = mock(Item.class);
        when(screen.getMenu()).thenReturn(menu);
        when(layout.getRecipe()).thenReturn(recipe);
        try (var key = mockStatic(TerminalModuleTransferKey.class);
                var router = mockStatic(TerminalModuleRecipeTransfers.class)) {
            key.when(TerminalModuleTransferKey::isDown).thenReturn(true);
            router.when(() -> TerminalModuleRecipeTransfers.route(screen, recipe, true, false))
                    .thenReturn(new TerminalModuleRecipeTransfers.Result(card, null, false));
            var preview = callback();
            var recipeScreen = mock(Screen.class,
                    withSettings().extraInterfaces(JeiTerminalModuleTransfers.ParentScreenAccess.class));
            when(((JeiTerminalModuleTransfers.ParentScreenAccess) recipeScreen).myotus$getParentScreen()).thenReturn(screen);
            JeiTerminalModuleTransfers.transfer(recipeScreen, menu, layout, true, false, preview);
            assertTrue(preview.isCancelled());
            assertEquals(IRecipeTransferError.Type.COSMETIC, preview.getReturnValue().orElseThrow().getType());

            router.when(() -> TerminalModuleRecipeTransfers.route(screen, recipe, true, true))
                    .thenReturn(new TerminalModuleRecipeTransfers.Result(card, null, true));
            var click = callback();
            JeiTerminalModuleTransfers.transfer(screen, menu, layout, true, true, click);
            assertTrue(click.isCancelled());
            assertTrue(click.getReturnValue().isEmpty());

            var error = Component.literal("Unavailable module");
            router.when(() -> TerminalModuleRecipeTransfers.route(screen, recipe, true, true))
                    .thenReturn(new TerminalModuleRecipeTransfers.Result(card, error, false));
            var failed = callback();
            JeiTerminalModuleTransfers.transfer(screen, menu, layout, true, true, failed);
            var transferError = failed.getReturnValue().orElseThrow();
            assertEquals(IRecipeTransferError.Type.USER_FACING, transferError.getType());
            var tooltip = mock(ITooltipBuilder.class);
            transferError.getTooltip(tooltip);
            verify(tooltip).add(error);
        }
    }

    private static CallbackInfoReturnable<Optional<IRecipeTransferError>> callback() {
        return new CallbackInfoReturnable<>("jeiTransfer", true);
    }

}
