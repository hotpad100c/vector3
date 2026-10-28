package ml.mypals.vectorthree.fb.custom;

import ml.mypals.vectorthree.core.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

// A keyframe with bad data (a hand-edited save, an AI write) must not crash the game every tick.
public final class KeyframeFaults {
    private static final Set<String> LOGGED = Collections.synchronizedSet(new HashSet<>());
    private static volatile long count;
    private static volatile @Nullable String last;

    private KeyframeFaults() {}

    public static void run(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException exception) {
            record(what, exception);
        }
    }

    public static void record(String what, RuntimeException exception) {
        count++;
        last = what + ": " + exception;
        if (LOGGED.add(what + exception)) Mod.LOGGER.error("Skipped applying a {} keyframe", what, exception);
    }

    public static long count() {
        return count;
    }

    public static @Nullable String last() {
        return last;
    }
}
