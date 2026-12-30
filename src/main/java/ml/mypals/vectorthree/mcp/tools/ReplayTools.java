package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.editor.ui.windows.TimelineWindow;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.record.FlashbackMeta;
import com.moulberry.flashback.record.ReplayMarker;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.visuals.ReplayVisuals;
import ml.mypals.vectorthree.fb.clips.ProjectLength;
import ml.mypals.vectorthree.fb.clips.ProjectMarkers;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.stage.Stage;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class ReplayTools {
    private ReplayTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("status",
                "Reports whether a replay is open, its name, length in ticks (20 ticks = 1 s), playhead, paused state, markers, track count and the editor camera. Call this first.",
                Schema.object(), args -> ClientThread.call(ReplayTools::status));
        tools.add("set_playhead", "Moves the playhead to a tick and waits until the world has caught up.",
                Schema.object().integer("tick", "Replay tick", true),
                args -> seek(args.integer("tick")));
        tools.add("set_timeline_length",
                "Sets how long the timeline runs, in ticks. Past the end of the recording the world is frozen on its last frame. Empty projects also grow on their own to the last keyframe + 100 ticks. 0 removes the explicit length.",
                Schema.object().integer("ticks", "Timeline length in ticks", true),
                args -> ClientThread.call(() -> {
                    int ticks = args.integer("ticks");
                    Editor.write(scene -> {
                        ProjectLength.setExplicit(scene, ticks);
                        return null;
                    });
                    return ToolResult.text("Timeline runs to tick " + Editor.server().getTotalReplayTicks());
                }));
        tools.add("set_replay_visuals",
                "Changes Flashback's Replay Visuals for the whole replay: what is rendered (sky, blocks, entities, players, particles, nametags) and the sky colour. Turn renderSky off for transparent exports or a flat backdrop. Returns the current values.",
                Schema.object().bool("renderSky", "", false).bool("renderBlocks", "", false).bool("renderEntities", "", false)
                        .bool("renderPlayers", "", false).bool("renderParticles", "", false).bool("renderNametags", "", false)
                        .string("skyColour", "Sky colour when the sky is off, \"#RRGGBB\"", false),
                args -> ClientThread.call(() -> visuals(args)));
        tools.add("set_paused", "Plays or pauses the replay.",
                Schema.object().bool("paused", "true to pause, false to play", true),
                args -> ClientThread.call(() -> {
                    Editor.server().replayPaused = args.bool("paused", true);
                    return ToolResult.text(args.bool("paused", true) ? "Paused" : "Playing");
                }));
        tools.add("list_entities",
                "Lists entities in the replay world at the current playhead, nearest to the editor camera (or to x/y/z) first: uuid, type, name, position. Use the uuid for Track Entity, Look To, mounting and pose tracks.",
                Schema.object().number("x", "Centre x", false).number("y", "Centre y", false).number("z", "Centre z", false)
                        .number("radius", "Search radius in blocks, default 64", false).integer("limit", "Maximum results, default 50", false),
                args -> ClientThread.call(() -> entities(args)));
    }

    private static ToolResult status() {
        Minecraft minecraft = Minecraft.getInstance();
        JsonObject json = new JsonObject();
        ReplayServer server = Flashback.getReplayServer();
        boolean inReplay = server != null && Flashback.isInReplay();
        json.addProperty("in_replay", inReplay);
        json.addProperty("recording", Flashback.RECORDER != null);
        json.addProperty("exporting", Flashback.isExporting());
        if (!inReplay) {
            json.addProperty("in_world", minecraft.level != null);
            json.addProperty("in_stage", Stage.inStage());
            if (Stage.current() != null) json.addProperty("stage", Stage.current());
            return ToolResult.json(json);
        }
        FlashbackMeta meta = server.getMetadata();
        json.addProperty("name", meta.name);
        json.addProperty("total_ticks", server.getTotalReplayTicks());
        json.addProperty("replay_tick", server.getReplayTick());
        json.addProperty("cursor_tick", TimelineWindow.getCursorTick());
        json.addProperty("paused", server.replayPaused);
        JsonArray markers = new JsonArray();
        if (meta.replayMarkers != null) {
            for (Map.Entry<Integer, ReplayMarker> entry : ProjectMarkers.onTimeline(meta.replayMarkers).entrySet()) {
                JsonObject marker = new JsonObject();
                marker.addProperty("tick", entry.getKey());
                if (entry.getValue().description() != null) marker.addProperty("description", entry.getValue().description());
                markers.add(marker);
            }
        }
        json.add("markers", markers);
        json.addProperty("tracks", (Number) Editor.<Integer>read(scene -> scene.keyframeTracks.size()));
        Camera camera = minecraft.gameRenderer.mainCamera();
        JsonObject view = new JsonObject();
        view.add("position", vec(camera.position()));
        view.addProperty("yaw", camera.yRot());
        view.addProperty("pitch", camera.xRot());
        json.add("editor_camera", view);
        if (minecraft.level != null) json.addProperty("dimension", minecraft.level.dimension().identifier().toString());
        return ToolResult.json(json);
    }

    private static ToolResult visuals(Args args) {
        EditorState state = Editor.state();
        ReplayVisuals visuals = state.replayVisuals;
        if (args.has("renderSky")) visuals.renderSky = args.bool("renderSky", true);
        if (args.has("renderBlocks")) visuals.renderBlocks = args.bool("renderBlocks", true);
        if (args.has("renderEntities")) visuals.renderEntities = args.bool("renderEntities", true);
        if (args.has("renderPlayers")) visuals.renderPlayers = args.bool("renderPlayers", true);
        if (args.has("renderParticles")) visuals.renderParticles = args.bool("renderParticles", true);
        if (args.has("renderNametags")) visuals.renderNametags = args.bool("renderNametags", true);
        if (args.has("skyColour")) {
            String hex = args.string("skyColour").replace("#", "");
            int rgb;
            try {
                rgb = Integer.parseInt(hex, 16);
            } catch (NumberFormatException exception) {
                throw new ToolException("skyColour must be #RRGGBB");
            }
            visuals.skyColour = new float[]{((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f};
        }
        Editor.changed(state);
        JsonObject json = new JsonObject();
        json.addProperty("renderSky", visuals.renderSky);
        json.addProperty("renderBlocks", visuals.renderBlocks);
        json.addProperty("renderEntities", visuals.renderEntities);
        json.addProperty("renderPlayers", visuals.renderPlayers);
        json.addProperty("renderParticles", visuals.renderParticles);
        json.addProperty("renderNametags", visuals.renderNametags);
        return ToolResult.json(json);
    }

    static ToolResult seek(int tick) throws Exception {
        ClientThread.run(() -> {
            ReplayServer server = Editor.server();
            if (tick < 0 || tick > server.getTotalReplayTicks()) {
                throw new ToolException("Tick " + tick + " is outside the replay (0.." + server.getTotalReplayTicks() + ")");
            }
            server.replayPaused = true;
            server.goToReplayTick(tick);
        });
        ClientThread.waitUntil(() -> {
            ReplayServer server = Flashback.getReplayServer();
            return server == null || server.getReplayTick() == tick;
        }, 20_000, "the replay to reach tick " + tick);
        ClientThread.run(Editor::applyKeyframes);
        ClientThread.waitTicks(3);
        return ToolResult.text("Playhead at tick " + tick);
    }

    private static ToolResult entities(Args args) {
        Editor.server();
        Minecraft minecraft = Minecraft.getInstance();
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        Vec3 centre = new Vec3(args.number("x", camera.x), args.number("y", camera.y), args.number("z", camera.z));
        double radius = args.number("radius", 64);
        List<Entity> found = new ArrayList<>();
        if (minecraft.level != null) {
            for (Entity entity : minecraft.level.entitiesForRendering()) {
                if (entity == minecraft.player || entity == minecraft.getCameraEntity()) continue;
                if (entity.position().distanceTo(centre) <= radius) found.add(entity);
            }
        }
        found.sort(Comparator.comparingDouble(entity -> entity.position().distanceTo(centre)));
        JsonArray list = new JsonArray();
        for (Entity entity : found.subList(0, Math.min(found.size(), args.integer("limit", 50)))) {
            JsonObject json = new JsonObject();
            json.addProperty("uuid", entity.getUUID().toString());
            json.addProperty("type", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
            json.addProperty("name", entity.getName().getString());
            json.add("position", vec(entity.position()));
            json.addProperty("yaw", entity.getYRot());
            list.add(json);
        }
        return ToolResult.json(list);
    }

    private static JsonArray vec(Vec3 vec) {
        JsonArray array = new JsonArray();
        array.add(Math.round(vec.x * 1000) / 1000.0);
        array.add(Math.round(vec.y * 1000) / 1000.0);
        array.add(Math.round(vec.z * 1000) / 1000.0);
        return array;
    }
}
