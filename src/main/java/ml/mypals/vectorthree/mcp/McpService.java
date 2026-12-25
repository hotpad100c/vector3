package ml.mypals.vectorthree.mcp;

import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mcp.server.McpHttpServer;
import ml.mypals.vectorthree.mcp.server.McpProtocol;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;

public final class McpService {
    private final McpProtocol protocol;
    private final McpConfig config = McpConfig.load();
    private @Nullable McpHttpServer server;

    public McpService(McpProtocol protocol) {
        this.protocol = protocol;
        if (config.enabled) start();
    }

    public boolean enabled() {
        return config.enabled;
    }

    public boolean running() {
        return server != null;
    }

    public int port() {
        return config.port;
    }

    public String token() {
        return config.token;
    }

    public String url() {
        return "http://127.0.0.1:" + config.port + "/mcp";
    }

    public void setEnabled(boolean enabled) {
        config.enabled = enabled;
        restart();
    }

    public void setPort(int port) {
        if (port == config.port) return;
        config.port = port;
        restart();
    }

    private void restart() {
        stop();
        config.save();
        if (config.enabled) start();
    }

    public void stop() {
        if (server == null) return;
        server.stop();
        server = null;
    }

    private void start() {
        McpHttpServer starting = new McpHttpServer(protocol, config.token);
        try {
            starting.start(config.port);
        } catch (IOException | IllegalArgumentException exception) {
            Mod.LOGGER.error("Could not start the MCP server on port {}", config.port, exception);
            return;
        }
        server = starting;
        Mod.LOGGER.info("MCP server on {}; connection details are in Preferences > Vector3 > MCP", url());
    }
}
