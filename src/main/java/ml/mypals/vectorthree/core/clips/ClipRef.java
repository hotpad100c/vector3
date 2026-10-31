package ml.mypals.vectorthree.core.clips;

public record ClipRef(String source, String label, int in, int out, int placedAt, int spanStart, int spanLength) {
    public boolean composed() {
        return placedAt >= 0;
    }

    public int length() {
        return Math.max(0, out - in);
    }

    public int visibleStart() {
        return placedAt + in - spanStart;
    }

    public int visibleEnd() {
        return placedAt + out - spanStart;
    }

    public ClipRef withRange(int in, int out) {
        return new ClipRef(source, label, in, out, placedAt, spanStart, spanLength);
    }

    public ClipRef placed(int placedAt, int spanStart, int spanLength) {
        return new ClipRef(source, label, in, out, placedAt, spanStart, spanLength);
    }
}
