package ml.mypals.vectorthree.mcp.game;

import com.moulberry.flashback.Flashback;
import com.moulberry.flashback.ext.MinecraftExt;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.EditorSceneHistoryAction;
import com.moulberry.flashback.state.EditorSceneHistoryEntry;
import com.moulberry.flashback.state.EditorState;
import com.moulberry.flashback.state.EditorStateManager;
import com.moulberry.flashback.state.KeyframeTrack;
import ml.mypals.vectorthree.fb.clips.ProjectClock;
import ml.mypals.vectorthree.fb.custom.KeyframeFaults;
import ml.mypals.vectorthree.fb.editor.ScriptedEdit;
import ml.mypals.vectorthree.fb.shape.ShapeKeyframeType;
import ml.mypals.vectorthree.fb.timeline.KeyframeScope;
import ml.mypals.vectorthree.fb.timeline.Timeline;
import ml.mypals.vectorthree.mcp.tool.ToolException;
import net.minecraft.client.Minecraft;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;

public final class Editor {
    private static final String PREFIX = "AI: ";
    private static final Set<Integer> PUSHED = new TreeSet<>();
    private static final Set<KeyframeTrack> PUSHED_TRACKS = Collections.newSetFromMap(new IdentityHashMap<>());

    private Editor() {}

    public static ReplayServer server() {
        ReplayServer server = Flashback.getReplayServer();
        if (server == null || !Flashback.isInReplay()) throw new ToolException("No replay is open. Use open_replay or new_empty_project first.");
        return server;
    }

    public static EditorState state() {
        server();
        EditorState state = EditorStateManager.getCurrent();
        if (state == null) throw new ToolException("The replay editor is not ready yet");
        return state;
    }

    public static <T> T read(Function<EditorScene, T> reader) {
        EditorState state = state();
        long stamp = state.acquireRead();
        try {
            return reader.apply(state.getCurrentScene(stamp));
        } finally {
            state.release(stamp);
        }
    }

    public static <T> T write(Function<EditorScene, T> writer) {
        EditorState state = state();
        T result;
        PUSHED.clear();
        PUSHED_TRACKS.clear();
        long stamp = state.acquireWrite();
        try {
            EditorScene scene = state.getCurrentScene(stamp);
            result = ScriptedEdit.run(() -> writer.apply(scene));
            ProjectClock.refresh(scene);
        } finally {
            state.release(stamp);
        }
        if (!PUSHED.isEmpty()) verify(state);
        changed(state);
        return result;
    }

    private static void verify(EditorState state) {
        long faults = KeyframeFaults.count();
        KeyframeScope.only(PUSHED_TRACKS, () -> {
            for (int tick : PUSHED) state.applyKeyframes(ShapeKeyframeType.REFRESH_HANDLER, tick);
        });
        PUSHED.clear();
        PUSHED_TRACKS.clear();
        if (KeyframeFaults.count() == faults) return;
        String fault = KeyframeFaults.last();
        long stamp = state.acquireWrite();
        try {
            ScriptedEdit.run(() -> {
                state.getCurrentScene(stamp).undo(message -> {});
                return null;
            });
        } finally {
            state.release(stamp);
        }
        changed(state);
        throw new ToolException("The change was undone because applying it failed: " + fault);
    }

    public static void push(EditorScene scene, String description, List<EditorSceneHistoryAction> undo, List<EditorSceneHistoryAction> redo) {
        scene.push(new EditorSceneHistoryEntry(undo, redo, PREFIX + description));
        for (EditorSceneHistoryAction action : redo) {
            if (!(action instanceof EditorSceneHistoryAction.SetKeyframe set)) continue;
            PUSHED.add(set.tick());
            if (set.trackIndex() < scene.keyframeTracks.size()) PUSHED_TRACKS.add(scene.keyframeTracks.get(set.trackIndex()));
        }
    }

    public static void history(Consumer<EditorScene> action) {
        write(scene -> {
            action.accept(scene);
            return null;
        });
        Timeline.clearKeyframeSelection();
    }

    public static KeyframeTrack track(EditorScene scene, int index) {
        if (index < 0 || index >= scene.keyframeTracks.size()) {
            throw new ToolException("Track " + index + " does not exist (there are " + scene.keyframeTracks.size() + " tracks)");
        }
        return scene.keyframeTracks.get(index);
    }

    public static void changed(EditorState state) {
        state.markDirty();
        applyKeyframes();
    }

    public static void applyKeyframes() {
        ((MinecraftExt) Minecraft.getInstance()).flashback$applyKeyframes();
    }
}
