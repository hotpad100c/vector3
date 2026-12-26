package ml.mypals.vectorthree.fb.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import ml.mypals.vectorthree.core.Mod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

final class PreferenceFile {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private final Map<String, JsonPrimitive> values = new TreeMap<>();

    PreferenceFile(Path file) {
        this.file = file;
        load();
    }

    boolean get(String key, boolean fallback) {
        JsonPrimitive value = values.get(key);
        return value != null && value.isBoolean() ? value.getAsBoolean() : fallback;
    }

    int get(String key, int fallback, int min, int max) {
        JsonPrimitive value = values.get(key);
        if (value == null || !value.isNumber()) return fallback;
        double number = value.getAsDouble();
        return number >= min && number <= max && number == Math.rint(number) ? (int) number : fallback;
    }

    void set(String key, boolean value) {
        put(key, new JsonPrimitive(value));
    }

    void set(String key, int value) {
        put(key, new JsonPrimitive(value));
    }

    private void put(String key, JsonPrimitive value) {
        if (!value.equals(values.put(key, value))) save();
    }

    private void load() {
        if (!Files.isRegularFile(file)) return;
        try {
            JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) return;
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject().entrySet()) {
                if (entry.getValue().isJsonPrimitive()) values.put(entry.getKey(), entry.getValue().getAsJsonPrimitive());
            }
        } catch (IOException | RuntimeException exception) {
            Mod.LOGGER.warn("Could not read {}, using defaults", file, exception);
        }
    }

    private void save() {
        JsonObject json = new JsonObject();
        values.forEach(json::add);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(json), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Mod.LOGGER.warn("Could not save {}", file, exception);
        }
    }
}
