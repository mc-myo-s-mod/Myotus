package me.myogoo.myotus.client;

import appeng.client.Point;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerminalModulePositionsTest {
    @Test
    void savesAndLoadsPositionsByCardAndResetRemovesThem(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("myotus-module-positions.json");
        ResourceLocation card = ResourceLocation.fromNamespaceAndPath("test", "module");
        TerminalModulePositions first = new TerminalModulePositions(file);
        var store = first.positionStoreFor(card);

        assertEquals(Optional.empty(), store.get());
        store.set(new Point(41, -17));
        assertTrue(Files.readString(file).contains("\"test:module\""));
        Point loaded = new TerminalModulePositions(file).positionStoreFor(card).get().orElseThrow();
        assertEquals(41, loaded.getX());
        assertEquals(-17, loaded.getY());

        first.resetPositions();
        assertEquals(Optional.empty(), new TerminalModulePositions(file).positionStoreFor(card).get());
        assertEquals("{}", Files.readString(file).replaceAll("\\s", ""));
    }
}
