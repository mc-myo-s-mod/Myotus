package me.myogoo.myotus.client;

import java.util.List;
import java.util.Set;
import java.nio.file.Path;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import me.myogoo.myotus.api.MyotusAPI;
import me.myogoo.myotus.config.MyotusClientConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class TerminalPanelPositionConfigTest {
    @Test
    void movementOptionsDefaultToTrueAndRoundTripThroughToml(@TempDir Path directory) {
        Path file = directory.resolve("myotus-client.toml");
        for (var setting : List.of(MyotusClientConfig.CLIENT.animatePanelMovement,
                MyotusClientConfig.CLIENT.snapPanelMovement, MyotusClientConfig.CLIENT.highlightPanelHandle)) {
            assertTrue(setting.getDefault());
            assertTrue(MyotusClientConfig.CLIENT.get().getSpec().<ForgeConfigSpec.ValueSpec>get(setting.getPath()).test(true));
            assertTrue(MyotusClientConfig.CLIENT.get().getSpec().<ForgeConfigSpec.ValueSpec>get(setting.getPath()).test(false));
            for (boolean enabled : List.of(true, false)) {
                try (var config = CommentedFileConfig.builder(file, TomlFormat.instance()).sync().build()) {
                    config.set(setting.getPath(), enabled);
                    config.save();
                }
                try (var config = CommentedFileConfig.of(file, TomlFormat.instance())) {
                    config.load();
                    Object deserialized = config.get(setting.getPath());
                    assertEquals(enabled, deserialized);
                    assertTrue(MyotusClientConfig.CLIENT.get().getSpec().<ForgeConfigSpec.ValueSpec>get(setting.getPath()).test(deserialized));
                }
            }
        }
    }

    @Test
    void resetClearsRegisteredPositionsAndSavesAddonConfig(@TempDir Path directory)
            throws ReflectiveOperationException {
        var spec = MyotusClientConfig.CLIENT.get();
        var addonBuilder = new ForgeConfigSpec.Builder();
        var addonValues = List.of("equipment", "curios", "crafting").stream()
                .map(name -> addonBuilder.define(name, List.<Integer>of(),
                        value -> value instanceof List<?> position && (position.isEmpty()
                                || position.size() == 2 && position.stream().allMatch(Integer.class::isInstance))))
                .toList();
        var addonOption = addonBuilder.define("otherOption", true);
        var addonSpec = addonBuilder.build();
        var addonPositions = addonValues.stream().map(value -> spy(value)).toList();
        // Restore the process-wide registry after exercising the public API.
        var registryField = MyotusClientConfig.Client.class.getDeclaredField("additionalPanelPositions");
        registryField.setAccessible(true);
        var registeredPositions = (Set<?>) registryField.get(MyotusClientConfig.CLIENT);
        boolean configWasLoaded = spec.isLoaded();
        if (!configWasLoaded) {
            spec.setConfig(CommentedConfig.inMemory());
        }
        boolean showViewCells = MyotusClientConfig.CLIENT.showViewCellSlots.get();
        boolean snapMovement = MyotusClientConfig.CLIENT.snapPanelMovement.get();
        boolean highlightHandle = MyotusClientConfig.CLIENT.highlightPanelHandle.get();
        Path addonFile = directory.resolve("addon-client.toml");
        try (var addonFileConfig = CommentedFileConfig.builder(addonFile, TomlFormat.instance()).sync().build()) {
            assertThrows(NullPointerException.class,
                    () -> MyotusAPI.Client.registerTerminalModulePosition(null));
            for (var position : addonPositions) {
                MyotusAPI.Client.registerTerminalModulePosition(position);
                MyotusAPI.Client.registerTerminalModulePosition(position);
            }
            assertFalse(addonSpec.isLoaded());
            assertFalse(java.nio.file.Files.exists(addonFile));
            addonFileConfig.load();
            addonSpec.setConfig(addonFileConfig);
            for (var position : addonPositions) {
                position.set(List.of(-200, 80));
            }
            addonOption.set(false);
            addonSpec.save();
            MyotusClientConfig.CLIENT.highlightPanelHandle.set(false);
            MyotusClientConfig.CLIENT.resetPanelPositions();
            assertEquals(showViewCells, MyotusClientConfig.CLIENT.showViewCellSlots.get());
            assertEquals(snapMovement, MyotusClientConfig.CLIENT.snapPanelMovement.get());
            assertFalse(MyotusClientConfig.CLIENT.highlightPanelHandle.get());
            for (var position : addonPositions) {
                assertEquals(List.of(), position.get());
                verify(position).save();
            }
            try (var reloaded = CommentedFileConfig.of(addonFile, TomlFormat.instance())) {
                reloaded.load();
                for (var position : addonPositions) {
                    assertEquals(List.of(), reloaded.get(position.getPath()));
                }
                assertFalse(reloaded.<Boolean>get(addonOption.getPath()));
            }
        } finally {
            MyotusClientConfig.CLIENT.highlightPanelHandle.set(highlightHandle);
            registeredPositions.removeAll(addonPositions);
            addonSpec.setConfig(null);
            if (!configWasLoaded) {
                spec.setConfig(null);
            }
        }
    }
}
