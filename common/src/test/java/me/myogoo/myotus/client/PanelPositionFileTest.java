package me.myogoo.myotus.client;

import me.myogoo.myotus.client.PanelPositionFile.Offset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PanelPositionFileTest {
    @TempDir Path directory;

    @Test
    void reloadsOffsetsAndOnlyResetsTheRequestedMenu() throws IOException {
        Path file = directory.resolve("positions.json");
        var positions = new PanelPositionFile(file);
        positions.set("rt/other", null);
        assertFalse(Files.exists(file));
        positions.set("rt/mod:chamber", new Offset(-44, 2));
        positions.set("rt/mod:crate", new Offset(10, -37));
        var reloaded = new PanelPositionFile(file);
        assertEquals(new Offset(-44, 2), reloaded.get("rt/mod:chamber").orElseThrow());
        reloaded.set("rt/mod:chamber", null);
        assertTrue(new PanelPositionFile(file).get("rt/mod:chamber").isEmpty());
        assertEquals(new Offset(10, -37), new PanelPositionFile(file).get("rt/mod:crate").orElseThrow());
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void keepsLegacyCardIdsAndUnrecognizedEntries() throws IOException {
        Path file = directory.resolve("positions.json");
        Files.writeString(file, """
                {"atm:armor": [-82, 17], "broken":[2147483648,0], "future":{"side":"left"}}
                """);
        var positions = new PanelPositionFile(file);
        assertEquals(new Offset(-82, 17), positions.get("atm:armor").orElseThrow());
        assertTrue(positions.get("broken").isEmpty());
        assertTrue(positions.get("future").isEmpty());
        positions.set("atm:another", new Offset(1, 1));
        assertTrue(Files.readString(file).contains("left"));
        assertTrue(Files.readString(file).contains("2147483648"));
    }

    @Test
    void unreadableDataIsNotOverwrittenByDragsOrReset() throws IOException {
        Path file = directory.resolve("positions.json");
        Files.writeString(file, "{broken");
        var positions = new PanelPositionFile(file);
        positions.set("scope/key", new Offset(8, -2));
        assertEquals(new Offset(8, -2), positions.get("scope/key").orElseThrow());
        positions.clear();
        assertEquals("{broken", Files.readString(file));
    }

    @Test
    void unavailableDirectoryDoesNotBreakTheCurrentSession() throws IOException {
        Path file = Files.createFile(directory.resolve("not-a-directory")).resolve("positions.json");
        var positions = new PanelPositionFile(file);
        positions.set("key", new Offset(1, -3));
        assertEquals(new Offset(1, -3), positions.get("key").orElseThrow());
    }
}
