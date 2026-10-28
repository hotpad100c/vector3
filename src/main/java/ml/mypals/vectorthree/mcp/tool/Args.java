package ml.mypals.vectorthree.mcp.tool;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public record Args(JsonObject json) {
    public boolean has(String name) {
        return json.has(name) && !json.get(name).isJsonNull();
    }

    public @Nullable JsonElement get(String name) {
        return has(name) ? json.get(name) : null;
    }

    public String string(String name) {
        if (!has(name)) throw new ToolException("Missing argument '" + name + "'");
        return json.get(name).getAsString();
    }

    public String string(String name, String fallback) {
        return has(name) ? json.get(name).getAsString() : fallback;
    }

    public int integer(String name) {
        if (!has(name)) throw new ToolException("Missing argument '" + name + "'");
        return json.get(name).getAsInt();
    }

    public int integer(String name, int fallback) {
        return has(name) ? json.get(name).getAsInt() : fallback;
    }

    public double number(String name, double fallback) {
        return has(name) ? json.get(name).getAsDouble() : fallback;
    }

    public boolean bool(String name, boolean fallback) {
        return has(name) ? json.get(name).getAsBoolean() : fallback;
    }

    public JsonObject object(String name) {
        if (!has(name) || !json.get(name).isJsonObject()) throw new ToolException("Argument '" + name + "' must be an object");
        return json.getAsJsonObject(name);
    }

    public @Nullable JsonObject objectOrNull(String name) {
        return has(name) ? object(name) : null;
    }

    public List<Integer> integers(String name) {
        if (!has(name) || !json.get(name).isJsonArray()) throw new ToolException("Argument '" + name + "' must be an array");
        List<Integer> values = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray(name)) values.add(element.getAsInt());
        return values;
    }

    public @Nullable JsonArray array(String name) {
        return has(name) && json.get(name).isJsonArray() ? json.getAsJsonArray(name) : null;
    }
}
