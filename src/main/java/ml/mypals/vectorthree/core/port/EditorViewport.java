package ml.mypals.vectorthree.core.port;

public interface EditorViewport {
    boolean active();

    double mouseFractionX();

    double mouseFractionY();

    int heightPixels();

    EditorViewport NONE = new EditorViewport() {
        public boolean active() { return false; }
        public double mouseFractionX() { return 0.5; }
        public double mouseFractionY() { return 0.5; }
        public int heightPixels() { return 1; }
    };
}
