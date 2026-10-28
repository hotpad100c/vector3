package ml.mypals.vectorthree.mcp.tool;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public final class Schema {
    private final JsonObject properties = new JsonObject();
    private final JsonArray required = new JsonArray();

    public static Schema object() {
        return new Schema();
    }

    public Schema integer(String name, String description, boolean required) {
        return add(name, "integer", description, required);
    }

    public Schema number(String name, String description, boolean required) {
        return add(name, "number", description, required);
    }

    public Schema string(String name, String description, boolean required) {
        return add(name, "string", description, required);
    }

    public Schema bool(String name, String description, boolean required) {
        return add(name, "boolean", description, required);
    }

    public Schema json(String name, String description, boolean required) {
        return add(name, "object", description, required);
    }

    public Schema integers(String name, String description, boolean required) {
        JsonObject property = property("array", description);
        JsonObject items = new JsonObject();
        items.addProperty("type", "integer");
        property.add("items", items);
        return put(name, property, required);
    }

    public Schema vector(String name, String description, boolean required) {
        JsonObject property = property("array", description);
        JsonObject items = new JsonObject();
        items.addProperty("type", "number");
        property.add("items", items);
        property.addProperty("minItems", 3);
        property.addProperty("maxItems", 3);
        return put(name, property, required);
    }

    public Schema array(String name, String description, boolean required) {
        JsonObject property = property("array", description);
        JsonObject items = new JsonObject();
        items.addProperty("type", "object");
        property.add("items", items);
        return put(name, property, required);
    }

    public Schema strings(String name, String description, boolean required) {
        JsonObject property = property("array", description);
        JsonObject items = new JsonObject();
        items.addProperty("type", "string");
        property.add("items", items);
        return put(name, property, required);
    }

    public Schema choice(String name, String description, boolean required, String... values) {
        JsonObject property = property("string", description);
        JsonArray options = new JsonArray();
        for (String value : values) options.add(value);
        property.add("enum", options);
        return put(name, property, required);
    }

    public JsonObject build() {
        JsonObject json = new JsonObject();
        json.addProperty("type", "object");
        json.add("properties", properties);
        if (!required.isEmpty()) json.add("required", required);
        return json;
    }

    private Schema add(String name, String type, String description, boolean required) {
        return put(name, property(type, description), required);
    }

    private static JsonObject property(String type, String description) {
        JsonObject property = new JsonObject();
        property.addProperty("type", type);
        property.addProperty("description", description);
        return property;
    }

    private Schema put(String name, JsonObject property, boolean required) {
        properties.add(name, property);
        if (required) this.required.add(name);
        return this;
    }
}
