package ml.mypals.vectorthree.mcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.state.EditorStateManager;
import ml.mypals.vectorthree.fb.clips.EmptyProject;
import ml.mypals.vectorthree.mcp.game.ClientThread;
import ml.mypals.vectorthree.mcp.tool.Args;
import ml.mypals.vectorthree.mcp.tool.Schema;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import ml.mypals.vectorthree.mcp.tool.ToolRegistry;
import ml.mypals.vectorthree.mcp.tool.ToolResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public final class ProjectTools {
    private static final long OPEN_TIMEOUT_MS = 180_000;

    private ProjectTools() {}

    public static void register(ToolRegistry tools) {
        tools.add("list_replays", "Lists the replay files in Flashback's replay folder, newest first.",
                Schema.object(), args -> ClientThread.call(ProjectTools::listReplays));
        tools.add("open_replay", "Leaves the current world or replay and opens a replay by file name (from list_replays). Blocks until the editor is ready.",
                Schema.object().string("file", "Replay file name, e.g. \"My replay.zip\"", true),
                ProjectTools::openReplay);
        tools.add("new_empty_project",
                "Leaves the current world or replay and opens a new empty project: a replay of nothing but void, ready for shapes, text and camera work. Blocks until the editor is ready.",
                Schema.object(), args -> newEmptyProject());
        tools.add("close_replay", "Leaves the open replay (the editor state is saved) and returns to the title screen.",
                Schema.object(), args -> {
                    leave();
                    return ToolResult.text("Closed");
                });
    }

    private static ToolResult listReplays() throws IOException {
        Path folder = Flashback.getReplayFolder();
        JsonArray list = new JsonArray();
        if (!Files.isDirectory(folder)) return ToolResult.json(list);
        try (Stream<Path> files = Files.list(folder)) {
            List<Path> replays = files.filter(path -> path.toString().endsWith(".zip"))
                    .sorted(Comparator.comparing(ProjectTools::modified).reversed()).toList();
            for (Path path : replays) {
                JsonObject json = new JsonObject();
                json.addProperty("file", path.getFileName().toString());
                json.addProperty("modified", Files.getLastModifiedTime(path).toString());
                json.addProperty("bytes", Files.size(path));
                list.add(json);
            }
        }
        return ToolResult.json(list);
    }

    private static long modified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException exception) {
            return 0;
        }
    }

    private static ToolResult openReplay(Args args) throws Exception {
        Path folder = Flashback.getReplayFolder();
        Path file = folder.resolve(args.string("file")).normalize();
        if (!file.startsWith(folder.normalize()) || !Files.isRegularFile(file)) throw new ToolException("No replay " + args.string("file"));
        leave();
        ClientThread.run(() -> Flashback.openReplayWorld(file));
        awaitEditor();
        return ToolResult.text("Opened " + file.getFileName());
    }

    private static ToolResult newEmptyProject() throws Exception {
        leave();
        ClientThread.run(() -> EmptyProject.request(new TitleScreen()));
        awaitEditor();
        return ToolResult.text("Empty project open");
    }

    static void leave() throws Exception {
        boolean inWorld = ClientThread.call(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) return false;
            minecraft.disconnect(new TitleScreen(), false);
            return true;
        });
        if (!inWorld) return;
        ClientThread.waitUntil(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft.level == null && minecraft.getSingleplayerServer() == null;
        }, 60_000, "the world to close");
    }

    private static void awaitEditor() throws Exception {
        ClientThread.waitUntil(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            return Flashback.isInReplay() && Flashback.getReplayServer() != null && minecraft.player != null
                    && minecraft.level != null && EditorStateManager.getCurrent() != null;
        }, OPEN_TIMEOUT_MS, "the replay editor to open");
        ClientThread.waitTicks(20);
    }
}
