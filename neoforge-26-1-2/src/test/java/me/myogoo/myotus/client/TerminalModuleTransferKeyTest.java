package me.myogoo.myotus.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TerminalModuleTransferKeyTest {
    @Test
    void altAndShiftAltActivateButControlAlwaysKeepsNativeTransfer() {
        var binding = KeyBindings.TRANSFER_TO_MODULE;
        var previousKey = binding.getKey();
        var previousModifier = binding.getKeyModifier();
        var alt = InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_LEFT_ALT);
        var custom = InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_R);
        var client = mock(Minecraft.class);
        var window = mock(Window.class);
        when(client.getWindow()).thenReturn(window);
        try (var minecraft = mockStatic(Minecraft.class);
                var input = mockStatic(InputConstants.class)) {
            minecraft.when(Minecraft::getInstance).thenReturn(client);
            binding.setKeyModifierAndCode(KeyModifier.NONE, alt);
            assertFalse(TerminalModuleTransferKey.isDown());
            input.when(() -> InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_ALT)).thenReturn(true);
            assertTrue(TerminalModuleTransferKey.isDown());
            when(client.hasShiftDown()).thenReturn(true);
            assertTrue(TerminalModuleTransferKey.isDown());
            input.when(() -> InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)).thenReturn(true);
            assertFalse(TerminalModuleTransferKey.isDown());

            input.when(() -> InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_CONTROL)).thenReturn(false);
            input.when(() -> InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_ALT)).thenReturn(false);
            binding.setKeyModifierAndCode(KeyModifier.NONE, custom);
            input.when(() -> InputConstants.isKeyDown(window, GLFW.GLFW_KEY_R)).thenReturn(true);
            assertTrue(TerminalModuleTransferKey.isDown());
            binding.setKeyModifierAndCode(KeyModifier.ALT, custom);
            assertFalse(TerminalModuleTransferKey.isDown());
            when(client.hasAltDown()).thenReturn(true);
            assertTrue(TerminalModuleTransferKey.isDown());
            binding.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN);
            assertFalse(TerminalModuleTransferKey.isDown());
        } finally {
            binding.setKeyModifierAndCode(previousModifier, previousKey);
        }
    }
}
