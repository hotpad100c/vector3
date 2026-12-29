package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.keyframe.KeyframeType;
import com.moulberry.flashback.state.EditorScene;
import com.moulberry.flashback.state.KeyframeTrack;
import imgui.moulberry90.ImGui;
import net.minecraft.client.resources.language.I18n;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;


public final class TrackManagement {
    public interface Holder {
        boolean vector3$locked();
        void vector3$setLocked(boolean value);
        boolean vector3$solo();
        void vector3$setSolo(boolean value);
    }

    private record Solo(EditorScene scene, int tracks, int revision, Set<KeyframeType<?>> types) {}

    private static EditorScene activeScene;
    private static final AtomicInteger soloRevision = new AtomicInteger();
    private static volatile @Nullable Solo solo;
    private TrackManagement() {}
    public static void useScene(EditorScene scene) {
        activeScene = scene;
        soloChanged();
    }
    public static void soloChanged() { soloRevision.incrementAndGet(); }
    public static boolean locked(KeyframeTrack track) { return ((Holder) track).vector3$locked(); }
    public static boolean audible(KeyframeTrack track) {
        return audible(activeScene, track);
    }
    public static boolean audible(EditorScene scene, KeyframeTrack track) {
        if (scene == null || ((Holder) track).vector3$solo()) return true;
        return !soloTypes(scene).contains(track.keyframeType);
    }

    private static Set<KeyframeType<?>> soloTypes(EditorScene scene) {
        Solo known = solo;
        int revision = soloRevision.get(), tracks = scene.keyframeTracks.size();
        if (known != null && known.scene == scene && known.tracks == tracks && known.revision == revision) return known.types;
        Set<KeyframeType<?>> types = Collections.newSetFromMap(new IdentityHashMap<>());
        for (KeyframeTrack track : scene.keyframeTracks) if (((Holder) track).vector3$solo()) types.add(track.keyframeType);
        solo = new Solo(scene, tracks, revision, types);
        return types;
    }

    public static boolean menu(EditorScene scene, KeyframeTrack track) {
        Holder holder = (Holder) track;
        boolean changed = false;
        if (ImGui.menuItem(I18n.get("vector3.track.lock"), "", holder.vector3$locked())) {
            holder.vector3$setLocked(!holder.vector3$locked()); changed = true;
        }
        if (ImGui.menuItem(I18n.get("vector3.track.solo"), "", holder.vector3$solo())) {
            holder.vector3$setSolo(!holder.vector3$solo()); changed = true;
        }
        return changed;
    }
}
