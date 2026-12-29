package ml.mypals.vectorthree.fb.timeline;

import com.moulberry.flashback.keyframe.handler.KeyframeHandler;
import com.moulberry.flashback.state.KeyframeTrack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Narrows which tracks EditorState#applyKeyframes goes over, for callers that only need a few of them. */
public final class KeyframeScope {
    private interface Filter {
        List<KeyframeTrack> tracks(KeyframeHandler handler, List<KeyframeTrack> all);
    }

    // The replay server applies keyframes on its own thread at the same time.
    private static final ThreadLocal<@Nullable Filter> ACTIVE = new ThreadLocal<>();

    private KeyframeScope() {}

    public static void only(Collection<KeyframeTrack> tracks, Runnable action) {
        Set<KeyframeTrack> wanted = Collections.newSetFromMap(new IdentityHashMap<>());
        wanted.addAll(tracks);
        run((handler, all) -> all.stream().filter(wanted::contains).toList(), action);
    }

    /** For many samples in a row: the tracks each handler would skip anyway are worked out once. */
    public static void supported(Runnable action) {
        Map<KeyframeHandler, List<KeyframeTrack>> known = new IdentityHashMap<>();
        run((handler, all) -> known.computeIfAbsent(handler,
                key -> all.stream().filter(track -> track.keyframeType.supportsHandler(key)).toList()), action);
    }

    private static void run(Filter filter, Runnable action) {
        Filter outer = ACTIVE.get();
        ACTIVE.set(filter);
        try {
            action.run();
        } finally {
            if (outer == null) ACTIVE.remove(); else ACTIVE.set(outer);
        }
    }

    public static List<KeyframeTrack> tracks(KeyframeHandler handler, List<KeyframeTrack> all) {
        Filter filter = ACTIVE.get();
        return filter == null ? all : filter.tracks(handler, all);
    }
}
