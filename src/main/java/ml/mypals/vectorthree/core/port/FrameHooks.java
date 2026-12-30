package ml.mypals.vectorthree.core.port;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class FrameHooks {
    private static final List<Runnable> BEFORE_FRAME = new CopyOnWriteArrayList<>();

    private FrameHooks() {}

    public static void beforeFrame(Runnable hook) {
        BEFORE_FRAME.add(hook);
    }

    public static void runBeforeFrame() {
        for (Runnable hook : BEFORE_FRAME) hook.run();
    }
}
