package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonObject;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.combo_options.AudioCodec;
import com.moulberry.flashback.combo_options.ExportProjection;
import com.moulberry.flashback.combo_options.VideoCodec;
import com.moulberry.flashback.combo_options.VideoContainer;
import com.moulberry.flashback.configuration.FlashbackConfigV1;
import com.moulberry.flashback.exporting.ExportJob;
import com.moulberry.flashback.exporting.ExportSettings;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorState;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.game.Editor;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

public final class ExportTools {
    private static volatile Path lastOutput;
    private static volatile long lastStarted;

    private ExportTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("export_video",
                "Renders the timeline to a video file with Flashback's exporter. Returns at once; poll export_status (or pass wait=true). While exporting, the game is busy and other tools fail.",
                Schema.object().string("name", "File name without extension, default \"vector3_export\"", false)
                        .string("folder", "Output folder, default <game dir>/vector3_exports", false)
                        .integer("start", "First tick, default the editor's export start or 0", false)
                        .integer("end", "Last tick, default the editor's export end or the timeline end", false)
                        .integer("width", "Default 1920", false).integer("height", "Default 1080", false)
                        .number("fps", "Default 60", false)
                        .choice("container", "Default mp4", false, "mp4", "mkv", "mov", "webm", "gif", "png_sequence")
                        .integer("bitrate", "Bits per second, default 20000000", false)
                        .bool("audio", "Record game audio, default false", false)
                        .bool("transparent", "Transparent background (needs the sky turned off with set_replay_visuals, shaders off, and a container with alpha: png_sequence, mov, webm, gif). Default: on when the sky is off and the container supports it", false)
                        .bool("wait", "Block until the export finishes, default false", false),
                ExportTools::export);
        tools.add("export_status", "Reports whether an export is running, its progress and the output file.",
                Schema.object().bool("wait", "Block until the running export finishes (up to 30 minutes)", false),
                args -> {
                    if (args.bool("wait", false)) awaitExport();
                    return status();
                });
    }

    private static ToolResult export(Args args) throws Exception {
        Path folder = args.has("folder") ? Path.of(args.string("folder"))
                : FabricLoader.getInstance().getGameDir().resolve("vector3_exports");
        VideoContainer container = VideoContainer.valueOf(args.string("container", "mp4").toUpperCase(Locale.ROOT));
        Path output = folder.resolve(args.string("name", "vector3_export")
                .replaceAll("[\\\\/:*?\"<>|]", "_") + (container == VideoContainer.PNG_SEQUENCE ? "" : "." + container.extension()));
        Files.createDirectories(container == VideoContainer.PNG_SEQUENCE ? output : folder);
        ClientThread.run(() -> {
            if (Flashback.EXPORT_JOB != null) throw new ToolException("An export is already running");
            ReplayServer server = Editor.server();
            EditorState state = Editor.state();
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null) throw new ToolException("No player");
            EditorState.StartAndEnd range = state.getExportStartAndEnd();
            int start = args.integer("start", range.start() >= 0 ? range.start() : 0);
            int end = args.integer("end", range.end() > start ? range.end() : server.getTotalReplayTicks());
            if (end <= start) throw new ToolException("end must be after start");
            FlashbackConfigV1.SubcategoryInternalExport config = Flashback.getConfig().internalExport;
            boolean alpha = Arrays.asList(VideoContainer.findSupportedContainers(true)).contains(container);
            boolean transparent = args.bool("transparent", !state.replayVisuals.renderSky && alpha);
            if (transparent && !alpha) throw new ToolException(container + " cannot hold transparency; use png_sequence, mov, webm or gif");
            if (transparent && state.replayVisuals.renderSky) throw new ToolException("Turn the sky off (Replay Visuals > Render Sky) for a transparent export");
            VideoCodec[] codecs = container.getSupportedVideoCodecs(transparent);
            VideoCodec codec = Arrays.asList(codecs).contains(config.videoCodec) ? config.videoCodec : codecs[0];
            String[] encoders = codec.getEncoders();
            int encoderIndex = config.selectedVideoEncoder != null && config.selectedVideoEncoder.length > 0 ? config.selectedVideoEncoder[0] : 0;
            String encoder = encoders.length == 0 ? null : encoders[Math.clamp(encoderIndex, 0, encoders.length - 1)];
            AudioCodec[] audioCodecs = container.getSupportedAudioCodecs();
            AudioCodec audio = args.bool("audio", false) && audioCodecs.length > 0
                    ? (Arrays.asList(audioCodecs).contains(config.audioCodec) ? config.audioCodec : audioCodecs[0]) : null;
            ExportSettings settings = new ExportSettings(output.getFileName().toString(), state.copy(), player.position(),
                    player.getYRot(), player.getXRot(), args.integer("width", 1920), args.integer("height", 1080), start, end,
                    ExportProjection.PERSPECTIVE, 1, args.number("fps", 60), true, false, container, codec, encoder,
                    args.integer("bitrate", 20_000_000), transparent, false, true, false, audio, output,
                    container == VideoContainer.PNG_SEQUENCE ? "%04d" : null);
            Flashback.EXPORT_JOB = new ExportJob(settings);
            lastOutput = output;
            lastStarted = System.currentTimeMillis();
        });
        if (args.bool("wait", false)) {
            awaitExport();
            return status();
        }
        return ToolResult.text("Export started: " + output + ". Poll export_status.");
    }

    private static void awaitExport() throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30 * 60_000L;
        Thread.sleep(500);
        while (Flashback.EXPORT_JOB != null) {
            if (System.currentTimeMillis() > deadline) throw new ToolException("Export still running after 30 minutes");
            Thread.sleep(500);
        }
    }

    private static ToolResult status() {
        JsonObject json = new JsonObject();
        ExportJob job = Flashback.EXPORT_JOB;
        json.addProperty("running", job != null);
        if (job != null) {
            json.addProperty("progress", job.progressCount);
            json.addProperty("of", job.progressOutOf);
        }
        if (lastOutput != null) {
            json.addProperty("output", lastOutput.toString());
            json.addProperty("exists", Files.exists(lastOutput));
            json.addProperty("seconds_since_start", (System.currentTimeMillis() - lastStarted) / 1000);
        }
        return ToolResult.json(json);
    }
}
