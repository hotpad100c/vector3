package ml.mypals.vectorthree.mcp.tool;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ToolRegistry {
    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public ToolRegistry add(String name, String description, Schema schema, Tool.Handler handler) {
        tools.put(name, new Tool(name, description, schema.build(), handler));
        return this;
    }

    public Collection<Tool> all() {
        return tools.values();
    }

    public Tool get(String name) {
        return tools.get(name);
    }
}
