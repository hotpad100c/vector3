package ml.mypals.vectorthree.mcp.tool;

import com.google.gson.JsonObject;

public record Tool(String name, String description, JsonObject inputSchema, Handler handler) {
    @FunctionalInterface
    public interface Handler {
        ToolResult call(Args args) throws Exception;
    }

    public JsonObject descriptor() {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("description", description);
        json.add("inputSchema", inputSchema);
        return json;
    }
}
