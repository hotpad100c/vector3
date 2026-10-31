package ml.mypals.vectorthree.mcp;

import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.server.McpHttpServer;
import ml.mypals.vectorthree.mcp.server.McpProtocol;
import ml.mypals.vectorthree.mcp.stage.Stage;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tools.AudioTools;
import ml.mypals.vectorthree.mcp.tools.ExportTools;
import ml.mypals.vectorthree.mcp.tools.ExpressionTools;
import ml.mypals.vectorthree.mcp.tools.GroupTools;
import ml.mypals.vectorthree.mcp.tools.StageTools;
import ml.mypals.vectorthree.mcp.tools.WorldTools;
import ml.mypals.vectorthree.mcp.tools.ProjectTools;
import ml.mypals.vectorthree.mcp.tools.ReplayTools;
import ml.mypals.vectorthree.mcp.tools.ShapeTools;
import ml.mypals.vectorthree.mcp.tools.TrackTools;
import ml.mypals.vectorthree.mcp.tools.ViewTools;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

import java.io.IOException;
import java.util.List;

public final class McpMod implements ClientModInitializer {
    private static final String DOCS = "/assets/vector3/mcp/";

    @Override
    public void onInitializeClient() {
        McpConfig config = McpConfig.load();
        if (!config.enabled) return;
        ClientThread.init();
        Stage.init();
        ToolRegistry tools = new ToolRegistry();
        ReplayTools.register(tools);
        ProjectTools.register(tools);
        TrackTools.register(tools);
        ShapeTools.register(tools);
        ViewTools.register(tools);
        WorldTools.register(tools);
        ExportTools.register(tools);
        StageTools.register(tools);
        AudioTools.register(tools);
        ExpressionTools.register(tools);
        GroupTools.register(tools);
        List<McpProtocol.Resource> resources = List.of(
                new McpProtocol.Resource("vector3://guide", "Vector3 MCP guide", "How to build animations with these tools", DOCS + "guide.md"),
                new McpProtocol.Resource("vector3://features", "Vector3 features", "Every Vector3 feature, track and shape type", DOCS + "features.en.md"),
                new McpProtocol.Resource("vector3://expressions", "Vector3 expressions", "The expression language for driving parameters", DOCS + "expressions.md"));
        McpHttpServer server = new McpHttpServer(new McpProtocol(tools, resources, McpProtocol.load(DOCS + "guide.md")), config.token);
        try {
            server.start(config.port);
        } catch (IOException exception) {
            Mod.LOGGER.error("Could not start the MCP server on port {}", config.port, exception);
            return;
        }
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> server.stop());
        Mod.LOGGER.info("MCP server on http://127.0.0.1:{}/mcp; connect with: claude mcp add --transport http vector3 http://127.0.0.1:{}/mcp --header \"Authorization: Bearer <token from config/vector3/mcp.json>\"",
                config.port, config.port);
    }
}
