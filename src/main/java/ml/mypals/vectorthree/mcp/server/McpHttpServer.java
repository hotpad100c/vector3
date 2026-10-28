package ml.mypals.vectorthree.mcp.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ml.mypals.vectorthree.core.Mod;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class McpHttpServer {
    private final McpProtocol protocol;
    private final String token;
    private final String session = UUID.randomUUID().toString();
    private HttpServer server;
    private ExecutorService executor;

    public McpHttpServer(McpProtocol protocol, String token) {
        this.protocol = protocol;
        this.token = token;
    }

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "vector3-mcp");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/mcp", this::handle);
        server.start();
    }

    public void stop() {
        if (server != null) server.stop(0);
        if (executor != null) executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!localOrigin(exchange.getRequestHeaders().getFirst("Origin"))) {
                send(exchange, 403, "Forbidden origin");
                return;
            }
            if (!authorized(exchange.getRequestHeaders().getFirst("Authorization"))) {
                send(exchange, 401, "Missing or wrong bearer token");
                return;
            }
            switch (exchange.getRequestMethod()) {
                case "POST" -> post(exchange);
                case "DELETE" -> send(exchange, 200, "");
                default -> send(exchange, 405, "Method not allowed");
            }
        } catch (RuntimeException exception) {
            Mod.LOGGER.warn("MCP HTTP request failed", exception);
        }
    }

    private void post(HttpExchange exchange) throws IOException {
        JsonElement request;
        try {
            request = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        } catch (RuntimeException exception) {
            send(exchange, 400, "{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");
            return;
        }
        JsonElement response = protocol.handle(request);
        exchange.getResponseHeaders().set("Mcp-Session-Id", session);
        if (response == null) {
            exchange.sendResponseHeaders(202, -1);
            return;
        }
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        send(exchange, 200, response.toString());
    }

    private boolean authorized(String header) {
        if (token.isEmpty()) return true;
        if (header == null || !header.startsWith("Bearer ")) return false;
        return MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), header.substring(7).trim().getBytes(StandardCharsets.UTF_8));
    }

    private static boolean localOrigin(String origin) {
        if (origin == null || origin.isEmpty() || origin.equals("null")) return true;
        try {
            String host = URI.create(origin).getHost();
            return host != null && (host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]") || host.equals("::1"));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length == 0) return;
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
