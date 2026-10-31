package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeRegistry;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframe;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.game.KeyframeJson;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class TrackTools {
    private static final double CAMERA_EYE_HEIGHT = 1.62;

    private TrackTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("list_keyframe_types",
                "Lists every keyframe/track type id (Flashback built-ins such as camera, fov, time_of_day, and Vector3 types such as vector3_shapes, screen VFX, light, look-to).",
                Schema.object(), args -> ClientThread.call(TrackTools::listTypes));
        tools.add("describe_keyframe_type",
                "Returns an example keyframe JSON for a type, built from its default keyframe, so you can see every field. Patch this shape when writing keyframes.",
                Schema.object().string("type", "Keyframe type id", true),
                args -> ClientThread.call(() -> {
                    KeyframeType<?> type = KeyframeJson.type(args.string("type"));
                    JsonObject example = KeyframeJson.defaults(type);
                    KeyframeNotes.addDefaultExtras(type.id(), example);
                    ToolResult result = ToolResult.json(example);
                    String notes = KeyframeNotes.notes(type.id());
                    if (notes != null) result.addText(notes);
                    return result;
                }));
        tools.add("list_tracks", "Lists the timeline tracks of the open replay with their index, type, name and keyframe ticks.",
                Schema.object(), args -> ClientThread.call(TrackTools::listTracks));
        tools.add("get_track", "Returns the full keyframe JSON of one track, optionally limited to a tick range.",
                Schema.object().integer("track", "Track index", true)
                        .integer("from", "First tick (inclusive)", false).integer("to", "Last tick (inclusive)", false),
                args -> ClientThread.call(() -> getTrack(args)));
        tools.add("add_track",
                "Adds a track of the given type and fills it. keyframes maps tick -> JSON patch; the first patch is merged onto the type's default keyframe, each later one onto the previous keyframe, so you only send what changes.",
                Schema.object().string("type", "Keyframe type id", true)
                        .string("name", "Track name", false).integer("color", "Track colour as 0xRRGGBB", false)
                        .json("keyframes", "Map of tick -> keyframe JSON patch", false),
                args -> ClientThread.call(() -> addTrack(args)));
        tools.add("set_keyframes",
                "Creates or changes keyframes on a track. Each patch is deep-merged onto the keyframe at that tick, or onto the nearest earlier (else later) keyframe of the track. A null value removes a field. One undo step.",
                Schema.object().integer("track", "Track index", true).json("keyframes", "Map of tick -> keyframe JSON patch", true),
                args -> ClientThread.call(() -> setKeyframes(args)));
        tools.add("delete_keyframes", "Deletes keyframes at the given ticks of a track. One undo step.",
                Schema.object().integer("track", "Track index", true).integers("ticks", "Ticks to delete", true),
                args -> ClientThread.call(() -> deleteKeyframes(args)));
        tools.add("move_keyframes", "Shifts keyframes of a track by an offset in ticks. Keyframes already at the destinations are replaced. One undo step.",
                Schema.object().integer("track", "Track index", true).integers("ticks", "Ticks to move", true)
                        .integer("offset", "Tick offset, may be negative", true),
                args -> ClientThread.call(() -> moveKeyframes(args)));
        tools.add("delete_tracks", "Deletes whole tracks. One undo step (track names and colours are not restored by undo).",
                Schema.object().integers("tracks", "Track indices", true),
                args -> ClientThread.call(() -> deleteTracks(args)));
        tools.add("set_track", "Renames, recolours, enables or disables a track.",
                Schema.object().integer("track", "Track index", true).string("name", "New name", false)
                        .integer("color", "Colour as 0xRRGGBB", false).bool("enabled", "Whether the track plays", false),
                args -> ClientThread.call(() -> setTrack(args)));
        tools.add("undo", "Undoes the last editor change (AI or user).", Schema.object(),
                args -> ClientThread.call(() -> history(true)));
        tools.add("redo", "Redoes the last undone editor change.", Schema.object(),
                args -> ClientThread.call(() -> history(false)));
    }

    private static ToolResult listTypes() {
        JsonArray types = new JsonArray();
        for (KeyframeType<?> type : KeyframeRegistry.getTypes()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", type.id());
            json.addProperty("name", I18n.get(type.name()));
            types.add(json);
        }
        return ToolResult.json(types);
    }

    private static ToolResult listTracks() {
        return ToolResult.json(Editor.read(scene -> {
            JsonArray tracks = new JsonArray();
            for (int index = 0; index < scene.keyframeTracks.size(); index++) tracks.add(summary(scene.keyframeTracks.get(index), index));
            return tracks;
        }));
    }

    static JsonObject summary(KeyframeTrack track, int index) {
        JsonObject json = new JsonObject();
        json.addProperty("track", index);
        json.addProperty("type", track.keyframeType.id());
        if (track.customName != null) json.addProperty("name", track.customName);
        json.addProperty("enabled", track.enabled);
        JsonArray ticks = new JsonArray();
        Set<String> shapes = new LinkedHashSet<>();
        for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
            ticks.add(entry.getKey());
            if (entry.getValue() instanceof ShapeKeyframe shape) shapes.add(shape.value.shapeId());
        }
        json.add("ticks", ticks);
        if (!shapes.isEmpty()) {
            JsonArray ids = new JsonArray();
            shapes.forEach(ids::add);
            json.add("shapes", ids);
        }
        return json;
    }

    private static ToolResult getTrack(Args args) {
        int index = args.integer("track");
        int from = args.integer("from", Integer.MIN_VALUE);
        int to = args.integer("to", Integer.MAX_VALUE);
        return ToolResult.json(Editor.read(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            JsonObject json = summary(track, index);
            json.remove("ticks");
            JsonObject keyframes = new JsonObject();
            for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.subMap(from, true, to, true).entrySet()) {
                keyframes.add(String.valueOf(entry.getKey()), KeyframeJson.write(entry.getValue()));
            }
            json.add("keyframes", keyframes);
            return json;
        }));
    }

    private static ToolResult addTrack(Args args) {
        KeyframeType<?> type = KeyframeJson.type(args.string("type"));
        JsonObject patches = args.has("keyframes") ? args.object("keyframes") : new JsonObject();
        int index = addTrack(type, args.string("name", null), args.has("color") ? args.integer("color") : null, patches,
                () -> {
                    JsonObject base = KeyframeJson.defaults(type);
                    KeyframeNotes.addDefaultExtras(type.id(), base);
                    return base;
                }, "add " + type.id() + " track");
        return ToolResult.json(Editor.read(scene -> summary(scene.keyframeTracks.get(index), index)));
    }

    static int addTrack(KeyframeType<?> type, @Nullable String name, @Nullable Integer color, JsonObject patches,
            Supplier<JsonObject> fallback, String description) {
        Map<Integer, JsonObject> resolved = resolve(new TreeMap<>(), patches, fallback);
        return Editor.write(scene -> {
            int index = scene.keyframeTracks.size();
            List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
            redo.add(new EditorSceneHistoryAction.AddTrack(type, index));
            resolved.forEach((tick, json) -> redo.add(new EditorSceneHistoryAction.SetKeyframe(type, index, tick, KeyframeJson.read(json, type))));
            undo.add(new EditorSceneHistoryAction.RemoveTrack(type, index));
            Editor.push(scene, description, undo, redo);
            KeyframeTrack track = scene.keyframeTracks.get(index);
            if (name != null) track.customName = name;
            if (color != null) track.customColour = 0xFF000000 | color;
            return index;
        });
    }

    private static ToolResult setKeyframes(Args args) {
        int index = args.integer("track");
        JsonObject patches = args.object("keyframes");
        Editor.write(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            writeKeyframes(scene, index, keyframe -> true, patches, () -> KeyframeJson.defaults(track.keyframeType),
                    "set " + patches.size() + " keyframes");
            return null;
        });
        return ToolResult.json(Editor.read(scene -> summary(scene.keyframeTracks.get(index), index)));
    }

    static void writeKeyframes(EditorScene scene, int index, Predicate<Keyframe> bases, JsonObject patches,
            Supplier<JsonObject> fallback, String description) {
        KeyframeTrack track = Editor.track(scene, index);
        KeyframeType<?> type = track.keyframeType;
        TreeMap<Integer, JsonObject> existing = new TreeMap<>();
        track.keyframesByTick.forEach((tick, keyframe) -> {
            if (bases.test(keyframe)) existing.put(tick, KeyframeJson.write(keyframe));
        });
        Map<Integer, JsonObject> resolved = resolve(existing, patches, fallback);
        List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
        resolved.forEach((tick, json) -> {
            redo.add(new EditorSceneHistoryAction.SetKeyframe(type, index, tick, KeyframeJson.read(json, type)));
            Keyframe old = track.keyframesByTick.get(tick);
            undo.add(old == null ? new EditorSceneHistoryAction.RemoveKeyframe(type, index, tick)
                    : new EditorSceneHistoryAction.SetKeyframe(type, index, tick, old.copy()));
        });
        Editor.push(scene, description, undo, redo);
    }

    private static Map<Integer, JsonObject> resolve(TreeMap<Integer, JsonObject> working, JsonObject patches, Supplier<JsonObject> fallback) {
        TreeMap<Integer, JsonObject> sorted = new TreeMap<>();
        for (Map.Entry<String, JsonElement> entry : patches.entrySet()) {
            int tick;
            try {
                tick = Integer.parseInt(entry.getKey().trim());
            } catch (NumberFormatException exception) {
                throw new ToolException("Keyframe keys must be ticks, got '" + entry.getKey() + "'");
            }
            if (!entry.getValue().isJsonObject()) throw new ToolException("Keyframe at tick " + tick + " must be a JSON object");
            sorted.put(tick, entry.getValue().getAsJsonObject());
        }
        TreeMap<Integer, JsonObject> resolved = new TreeMap<>();
        for (Map.Entry<Integer, JsonObject> entry : sorted.entrySet()) {
            int tick = entry.getKey();
            JsonObject base = working.get(tick);
            if (base == null) {
                Map.Entry<Integer, JsonObject> near = working.floorEntry(tick);
                if (near == null) near = working.ceilingEntry(tick);
                base = near != null ? near.getValue().deepCopy() : fallback.get();
                base.remove("vector3_group");
            }
            JsonObject merged = base.deepCopy();
            KeyframeJson.merge(merged, eyeToPosition(entry.getValue()));
            if (base.has("type")) merged.add("type", base.get("type"));
            resolved.put(tick, merged);
            working.put(tick, merged);
        }
        return resolved;
    }

    private static JsonObject eyeToPosition(JsonObject patch) {
        if (!patch.has("eye")) return patch;
        JsonArray eye = patch.getAsJsonArray("eye");
        if (eye == null || eye.size() != 3) throw new ToolException("eye must be [x, y, z]");
        JsonObject copy = patch.deepCopy();
        copy.remove("eye");
        JsonArray position = new JsonArray();
        position.add(eye.get(0).getAsDouble());
        position.add(eye.get(1).getAsDouble() - CAMERA_EYE_HEIGHT);
        position.add(eye.get(2).getAsDouble());
        copy.add("position", position);
        return copy;
    }

    private static ToolResult deleteKeyframes(Args args) {
        int index = args.integer("track");
        List<Integer> ticks = args.integers("ticks");
        int removed = Editor.write(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
            for (int tick : ticks) {
                Keyframe old = track.keyframesByTick.get(tick);
                if (old == null) continue;
                redo.add(new EditorSceneHistoryAction.RemoveKeyframe(track.keyframeType, index, tick));
                undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, tick, old.copy()));
            }
            if (!redo.isEmpty()) Editor.push(scene, "delete " + redo.size() + " keyframes", undo, redo);
            return redo.size();
        });
        return ToolResult.text("Deleted " + removed + " keyframes");
    }

    private static ToolResult moveKeyframes(Args args) {
        int index = args.integer("track");
        List<Integer> ticks = args.integers("ticks");
        int offset = args.integer("offset");
        Editor.write(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            KeyframeType<?> type = track.keyframeType;
            Map<Integer, Keyframe> moving = new TreeMap<>();
            for (int tick : ticks) {
                Keyframe keyframe = track.keyframesByTick.get(tick);
                if (keyframe != null) moving.put(tick, keyframe);
            }
            if (moving.isEmpty()) throw new ToolException("None of those ticks hold a keyframe");
            List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
            moving.keySet().forEach(tick -> redo.add(new EditorSceneHistoryAction.RemoveKeyframe(type, index, tick)));
            moving.forEach((tick, keyframe) -> redo.add(new EditorSceneHistoryAction.SetKeyframe(type, index, tick + offset, keyframe.copy())));
            moving.keySet().forEach(tick -> {
                int target = tick + offset;
                Keyframe overwritten = track.keyframesByTick.get(target);
                undo.add(overwritten != null && !moving.containsKey(target)
                        ? new EditorSceneHistoryAction.SetKeyframe(type, index, target, overwritten.copy())
                        : new EditorSceneHistoryAction.RemoveKeyframe(type, index, target));
            });
            moving.forEach((tick, keyframe) -> undo.add(new EditorSceneHistoryAction.SetKeyframe(type, index, tick, keyframe.copy())));
            Editor.push(scene, "move " + moving.size() + " keyframes", undo, redo);
            return null;
        });
        return ToolResult.json(Editor.read(scene -> summary(scene.keyframeTracks.get(index), index)));
    }

    private static ToolResult deleteTracks(Args args) {
        List<Integer> indices = new ArrayList<>(new TreeSet<>(args.integers("tracks")));
        Editor.history(scene -> {
            for (int index : indices) Editor.track(scene, index);
            List<EditorSceneHistoryAction> undo = new ArrayList<>(), redo = new ArrayList<>();
            for (int i = indices.size() - 1; i >= 0; i--) {
                int index = indices.get(i);
                redo.add(new EditorSceneHistoryAction.RemoveTrack(scene.keyframeTracks.get(index).keyframeType, index));
            }
            for (int index : indices) {
                KeyframeTrack track = scene.keyframeTracks.get(index);
                undo.add(new EditorSceneHistoryAction.AddTrack(track.keyframeType, index));
                track.keyframesByTick.forEach((tick, keyframe) ->
                        undo.add(new EditorSceneHistoryAction.SetKeyframe(track.keyframeType, index, tick, keyframe.copy())));
            }
            Editor.push(scene, "delete " + indices.size() + " tracks", undo, redo);
        });
        return ToolResult.text("Deleted tracks " + indices + "; later tracks shifted down");
    }

    private static ToolResult setTrack(Args args) {
        int index = args.integer("track");
        return ToolResult.json(Editor.write(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            if (args.has("name")) track.customName = args.string("name");
            if (args.has("color")) track.customColour = 0xFF000000 | args.integer("color");
            if (args.has("enabled")) track.enabled = args.bool("enabled", true);
            return summary(track, index);
        }));
    }

    private static ToolResult history(boolean undo) {
        List<String> messages = new ArrayList<>();
        Editor.history(scene -> {
            if (undo) scene.undo(messages::add);
            else scene.redo(messages::add);
        });
        return ToolResult.text(messages.isEmpty() ? "Nothing to " + (undo ? "undo" : "redo") : String.join("\n", messages));
    }
}
