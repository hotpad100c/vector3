package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.ryansrenderingkit.shape.minecraftBuiltIn.TextShape;
import ml.mypals.vectorthree.core.shape.ShapeState;
import ml.mypals.vectorthree.core.shape.text.TextAnimation;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframe;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframeType;
import ml.mypals.vectorthree.mc.shape.ShapeTrackRegistry;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.game.KeyframeJson;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ShapeTools {
    private ShapeTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("list_shape_types", "Lists the shape types create_shape accepts (cuboid, sphere, text, block, item, entity, obj, image, video, particle, area, blast, ...).",
                Schema.object(), args -> ClientThread.call(ShapeTools::listTypes));
        tools.add("describe_shape", "Returns the default shape state JSON of a shape type: every field you can set in create_shape / set_shape_keyframes.",
                Schema.object().string("type", "Shape type id", true),
                args -> ClientThread.call(() -> {
                    String type = args.string("type");
                    return ToolResult.json(KeyframeJson.write(new ShapeKeyframe(newState(type))).get("shape")).addText(notes(type));
                }));
        tools.add("list_shapes", "Lists the shapes in the replay: id, type, name, parent, and which tracks/ticks hold their keyframes.",
                Schema.object(), args -> ClientThread.call(ShapeTools::listShapes));
        tools.add("create_shape",
                "Creates a shape on a new Shape track. keyframes maps tick -> shape fields (x, y, z, pitch, yaw, roll, scaleX.., sizeX.., color, visible, text: {...}, model, screen, ...). "
                        + "Each tick is merged onto the previous one, so later ticks only need the fields that change. Colours may be \"#RRGGBB\" or \"#AARRGGBB\". "
                        + "Put \"interpolation_type\" (SMOOTH, LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, HOLD, HERMITE) beside the fields to set the keyframe's easing. "
                        + "Without a position the shape starts 3 blocks in front of the editor camera.",
                Schema.object().string("type", "Shape type id", true).string("name", "Shape and track name", false)
                        .json("keyframes", "Map of tick -> shape field patch", true),
                args -> ClientThread.call(() -> createShape(args)));
        tools.add("set_shape_keyframes",
                "Adds or changes keyframes of an existing shape (by id). Each tick is merged onto the shape's keyframe at or before it. Same field format as create_shape.",
                Schema.object().string("shape", "Shape id", true).json("keyframes", "Map of tick -> shape field patch", true),
                args -> ClientThread.call(() -> setShapeKeyframes(args)));
    }

    private static ToolResult listTypes() {
        JsonArray types = new JsonArray();
        for (ShapeTrackRegistry.Definition definition : ShapeTrackRegistry.definitions()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", definition.id());
            json.addProperty("name", I18n.get(definition.name()));
            types.add(json);
        }
        return ToolResult.json(types);
    }

    private static ShapeState newState(String type) {
        if (ShapeTrackRegistry.definition(type) == null) throw new ToolException("Unknown shape type '" + type + "'. Use list_shape_types.");
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        Vector3fc forward = camera.forwardVector();
        return ShapeState.create(type, "vector3:timeline/" + UUID.randomUUID(),
                eye.x + forward.x() * 3, eye.y + forward.y() * 3, eye.z + forward.z() * 3);
    }

    private static String notes(String type) {
        String placement = switch (type) {
            case "block" -> "x/y/z is the block's minimum corner, like a block position.";
            case "line", "line_strip" -> "points are world coordinates (x/y/z does not move them); lineWidth is in screen pixels. "
                    + "Line colour alpha does not fade the line: fade it with visible or scale instead.";
            case "arrow" -> "points are world coordinates (x/y/z does not move them); lineWidth is in blocks (0.05-0.2 is typical).";
            case "area", "blast" -> "points[0] and points[1] are the source region's corners in world coordinates; "
                    + "x/y/z is where the centre of the copy goes. While visible is false the source blocks stay in place.";
            case "text" -> "x/y/z is the centre. text.billboard: FIXED, VERTICAL, HORIZONTAL or ALL. text.inAnimation / outAnimation: "
                    + "typewriter, reverse, center, word, line, scramble. text.font: a font id (minecraft:default) or an absolute "
                    + ".ttf/.otf path such as C:/Windows/Fonts/arial.ttf. text.value accepts JSON text or section-sign formatting.";
            default -> "x/y/z is the shape's centre; sizeX/Y/Z are its dimensions in blocks.";
        };
        return placement + " With parentShapeId set, x/y/z, rotation, scale and line points are in the parent's local space. "
                + "visible is per shape: hiding a parent does not hide its children. Booleans such as visible switch exactly at the "
                + "keyframe that changes them. Rotations are degrees.";
    }

    private static ToolResult listShapes() {
        return ToolResult.json(Editor.read(scene -> {
            Map<String, JsonObject> shapes = new LinkedHashMap<>();
            for (int index = 0; index < scene.keyframeTracks.size(); index++) {
                KeyframeTrack track = scene.keyframeTracks.get(index);
                for (Map.Entry<Integer, Keyframe> entry : track.keyframesByTick.entrySet()) {
                    if (!(entry.getValue() instanceof ShapeKeyframe keyframe)) continue;
                    ShapeState state = keyframe.value;
                    JsonObject json = shapes.computeIfAbsent(state.shapeId(), id -> {
                        JsonObject shape = new JsonObject();
                        shape.addProperty("id", id);
                        shape.addProperty("type", state.shapeType());
                        if (state.name() != null && !state.name().isBlank()) shape.addProperty("name", state.name());
                        if (state.parentShapeId() != null && !state.parentShapeId().isBlank()) shape.addProperty("parent", state.parentShapeId());
                        shape.add("tracks", new JsonObject());
                        return shape;
                    });
                    JsonObject tracks = json.getAsJsonObject("tracks");
                    String key = String.valueOf(index);
                    if (!tracks.has(key)) tracks.add(key, new JsonArray());
                    tracks.getAsJsonArray(key).add(entry.getKey());
                }
            }
            JsonArray list = new JsonArray();
            shapes.values().forEach(list::add);
            return list;
        }));
    }

    private static ToolResult createShape(Args args) {
        ShapeState state = newState(args.string("type"));
        String name = args.string("name", null);
        if (name != null) state = state.withName(name);
        JsonObject base = KeyframeJson.write(new ShapeKeyframe(state));
        int index = TrackTools.addTrack(ShapeKeyframeType.INSTANCE, name, null, wrap(args.object("keyframes")),
                () -> base.deepCopy(), "create " + state.shapeType());
        JsonObject result = new JsonObject();
        result.addProperty("shape", state.shapeId());
        result.addProperty("track", index);
        return ToolResult.json(result);
    }

    private static ToolResult setShapeKeyframes(Args args) {
        String id = args.string("shape");
        JsonObject patches = wrap(args.object("keyframes"));
        int index = Editor.write(scene -> {
            for (int i = 0; i < scene.keyframeTracks.size(); i++) {
                for (Keyframe keyframe : scene.keyframeTracks.get(i).keyframesByTick.values()) {
                    if (keyframe instanceof ShapeKeyframe shape && shape.value.shapeId().equals(id)) {
                        JsonObject fallback = KeyframeJson.write(shape);
                        TrackTools.writeKeyframes(scene, i, candidate -> candidate instanceof ShapeKeyframe other && other.value.shapeId().equals(id),
                                patches, fallback::deepCopy, "animate shape");
                        return i;
                    }
                }
            }
            throw new ToolException("No shape with id " + id + ". Use list_shapes.");
        });
        return ToolResult.json(Editor.read(scene -> TrackTools.summary(scene.keyframeTracks.get(index), index)));
    }

    private static JsonObject wrap(JsonObject patches) {
        JsonObject wrapped = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : patches.entrySet()) {
            if (!entry.getValue().isJsonObject()) throw new ToolException("Keyframe at tick " + entry.getKey() + " must be a JSON object");
            JsonObject fields = entry.getValue().getAsJsonObject().deepCopy();
            JsonObject keyframe = new JsonObject();
            JsonElement interpolation = fields.remove("interpolation_type");
            if (interpolation != null) keyframe.add("interpolation_type", interpolation);
            colours(fields);
            if (fields.has("text") && fields.get("text").isJsonObject()) checkText(fields.getAsJsonObject("text"));
            keyframe.add("shape", fields);
            wrapped.add(entry.getKey(), keyframe);
        }
        return wrapped;
    }

    private static void checkText(JsonObject text) {
        check(text, "billboard", Arrays.stream(TextShape.BillBoardMode.values()).map(Enum::name).toList());
        List<String> animations = Arrays.stream(TextAnimation.values()).map(TextAnimation::id).toList();
        check(text, "inAnimation", animations);
        check(text, "outAnimation", animations);
    }

    private static void check(JsonObject json, String field, List<String> allowed) {
        if (!json.has(field) || json.get(field).isJsonNull()) return;
        String value = json.get(field).getAsString();
        if (!allowed.contains(value)) throw new ToolException("text." + field + " must be one of " + allowed + ", got \"" + value + "\"");
    }

    private static void colours(JsonObject json) {
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            JsonElement value = entry.getValue();
            if (value.isJsonObject()) {
                colours(value.getAsJsonObject());
            } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                    && entry.getKey().toLowerCase().matches(".*colou?r") && value.getAsString().startsWith("#")) {
                entry.setValue(new JsonPrimitive(hex(value.getAsString())));
            }
        }
    }

    private static int hex(String text) {
        String digits = text.substring(1);
        try {
            long value = Long.parseLong(digits, 16);
            return (int) (digits.length() <= 6 ? 0xFF000000L | value : value);
        } catch (NumberFormatException exception) {
            throw new ToolException("Bad colour " + text);
        }
    }
}
