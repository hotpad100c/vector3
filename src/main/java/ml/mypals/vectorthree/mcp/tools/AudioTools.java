package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.moulberry.flashback.keyframe.Keyframe;
import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.keyframe.impl.AudioKeyframe;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.core.clips.AudioEnvelope;
import ml.mypals.vectorthree.core.clips.AudioLevel;
import ml.mypals.vectorthree.core.clips.AudioTrim;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.game.KeyframeJson;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;

import java.nio.file.Files;
import java.nio.file.Path;

public final class AudioTools {
    private AudioTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("add_audio",
                "Puts a music or sound file on a new Audio track. The returned beats are timeline ticks where a drum-like hit lands, "
                        + "for lining cuts and transitions up with the music. Export with audio=true to hear it in the video. "
                        + "Change it later with set_keyframes (fields vector3_audio_volume, vector3_audio_pitch, vector3_audio_in, "
                        + "vector3_audio_length, vector3_audio_fade_in, vector3_audio_fade_out, path).",
                Schema.object().string("file", "Absolute path to an mp3, ogg, wav, flac or opus file", true)
                        .integer("tick", "Timeline tick where it starts, default 0", false)
                        .number("volume", "0 to 2, default 1", false).number("pitch", "0.25 to 4, default 1 (also changes speed)", false)
                        .integer("trim_in", "Ticks into the file to start from, default 0", false)
                        .integer("trim_length", "Ticks to play, default the rest of the file", false)
                        .integer("fade_in", "Ticks to fade in, default 0", false).integer("fade_out", "Ticks to fade out, default 0", false)
                        .string("name", "Track name", false),
                args -> ClientThread.call(() -> add(args)));
        tools.add("get_audio_beats", "Detects the beats of an audio keyframe and returns them as timeline ticks, with the file's length.",
                Schema.object().integer("track", "Audio track index", true).integer("tick", "Tick of the audio keyframe, default the track's first", false),
                args -> ClientThread.call(() -> beats(args)));
    }

    private static ToolResult add(Args args) {
        Editor.server();
        Path file = Path.of(args.string("file"));
        if (!file.isAbsolute() || !Files.isRegularFile(file)) throw new ToolException("No audio file at " + file);
        float volume = (float) args.number("volume", 1), pitch = (float) args.number("pitch", 1);
        if (volume < 0 || volume > 2) throw new ToolException("volume must be 0..2");
        if (pitch < 0.25f || pitch > 4) throw new ToolException("pitch must be 0.25..4");
        AudioKeyframe audio = new AudioKeyframe(file);
        ((AudioTrim) audio).vector3$setAudioTrim(Math.max(0, args.integer("trim_in", 0)), args.integer("trim_length", -1));
        ((AudioLevel) audio).vector3$setLevel(volume, pitch);
        ((AudioEnvelope) audio).vector3$setFades(Math.max(0, args.integer("fade_in", 0)), Math.max(0, args.integer("fade_out", 0)));
        if (((AudioTrim) audio).vector3$audioTicks() < 0) throw new ToolException("Could not decode " + file);
        ((AudioEnvelope) audio).vector3$setBeats(((AudioEnvelope) audio).vector3$detectBeats());
        int tick = args.integer("tick", 0);
        KeyframeType<?> type = KeyframeJson.type("AUDIO");
        JsonObject base = KeyframeJson.write(audio);
        JsonObject patches = new JsonObject();
        patches.add(String.valueOf(tick), new JsonObject());
        int index = TrackTools.addTrack(type, args.string("name", file.getFileName().toString()), null, patches, base::deepCopy,
                "add audio " + file.getFileName());
        JsonObject json = describe(audio, tick);
        json.addProperty("track", index);
        return ToolResult.json(json);
    }

    private static ToolResult beats(Args args) {
        int index = args.integer("track");
        return ToolResult.json(Editor.read(scene -> {
            KeyframeTrack track = Editor.track(scene, index);
            var entry = args.has("tick") ? track.keyframesByTick.floorEntry(args.integer("tick")) : track.keyframesByTick.firstEntry();
            if (entry == null || !(entry.getValue() instanceof AudioKeyframe audio)) throw new ToolException("No audio keyframe there");
            return describe(audio, entry.getKey());
        }));
    }

    private static JsonObject describe(Keyframe keyframe, int tick) {
        AudioTrim trim = (AudioTrim) keyframe;
        float pitch = ((AudioLevel) keyframe).vector3$pitch();
        int[] beats = ((AudioEnvelope) keyframe).vector3$detectBeats();
        int in = trim.vector3$audioIn(), length = trim.vector3$audioLength(), total = trim.vector3$audioTicks();
        int end = length < 0 ? total : in + length;
        JsonArray timeline = new JsonArray();
        for (int beat : beats) {
            if (beat >= in && beat < end) timeline.add(tick + Math.round((beat - in) / pitch));
        }
        JsonObject json = new JsonObject();
        json.addProperty("start_tick", tick);
        json.addProperty("end_tick", tick + Math.round((end - in) / pitch));
        json.addProperty("file_ticks", total);
        json.add("beats", timeline);
        return json;
    }
}
