package ml.mypals.vectorthree.mcp.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Tool;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class McpProtocol {
    private static final List<String> VERSIONS = List.of("2025-06-18", "2025-03-26", "2024-11-05");

    public record Resource(String uri, String name, String description, String path) {}

    private final ToolRegistry tools;
    private final List<Resource> resources;
    private final String instructions;

    public McpProtocol(ToolRegistry tools, List<Resource> resources, String instructions) {
        this.tools = tools;
        this.resources = resources;
        this.instructions = instructions;
    }

    public @Nullable JsonElement handle(JsonElement message) {
        if (message.isJsonArray()) {
            JsonArray responses = new JsonArray();
            for (JsonElement element : message.getAsJsonArray()) {
                JsonElement response = handle(element);
                if (response != null) responses.add(response);
            }
            return responses.isEmpty() ? null : responses;
        }
        JsonObject request = message.getAsJsonObject();
        if (!request.has("method")) return null;
        JsonElement id = request.get("id");
        String method = request.get("method").getAsString();
        JsonObject params = request.has("params") && request.get("params").isJsonObject() ? request.getAsJsonObject("params") : new JsonObject();
        try {
            JsonObject result = dispatch(method, params);
            if (id == null || id.isJsonNull()) return null;
            JsonObject response = envelope(id);
            response.add("result", result == null ? new JsonObject() : result);
            return response;
        } catch (RpcException exception) {
            if (id == null || id.isJsonNull()) return null;
            return error(id, exception.code, exception.getMessage());
        } catch (RuntimeException exception) {
            Mod.LOGGER.warn("MCP request {} failed", method, exception);
            if (id == null || id.isJsonNull()) return null;
            return error(id, -32603, String.valueOf(exception.getMessage()));
        }
    }

    private @Nullable JsonObject dispatch(String method, JsonObject params) {
        return switch (method) {
            case "initialize" -> initialize(params);
            case "ping", "notifications/initialized", "notifications/cancelled" -> new JsonObject();
            case "tools/list" -> listTools();
            case "tools/call" -> callTool(params);
            case "resources/list" -> listResources();
            case "resources/read" -> readResource(params);
            case "resources/templates/list" -> withArray("resourceTemplates", new JsonArray());
            case "prompts/list" -> withArray("prompts", new JsonArray());
            default -> throw new RpcException(-32601, "Unknown method " + method);
        };
    }

    private JsonObject initialize(JsonObject params) {
        String requested = params.has("protocolVersion") ? params.get("protocolVersion").getAsString() : VERSIONS.getFirst();
        JsonObject result = new JsonObject();
        result.addProperty("protocolVersion", VERSIONS.contains(requested) ? requested : VERSIONS.getFirst());
        JsonObject capabilities = new JsonObject();
        capabilities.add("tools", new JsonObject());
        capabilities.add("resources", new JsonObject());
        result.add("capabilities", capabilities);
        JsonObject info = new JsonObject();
        info.addProperty("name", "vector3");
        info.addProperty("version", "1.0.0");
        result.add("serverInfo", info);
        result.addProperty("instructions", instructions);
        return result;
    }

    private JsonObject listTools() {
        JsonArray list = new JsonArray();
        for (Tool tool : tools.all()) list.add(tool.descriptor());
        return withArray("tools", list);
    }

    private JsonObject callTool(JsonObject params) {
        String name = params.get("name").getAsString();
        Tool tool = tools.get(name);
        if (tool == null) throw new RpcException(-32602, "Unknown tool " + name);
        JsonObject arguments = params.has("arguments") && params.get("arguments").isJsonObject()
                ? params.getAsJsonObject("arguments") : new JsonObject();
        try {
            return tool.handler().call(new Args(arguments)).toJson();
        } catch (ToolException exception) {
            return ToolResult.error(exception.getMessage()).toJson();
        } catch (Exception exception) {
            Mod.LOGGER.warn("MCP tool {} failed", name, exception);
            Throwable cause = exception.getCause() != null ? exception.getCause() : exception;
            return ToolResult.error(cause.getClass().getSimpleName() + ": " + cause.getMessage()).toJson();
        }
    }

    private JsonObject listResources() {
        JsonArray list = new JsonArray();
        for (Resource resource : resources) {
            JsonObject json = new JsonObject();
            json.addProperty("uri", resource.uri());
            json.addProperty("name", resource.name());
            json.addProperty("description", resource.description());
            json.addProperty("mimeType", "text/markdown");
            list.add(json);
        }
        return withArray("resources", list);
    }

    private JsonObject readResource(JsonObject params) {
        String uri = params.get("uri").getAsString();
        for (Resource resource : resources) {
            if (!resource.uri().equals(uri)) continue;
            JsonObject content = new JsonObject();
            content.addProperty("uri", uri);
            content.addProperty("mimeType", "text/markdown");
            content.addProperty("text", load(resource.path()));
            JsonArray contents = new JsonArray();
            contents.add(content);
            return withArray("contents", contents);
        }
        throw new RpcException(-32002, "Unknown resource " + uri);
    }

    public static String load(String path) {
        try (InputStream stream = McpProtocol.class.getResourceAsStream(path)) {
            if (stream == null) return "(missing " + path + ")";
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            return "(unreadable " + path + ")";
        }
    }

    private static JsonObject withArray(String name, JsonArray array) {
        JsonObject json = new JsonObject();
        json.add(name, array);
        return json;
    }

    private static JsonObject envelope(JsonElement id) {
        JsonObject json = new JsonObject();
        json.addProperty("jsonrpc", "2.0");
        json.add("id", id);
        return json;
    }

    private static JsonObject error(JsonElement id, int code, String message) {
        JsonObject response = envelope(id);
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);
        response.add("error", error);
        return response;
    }

    private static final class RpcException extends RuntimeException {
        final int code;

        RpcException(int code, String message) {
            super(message);
            this.code = code;
        }
    }
}
