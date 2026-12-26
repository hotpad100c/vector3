package ml.mypals.vectorthree.core.timeline;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which timeline row shows which track. A group shows a header row and then its tracks where its first track is,
 * wherever the others sit in the track list, so grouping never changes the track indices that undo steps refer to.
 */
public final class TrackRows {
    public static final int NONE = -1;

    public record Step(List<Integer> order, int distance) {}

    private record Row(int track, @Nullable String group) {}

    private record Unit(List<Integer> tracks, int height, boolean moving) {}

    private final List<String> groupOfTrack;
    private final Set<String> collapsed;
    private final List<Row> rows = new ArrayList<>();
    private final int[] rowOfTrack;
    private final Map<String, List<Integer>> members = new LinkedHashMap<>();
    private final Map<String, Integer> headers = new LinkedHashMap<>();

    public TrackRows(List<String> groupOfTrack, Set<String> collapsed) {
        this.groupOfTrack = groupOfTrack;
        this.collapsed = collapsed;
        for (int track = 0; track < groupOfTrack.size(); track++) {
            String group = groupOfTrack.get(track);
            if (group != null) members.computeIfAbsent(group, key -> new ArrayList<>()).add(track);
        }
        rowOfTrack = new int[groupOfTrack.size()];
        Arrays.fill(rowOfTrack, NONE);
        for (int track = 0; track < groupOfTrack.size(); track++) {
            String group = groupOfTrack.get(track);
            if (group == null) {
                addTrack(track);
            } else if (!headers.containsKey(group)) {
                headers.put(group, rows.size());
                rows.add(new Row(NONE, group));
                if (!collapsed.contains(group)) members.get(group).forEach(this::addTrack);
            }
        }
    }

    private void addTrack(int track) {
        rowOfTrack[track] = rows.size();
        rows.add(new Row(track, null));
    }

    public int count() {
        return rows.size();
    }

    public int rowOf(int track) {
        return track < 0 || track >= rowOfTrack.length ? NONE : rowOfTrack[track];
    }

    public int trackAt(int row) {
        return row < 0 || row >= rows.size() ? NONE : rows.get(row).track();
    }

    /** The groups that have tracks, and the row of each one's header. */
    public Map<String, Integer> headers() {
        return Collections.unmodifiableMap(headers);
    }

    public List<Integer> members(String group) {
        return members.getOrDefault(group, List.of());
    }

    public List<Integer> visibleTracks(int firstRow, int lastRow) {
        List<Integer> tracks = new ArrayList<>();
        for (int row = Math.max(0, firstRow); row <= Math.min(rows.size() - 1, lastRow); row++) {
            if (rows.get(row).track() != NONE) tracks.add(rows.get(row).track());
        }
        return tracks;
    }

    /** One step of dragging tracks; they stay in or out of their group, and pass other groups as a whole. */
    public @Nullable Step moveTracks(Set<Integer> moving, int grabbed, int direction, int pinned) {
        if (grabbed < pinned || grabbed >= groupOfTrack.size() || !moving.contains(grabbed)) return null;
        String scope = groupOfTrack.get(grabbed);
        List<Unit> units = scope == null ? topLevel(moving, null, pinned) : new ArrayList<>();
        if (scope != null) for (int track : members(scope)) units.add(new Unit(List.of(track), 1, moving.contains(track)));
        return step(units, grabbed, direction, scope, pinned);
    }

    public @Nullable Step moveGroup(String group, int direction, int pinned) {
        if (!members.containsKey(group)) return null;
        return step(topLevel(Set.of(), group, pinned), members(group).getFirst(), direction, null, pinned);
    }

    private List<Unit> topLevel(Set<Integer> moving, @Nullable String movingGroup, int pinned) {
        List<Unit> units = new ArrayList<>();
        for (int track = pinned; track < groupOfTrack.size(); track++) {
            String group = groupOfTrack.get(track);
            if (group == null) {
                units.add(new Unit(List.of(track), 1, moving.contains(track)));
            } else if (members(group).getFirst() == track) {
                int height = collapsed.contains(group) ? 1 : 1 + members(group).size();
                units.add(new Unit(members(group), height, group.equals(movingGroup)));
            }
        }
        return units;
    }

    private @Nullable Step step(List<Unit> units, int grabbed, int direction, @Nullable String scope, int pinned) {
        if ((direction < 0 ? units.getFirst() : units.getLast()).moving()) return null;
        int passed = 0;
        while (!units.get(passed).tracks().contains(grabbed)) passed++;
        while (units.get(passed).moving()) passed += direction;
        int distance = units.get(passed).height();
        for (int i = direction < 0 ? 1 : units.size() - 2; i >= 0 && i < units.size(); i -= direction) {
            if (units.get(i).moving() && !units.get(i + direction).moving()) Collections.swap(units, i, i + direction);
        }
        List<Integer> moved = new ArrayList<>();
        for (Unit unit : units) moved.addAll(unit.tracks());
        List<Integer> order = new ArrayList<>();
        for (int track = 0; track < pinned; track++) order.add(track);
        if (scope == null) {
            order.addAll(moved);
        } else {
            for (Unit unit : topLevel(Set.of(), scope, pinned)) order.addAll(unit.moving() ? moved : unit.tracks());
        }
        return new Step(order, distance);
    }
}
