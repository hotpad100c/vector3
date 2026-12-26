package ml.mypals.vectorthree.mcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import ml.mypals.vectorthree.core.Mod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;

public final class McpConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("vector3").resolve("mcp.json");

    public boolean enabled = true;
    public int port = 25595;
    public String token = "";

    public static McpConfig load() {
        McpConfig config = null;
        try {
            if (Files.isRegularFile(FILE)) config = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), McpConfig.class);
        } catch (IOException | RuntimeException exception) {
            Mod.LOGGER.warn("Could not read {}", FILE, exception);
        }
        boolean changed = config == null;
        if (config == null) config = new McpConfig();
        if (config.token == null || config.token.isBlank()) {
            byte[] bytes = new byte[24];
            new SecureRandom().nextBytes(bytes);
            config.token = HexFormat.of().formatHex(bytes);
            changed = true;
        }
        if (changed) config.save();
        return config;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            Mod.LOGGER.warn("Could not write {}", FILE, exception);
        }
    }
}
