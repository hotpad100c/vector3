package ml.mypals.vectorthree.core.timeline;

public final class WheelScroll {
    private static final float ROWS_PER_NOTCH = 3;

    private WheelScroll() {}

    public static float target(float current, float max, float wheel, float rowHeight, float viewHeight) {
        float step = Math.min(ROWS_PER_NOTCH * rowHeight, viewHeight * 0.67f);
        return Math.clamp(current - wheel * step, 0, Math.max(0, max));
    }
}
