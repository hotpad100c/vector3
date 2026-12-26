package ml.mypals.vectorthree.core.timeline;

public record TrackGroup(String id, String name, boolean collapsed) {
    public TrackGroup withName(String name) {
        return new TrackGroup(id, name, collapsed);
    }

    public TrackGroup withCollapsed(boolean collapsed) {
        return new TrackGroup(id, name, collapsed);
    }
}
