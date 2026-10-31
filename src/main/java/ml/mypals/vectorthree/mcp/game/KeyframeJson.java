package ml.mypals.vectorthree.mcp.game;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.moulberry.flashback.FlashbackGson;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeRegistry;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.combo_options.TrackingBodyPart;
import com.moulberry.flashback.keyframe.impl.AudioKeyframe;
import com.moulberry.flashback.keyframe.impl.BlockOverrideKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraOrbitKeyframe;
import com.moulberry.flashback.keyframe.impl.CameraShakeKeyframe;
import com.moulberry.flashback.keyframe.impl.FOVKeyframe;
import com.moulberry.flashback.keyframe.impl.FreezeKeyframe;
import com.moulberry.flashback.keyframe.impl.TickrateKeyframe;
import com.moulberry.flashback.keyframe.impl.TimeOfDayKeyframe;
import com.moulberry.flashback.keyframe.impl.TimelapseKeyframe;
import com.moulberry.flashback.keyframe.impl.TrackEntityKeyframe;
import ml.mypals.vectorthree.fb.custom.CustomKeyframeType;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

public final class KeyframeJson {
    private KeyframeJson() {}

    private static Gson gson() {
        return FlashbackGson.COMPRESSED;
    }

    public static KeyframeType<?> type(String id) {
        for (KeyframeType<?> type : KeyframeRegistry.getTypes()) {
            if (type.id().equals(id)) return type;
        }
        throw new ToolException("Unknown keyframe type '" + id + "'. Use list_keyframe_types.");
    }

    public static JsonObject write(Keyframe keyframe) {
        return gson().toJsonTree(keyframe, Keyframe.class).getAsJsonObject();
    }

    public static Keyframe read(JsonObject json, KeyframeType<?> expected) {
        Keyframe keyframe;
        try {
            keyframe = gson().fromJson(json, Keyframe.class);
        } catch (RuntimeException exception) {
            throw new ToolException("Invalid keyframe JSON: " + exception.getMessage());
        }
        if (keyframe == null) throw new ToolException("Keyframe JSON produced nothing");
        if (keyframe.keyframeType() != expected) {
            throw new ToolException("Keyframe is of type " + keyframe.keyframeType().id() + " but the track holds " + expected.id());
        }
        return keyframe;
    }

    public static JsonObject defaults(KeyframeType<?> type) {
        Keyframe keyframe;
        try {
            keyframe = type instanceof CustomKeyframeType<?> custom ? custom.defaultKeyframe() : type.createDirect();
        } catch (RuntimeException exception) {
            throw new ToolException("Keyframe type " + type.id() + " has no default keyframe: " + exception.getMessage());
        }
        if (keyframe == null) keyframe = fallback(type.id());
        if (keyframe == null) throw new ToolException("Keyframe type " + type.id() + " cannot be created directly");
        return write(keyframe);
    }

    private static @Nullable Keyframe fallback(String id) {
        return switch (id) {
            case "FOV" -> new FOVKeyframe(70);
            case "SPEED" -> new TickrateKeyframe(20);
            case "TIMELAPSE" -> new TimelapseKeyframe(0);
            case "TIME_OF_DAY" -> new TimeOfDayKeyframe(6000);
            case "FREEZE" -> new FreezeKeyframe(true, 0);
            case "BLOCK_OVERRIDE" -> new BlockOverrideKeyframe();
            case "AUDIO" -> new AudioKeyframe(Path.of("C:/music/example.ogg"));
            case "CAMERA_SHAKE" -> new CameraShakeKeyframe(1, 0.5f, 1, 0.5f, false);
            case "CAMERA_ORBIT" -> {
                Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
                yield new CameraOrbitKeyframe(new Vector3d(eye.x, eye.y, eye.z), 5, 0, 0);
            }
            case "TRACK_ENTITY" -> new TrackEntityKeyframe(new UUID(0, 0), TrackingBodyPart.values()[0], 0, 0,
                    new Vector3d(), new Vector3d(), 0);
            default -> null;
        };
    }

    public static Keyframe patched(JsonObject base, JsonObject patch, KeyframeType<?> type) {
        JsonObject merged = base.deepCopy();
        merge(merged, patch);
        if (base.has("type")) merged.add("type", base.get("type"));
        return read(merged, type);
    }

    public static void merge(JsonObject target, JsonObject patch) {
        for (Map.Entry<String, JsonElement> entry : patch.entrySet()) {
            JsonElement value = entry.getValue();
            if (value.isJsonNull()) {
                target.remove(entry.getKey());
            } else if (value.isJsonObject() && target.has(entry.getKey()) && target.get(entry.getKey()).isJsonObject()) {
                merge(target.getAsJsonObject(entry.getKey()), value.getAsJsonObject());
            } else {
                target.add(entry.getKey(), value.deepCopy());
            }
        }
    }
}
