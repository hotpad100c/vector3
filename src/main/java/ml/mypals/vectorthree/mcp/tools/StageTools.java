package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.record.FlashbackMeta;
import com.moulberry.flashback.record.ReplayMarker;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.stage.Stage;
import ml.mypals.vectorthree.mcp.stage.Take;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public final class StageTools {
    private StageTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("stage_create",
                "Leaves the current world or replay and creates a throwaway singleplayer stage world (void, flat or normal terrain) to build and record real game mechanics in: redstone, pistons, mobs, fluids, explosions. You are an invisible spectator; build with stage_commands.",
                Schema.object().choice("preset", "Terrain, default flat (grass at y=-61, stand at y=-60)", false, "void", "flat", "normal")
                        .integer("seed", "World seed for normal terrain", false),
                StageTools::create);
        tools.add("stage_commands",
                "Runs Minecraft commands with operator rights in the stage world, as the spectator player (@s, ~ ~ ~ are the player). Use /setblock, /fill, /clone, /summon, /place, /tp @s x y z yaw pitch (the player must stay near the scene so its chunks are recorded), /tick freeze. Returns each command's feedback.",
                Schema.object().strings("commands", "Commands, with or without a leading slash", true),
                args -> {
                    List<String> commands = new ArrayList<>();
                    for (JsonElement element : args.array("commands")) commands.add(element.getAsString());
                    List<String> output = ClientThread.call(() -> Stage.commands(commands)).get(60, TimeUnit.SECONDS);
                    return ToolResult.text(String.join("\n", output));
                });
        tools.add("stage_record",
                "Records a replay of the stage. The world is frozen (/tick freeze) until recording starts, then the script runs on exact ticks: each action has a tick (0 = first recorded tick), optional commands and an optional marker name. "
                        + "Markers are saved in the replay; the result gives each marker's replay tick so you can line keyframes up with events (e.g. the piston firing). Afterwards open the replay with open_replay to edit it.",
                Schema.object().integer("duration", "Ticks to record after the script starts (20 ticks = 1 s)", true)
                        .array("actions", "Script: [{\"tick\": 20, \"commands\": [\"setblock 0 -60 0 redstone_block\"], \"marker\": \"fire\"}]", false)
                        .string("name", "Replay name, default \"Stage take <time>\"", false)
                        .bool("freeze", "Freeze the world until the first recorded tick, default true", false),
                StageTools::record);
        tools.add("stage_close", "Leaves the stage world if you are in it and deletes every stage world (vector3_stage_*). Recorded replays are kept.",
                Schema.object(), args -> {
                    boolean inStage = ClientThread.call(Stage::inStage);
                    if (inStage) ProjectTools.leave();
                    ClientThread.run(Stage::forget);
                    return ToolResult.text("Stage closed");
                });
    }

    private static ToolResult create(Args args) throws Exception {
        String preset = args.string("preset", "flat");
        long seed = args.has("seed") ? args.integer("seed") : 0;
        ProjectTools.leave();
        ClientThread.run(Stage::forget);
        String name = ClientThread.call(() -> Stage.create(preset, seed));
        ClientThread.waitUntil(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft.level != null && minecraft.player != null && Stage.inStage();
        }, 120_000, "the stage world to load");
        ClientThread.waitTicks(40);
        JsonObject json = new JsonObject();
        json.addProperty("stage", name);
        json.add("player", ClientThread.call(() -> {
            JsonArray position = new JsonArray();
            var player = Minecraft.getInstance().player;
            position.add(Math.round(player.getX() * 10) / 10.0);
            position.add(Math.round(player.getY() * 10) / 10.0);
            position.add(Math.round(player.getZ() * 10) / 10.0);
            return position;
        }));
        return ToolResult.json(json);
    }

    private static ToolResult record(Args args) throws Exception {
        int duration = args.integer("duration");
        if (duration <= 0 || duration > 20 * 60 * 10) throw new ToolException("duration must be 1..12000 ticks");
        List<Take.Action> actions = new ArrayList<>();
        JsonArray script = args.array("actions");
        if (script != null) {
            for (JsonElement element : script) {
                JsonObject action = element.getAsJsonObject();
                List<String> commands = new ArrayList<>();
                if (action.has("commands")) for (JsonElement command : action.getAsJsonArray("commands")) commands.add(command.getAsString());
                actions.add(new Take.Action(action.get("tick").getAsInt(), commands,
                        action.has("marker") ? action.get("marker").getAsString() : null));
            }
        }
        boolean freeze = args.bool("freeze", true);
        String name = args.string("name", "Stage take " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss")));
        Path output = Flashback.getReplayFolder().resolve(name.replaceAll("[\\\\/:*?\"<>|]", "_") + ".zip");
        ClientThread.run(() -> {
            Stage.server();
            if (Flashback.RECORDER != null) throw new ToolException("Flashback is already recording");
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.gui.screen() instanceof PauseScreen) minecraft.gui.setScreen(null);
        });
        if (freeze) ClientThread.call(() -> Stage.commands(List.of("tick freeze"))).get(30, TimeUnit.SECONDS);
        Files.createDirectories(output.getParent());
        ClientThread.run(Flashback::startRecordingReplay);
        ClientThread.waitUntil(() -> Flashback.RECORDER != null && Flashback.RECORDER.readyToWrite(), 30_000, "Flashback to start recording");
        ClientThread.waitTicks(5);
        Take take = new Take(actions, duration, freeze, output, name);
        ClientThread.run(() -> Stage.startTake(take));
        List<String> log = take.done().get(duration * 50L + 120_000, TimeUnit.MILLISECONDS);
        JsonObject json = new JsonObject();
        json.addProperty("file", output.getFileName().toString());
        readMeta(output, json);
        JsonArray lines = new JsonArray();
        synchronized (log) {
            log.forEach(lines::add);
        }
        json.add("command_output", lines);
        return ToolResult.json(json);
    }

    private static void readMeta(Path zip, JsonObject json) {
        try (FileSystem files = FileSystems.newFileSystem(zip)) {
            FlashbackMeta meta = FlashbackMeta.fromJson(JsonParser.parseString(
                    Files.readString(files.getPath("metadata.json"), StandardCharsets.UTF_8)).getAsJsonObject());
            json.addProperty("total_ticks", meta.totalTicks);
            JsonArray markers = new JsonArray();
            if (meta.replayMarkers != null) {
                for (Map.Entry<Integer, ReplayMarker> entry : meta.replayMarkers.entrySet()) {
                    JsonObject marker = new JsonObject();
                    marker.addProperty("tick", entry.getKey());
                    marker.addProperty("name", entry.getValue().description());
                    markers.add(marker);
                }
            }
            json.add("markers", markers);
        } catch (Exception exception) {
            json.addProperty("metadata_error", exception.toString());
        }
    }
}
