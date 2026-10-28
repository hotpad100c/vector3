package ml.mypals.vectorthree.mcp.tool;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Base64;

public final class ToolResult {
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final JsonArray content = new JsonArray();
    private boolean error;

    public static ToolResult text(String text) {
        return new ToolResult().addText(text);
    }

    public static ToolResult json(JsonElement json) {
        return text(PRETTY.toJson(json));
    }

    public static ToolResult error(String message) {
        ToolResult result = text(message);
        result.error = true;
        return result;
    }

    public ToolResult addText(String text) {
        JsonObject item = new JsonObject();
        item.addProperty("type", "text");
        item.addProperty("text", text);
        content.add(item);
        return this;
    }

    public ToolResult addImage(byte[] png) {
        JsonObject item = new JsonObject();
        item.addProperty("type", "image");
        item.addProperty("data", Base64.getEncoder().encodeToString(png));
        item.addProperty("mimeType", "image/png");
        content.add(item);
        return this;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.add("content", content);
        json.addProperty("isError", error);
        return json;
    }
}
