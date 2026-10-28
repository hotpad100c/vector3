package ml.mypals.vectorthree.mcp.stage;

import ml.mypals.vectorthree.core.Mod;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

public final class Stage {
    private static final String PREFIX = "vector3_stage_";
    private static @Nullable String current;
    private static @Nullable Boolean pauseOnLostFocus;
    private static @Nullable Take take;

    private Stage() {}

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            Take running = take;
            if (running != null && running.tick(minecraft)) take = null;
        });
    }

    public static String create(String preset, long seed) {
        if (!preset.equals("void") && !preset.equals("flat") && !preset.equals("normal")) throw new ToolException("Unknown preset " + preset);
        Minecraft minecraft = Minecraft.getInstance();
        String name = PREFIX + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        LevelSettings settings = new LevelSettings(name, GameType.SPECTATOR,
                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
        minecraft.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(seed, preset.equals("normal"), false),
                registries -> {
                    if (preset.equals("normal")) return WorldPresets.createNormalWorldDimensions(registries);
                    var flat = registries.lookupOrThrow(Registries.FLAT_LEVEL_GENERATOR_PRESET)
                            .getOrThrow(preset.equals("void") ? FlatLevelGeneratorPresets.THE_VOID : FlatLevelGeneratorPresets.CLASSIC_FLAT);
                    return WorldPresets.createNormalWorldDimensions(registries)
                            .replaceOverworldGenerator(registries, new FlatLevelSource(flat.value().settings()));
                },
                new TitleScreen());
        current = name;
        if (pauseOnLostFocus == null) {
            pauseOnLostFocus = minecraft.options.pauseOnLostFocus;
            minecraft.options.pauseOnLostFocus = false;
        }
        return name;
    }

    public static boolean inStage() {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        return server != null && server.getWorldData().getLevelName().startsWith(PREFIX);
    }

    public static IntegratedServer server() {
        IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || !server.getWorldData().getLevelName().startsWith(PREFIX)) {
            throw new ToolException("Not in a stage world. Use stage_create first.");
        }
        return server;
    }

    public static @Nullable String current() {
        return current;
    }

    public static CompletableFuture<List<String>> commands(List<String> commands) {
        IntegratedServer server = server();
        return server.submit(() -> {
            List<String> output = new ArrayList<>();
            CommandSourceStack source = source(server, output);
            for (String command : commands) {
                String line = command.startsWith("/") ? command.substring(1) : command;
                int before = output.size();
                server.getCommands().performPrefixedCommand(source, line);
                if (output.size() == before) output.add("/" + line + " -> ok");
                else output.set(before, "/" + line + " -> " + output.get(before));
            }
            return output;
        });
    }

    private static CommandSourceStack source(IntegratedServer server, List<String> output) {
        CommandSourceStack source = server.createCommandSourceStack().withSource(new Sink(output));
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return source;
        ServerPlayer player = players.getFirst();
        return source.withEntity(player).withLevel(player.level()).withPosition(player.position()).withRotation(player.getRotationVector());
    }

    public static void startTake(Take next) {
        if (take != null) throw new ToolException("A recording is already running");
        take = next;
    }

    public static void forget() {
        Minecraft minecraft = Minecraft.getInstance();
        if (pauseOnLostFocus != null) {
            minecraft.options.pauseOnLostFocus = pauseOnLostFocus;
            pauseOnLostFocus = null;
        }
        current = null;
        if (inStage()) return;
        Path saves = minecraft.getLevelSource().getBaseDir();
        if (!Files.isDirectory(saves)) return;
        try (Stream<Path> worlds = Files.list(saves)) {
            worlds.filter(world -> world.getFileName().toString().startsWith(PREFIX)).forEach(Stage::delete);
        } catch (IOException exception) {
            Mod.LOGGER.warn("Could not list stage worlds in {}", saves, exception);
        }
    }

    private static void delete(Path world) {
        try (Stream<Path> files = Files.walk(world)) {
            files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException exception) {
            Mod.LOGGER.warn("Could not delete the stage world {}", world, exception);
        }
    }

    private record Sink(List<String> output) implements CommandSource {
        @Override
        public void sendSystemMessage(Component message) {
            output.add(message.getString());
        }

        @Override public boolean acceptsSuccess() { return true; }
        @Override public boolean acceptsFailure() { return true; }
        @Override public boolean shouldInformAdmins() { return false; }
    }
}
