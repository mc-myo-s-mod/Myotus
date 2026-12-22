package me.myogoo.myotus.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/** Shared storage for both kinds of panel. Keep the existing {"key":[x,y]} representation. */
public final class PanelPositionFile {
    public record Offset(int x, int y) {}

    private static final Logger LOG = LoggerFactory.getLogger(PanelPositionFile.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private final JsonObject entries;
    private boolean writable = true;

    public PanelPositionFile(Path path) {
        this.path = path.toAbsolutePath();
        this.entries = read();
    }

    private JsonObject read() {
        if (Files.notExists(path)) return new JsonObject();
        try {
            return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        } catch (IOException | IllegalStateException | JsonParseException e) {
            // Do not replace an unreadable file with an empty map on the first drag.
            LOG.warn("Keeping unreadable panel positions {} untouched; using session positions", path, e);
            writable = false;
            return new JsonObject();
        }
    }

    public Optional<Offset> get(String key) {
        var value = entries.get(key);
        if (value == null || !value.isJsonArray()) return Optional.empty();
        JsonArray a = value.getAsJsonArray();
        if (a.size() != 2 || !a.get(0).isJsonPrimitive() || !a.get(1).isJsonPrimitive()) return Optional.empty();
        try {
            return Optional.of(new Offset(Integer.parseInt(a.get(0).getAsString()), Integer.parseInt(a.get(1).getAsString())));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    public void set(String key, Offset offset) {
        if (offset == null) {
            if (entries.remove(key) == null) return;
        } else {
            var pair = new JsonArray(2);
            pair.add(offset.x());
            pair.add(offset.y());
            if (pair.equals(entries.get(key))) return;
            entries.add(key, pair);
        }
        save();
    }

    void clear() {
        entries.entrySet().clear();
        save();
    }

    private void save() {
        if (!writable) return;
        try {
            Files.createDirectories(path.getParent());
            Path tmp = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".tmp");
            try {
                Files.writeString(tmp, GSON.toJson(entries));
                try {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            LOG.warn("Cannot save panel positions {}; changes remain available in this session", path, e);
        }
    }
}
