package me.myogoo.myotus.client;

import com.mojang.blaze3d.platform.InputConstants;
import me.myogoo.myotus.client.settings.TerminalKeyConflictContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public class KeyBindings {
    private static final TerminalKeyConflictContext TERMINAL_CONFLICT_CONTEXT = new TerminalKeyConflictContext();

    public static final KeyMapping.Category CATEGORY = new KeyMapping.Category(
            Identifier.fromNamespaceAndPath("myotus", "myotus"));

    public static final KeyMapping TRANSFER_TO_MODULE = new KeyMapping(
            "key.myotus.transfer_to_module", KeyConflictContext.GUI,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);

    public static final KeyMapping OPEN_TERMINAL_SETTING = new KeyMapping(
            TranslateKey.KEY.OPEN_TERMINAL_SETTING.key(),
            TERMINAL_CONFLICT_CONTEXT,
            KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_PERIOD,
            CATEGORY
    );

    public static final KeyMapping TOGGLE_UPGRADE_TERMINAL_PANEL = new KeyMapping(
            TranslateKey.KEY.TOGGLE_UPGRADE_TERMINAL_PANEL.key(),
            TERMINAL_CONFLICT_CONTEXT,
            KeyModifier.CONTROL,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_COMMA,
            CATEGORY
    );
}
