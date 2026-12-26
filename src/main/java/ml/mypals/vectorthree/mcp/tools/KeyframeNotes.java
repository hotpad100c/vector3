package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.moulberry.flashback.combo_options.TrackingBodyPart;
import ml.mypals.vectorthree.core.camera.shake.ShakeParams;
import ml.mypals.vectorthree.core.fade.ScreenVFX;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

final class KeyframeNotes {
    private static final Gson GSON = new Gson();

    private KeyframeNotes() {}

    static void addDefaultExtras(String type, JsonObject example) {
        switch (type) {
            case "CAMERA_SHAKE" -> {
                if (!example.has("vector3_shake")) example.add("vector3_shake", GSON.toJsonTree(ShakeParams.DEFAULT));
            }
            case "CAMERA_ORBIT" -> {
                if (!example.has("vector3_tilt_x")) example.addProperty("vector3_tilt_x", 0);
                if (!example.has("vector3_tilt_z")) example.addProperty("vector3_tilt_z", 0);
            }
            case "AUDIO" -> {
                if (!example.has("vector3_audio_in")) example.addProperty("vector3_audio_in", 0);
                if (!example.has("vector3_audio_length")) example.addProperty("vector3_audio_length", -1);
                if (!example.has("vector3_audio_volume")) example.addProperty("vector3_audio_volume", 1);
                if (!example.has("vector3_audio_pitch")) example.addProperty("vector3_audio_pitch", 1);
                if (!example.has("vector3_audio_fade_in")) example.addProperty("vector3_audio_fade_in", 0);
                if (!example.has("vector3_audio_fade_out")) example.addProperty("vector3_audio_fade_out", 0);
            }
            default -> {}
        }
    }

    static @Nullable String notes(String type) {
        return switch (type) {
            case "CAMERA" -> "position is the camera entity's feet; the lens is 1.62 blocks higher. Write \"eye\": [x, y, z] "
                    + "instead of \"position\" to place the lens directly. yaw/pitch/roll are degrees.";
            case "CAMERA_ORBIT" -> "Orbits center at distance; yaw/pitch are degrees. vector3_tilt_x / vector3_tilt_z tilt the orbit plane (degrees).";
            case "TRACK_ENTITY" -> "The camera follows an entity. target is its uuid (list_entities); bodyPart is one of "
                    + Arrays.stream(TrackingBodyPart.values()).map(Enum::name).collect(Collectors.joining(", "))
                    + "; yawOffset/pitchOffset/roll are degrees; positionOffset is in world axes, viewOffset turns with the camera. "
                    + "Optional: vector3_model_part follows one model part instead of bodyPart (a part name from list_pose_parts), and "
                    + "vector3_follow_part_rotation true also turns the camera with that part.";
            case "CAMERA_SHAKE" -> "vector3_shake adds roll shake (rollFrequency, rollAmplitude), position shake along the camera's axes in metres "
                    + "(positionFrequency, positionX/Y/Z), fractal noise (octaves 1-" + ShakeParams.MAX_OCTAVES + ", roughness 0-1) and seed. "
                    + "Presets (copy the values):" + presets();
            case "FREEZE" -> "Freeze keyframes work in pairs, in tick order on the track (1st with 2nd, 3rd with 4th...): between the two the "
                    + "world stands still and the timeline grows by their distance, so the replay carries on after the second one from where "
                    + "it froze and everything later on the timeline keeps its timing. freeze (true/false) is ignored; freezeDelay (0-10) of the "
                    + "first one slows the world down into the freeze. A last freeze without a partner freezes the world to the end of the "
                    + "timeline without growing it.";
            case "AUDIO" -> "Prefer add_audio, which also returns the beats. path is an absolute file path; vector3_audio_in / vector3_audio_length "
                    + "trim the file in ticks (-1 = to the end); volume 0-2; pitch 0.25-4; fades in ticks.";
            case "vector3_fade" -> "Screen VFX. effects is the ordered list of effects that run, from " + String.join(", ", ScreenVFX.EFFECTS)
                    + ". Where each effect's parameters live: grade -> grading{...} (exposure in EV; temperature, tint, hue, saturation, "
                    + "contrast are percentages -100..100, e.g. saturation -100 for black and white); "
                    + "bloom -> bloom{...}; dof -> dof{...} plus focusDistance, focusRange, dofMode (0 both, 1 near, 2 far, 3 distance); "
                    + "vignette -> vignette, vignetteRadius; lut -> lut (resource id or file path), lutStrength; grain -> grain{...}; "
                    + "pixelation -> pixelation{...}; lens -> lens{...}; flare, auto_exposure (exposure), motion_blur (motion), panini, ao, ssr, "
                    + "god_rays (rays), blur -> additional{...}; fade -> red, green, blue (0-1) and opacity. Values interpolate between keyframes.";
            case "vector3_light" -> "type is POINT, SPOT or AREA. position is world coordinates (relative to parent when parent is a shape id); "
                    + "red/green/blue 0-1; intensity up to 100; radius in blocks; volume = volumetric fog strength; shadow 0-1; direction is a vector "
                    + "(SPOT, AREA); innerAngle/outerAngle in degrees (SPOT); areaWidth/areaHeight/areaReach in blocks (AREA).";
            case "vector3_look_to" -> "From this keyframe until one with endsScope true, the camera looks at the target. kind is POSITION (x, y, z), "
                    + "ENTITY (entity = uuid from list_entities, bodyPart HEAD, BODY or ROOT) or SHAPE (shapeId).";
            case "vector3_dolly_zoom" -> "From this keyframe until one with endsScope true, the dolly zoom drives the camera completely and CAMERA "
                    + "keyframes are ignored: the lens sits distance blocks from the target, looking along yaw/pitch (degrees), and the FOV is set "
                    + "so frameHeight blocks fill the frame height at the target. These fields are the shot, not reference values. For the classic "
                    + "effect keep frameHeight and change distance between two keyframes (e.g. 10 -> 42). The interpolation of BOTH keyframes of a "
                    + "segment matters: HOLD on either one freezes the segment at the first keyframe's values, so use LINEAR, SMOOTH or EASE_* there. "
                    + "target.kind is POSITION, ENTITY or SHAPE (same fields as look-to).";
            case "vector3_entity_pose" -> "entity is a world entity uuid (list_entities) or the uuid list_pose_parts gives for an entity/obj shape. "
                    + "mode is ABSOLUTE (rotations replace the animation) or ADDITIVE (added on top). parts maps a part name (list_pose_parts) to "
                    + "{rotate, move, xRot, yRot, zRot (degrees), x, y, z (offset)}; only parts with rotate/move true are changed.";
            default -> null;
        };
    }

    private static String presets() {
        StringBuilder text = new StringBuilder();
        for (ShakeParams.Preset preset : ShakeParams.Preset.values()) {
            text.append(' ').append(preset.name().toLowerCase(Locale.ROOT)).append(": frequencyX ").append(preset.frequencyX)
                    .append(", amplitudeX ").append(preset.amplitudeX).append(", frequencyY ").append(preset.frequencyY)
                    .append(", amplitudeY ").append(preset.amplitudeY).append(", vector3_shake ").append(GSON.toJson(preset.params)).append(';');
        }
        return text.toString();
    }
}
