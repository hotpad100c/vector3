package ml.mypals.vectorthree.core.port;

public interface ReplayClock {
    boolean replayLoaded();

    boolean paused();

    boolean exporting();

    boolean exportTransparent();

    double exportFrameSeconds();

    double exportTick();

    double partialTick();

    double cursorTick();

    default double effectTick() {
        if (exporting()) return exportTick();
        return replayLoaded() && !paused() ? partialTick() : cursorTick();
    }

    ReplayClock NONE = new ReplayClock() {
        public boolean replayLoaded() { return false; }
        public boolean paused() { return true; }
        public boolean exporting() { return false; }
        public boolean exportTransparent() { return false; }
        public double exportFrameSeconds() { return 0; }
        public double exportTick() { return 0; }
        public double partialTick() { return 0; }
        public double cursorTick() { return 0; }
    };
}
