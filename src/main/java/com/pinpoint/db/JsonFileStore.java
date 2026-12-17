package com.pinpoint.db;

import com.pinpoint.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;

/**
 * The database as one JSON file, data/pinpoint-db.json: written to a temp file, then renamed over the old one,
 * so a crash never leaves a half-written file. The default store; no setup needed.
 */
public final class JsonFileStore implements Store {
    private final Path file;

    public JsonFileStore(Path dataDir) throws IOException {
        Files.createDirectories(dataDir);
        this.file = dataDir.resolve("pinpoint-db.json");
    }

    public Path file() {
        return file;
    }

    @Override
    public Map<String, Object> load() throws IOException {
        if (!Files.exists(file)) return null;
        return Json.parseObject(Files.readString(file, StandardCharsets.UTF_8));
    }

    @Override
    public void save(Map<String, Object> snapshot) {
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, Json.write(snapshot), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save the database: " + e.getMessage(), e);
        }
    }

    @Override
    public String describe() {
        return "JSON file " + file;
    }
}
