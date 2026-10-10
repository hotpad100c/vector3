package ml.mypals.vectorthree.mc.shape.area;

/** Whether an area put outline geometry into the entity outline buffer this frame, so the level composites it. */
public final class AreaOutlines {
    private static boolean requested;

    private AreaOutlines() {}

    static void requested() {
        requested = true;
    }

    /** Read once per level render: true if an outline is waiting, and starts the next frame afresh. */
    public static boolean consume() {
        boolean was = requested;
        requested = false;
        return was;
    }
}
