package ml.mypals.vectorthree.core.clips;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class TimeMap {
    public static final TimeMap EMPTY = new TimeMap(List.of());

    public record Segment(int start, int length, int physical) {
        public int end() {
            return start + length;
        }
    }

    private final List<Segment> segments;

    private TimeMap(List<Segment> segments) {
        this.segments = segments;
    }

    public static TimeMap of(List<Segment> raw) {
        List<Segment> sorted = new ArrayList<>(raw.stream().filter(segment -> segment.length() > 0).toList());
        sorted.sort(Comparator.comparingInt(Segment::start));
        List<Segment> result = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            Segment segment = sorted.get(i);
            int length = i + 1 < sorted.size() ? Math.min(segment.length(), sorted.get(i + 1).start() - segment.start()) : segment.length();
            if (length > 0) result.add(new Segment(segment.start(), length, segment.physical()));
        }
        return new TimeMap(List.copyOf(result));
    }

    public List<Segment> segments() {
        return segments;
    }

    public boolean isEmpty() {
        return segments.isEmpty();
    }

    public int end() {
        return segments.isEmpty() ? 0 : segments.getLast().end();
    }

    private int indexAtOrBefore(int project) {
        int low = 0, high = segments.size() - 1, found = -1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            if (segments.get(middle).start() <= project) {
                found = middle;
                low = middle + 1;
            } else {
                high = middle - 1;
            }
        }
        return found;
    }

    public boolean inGap(int project) {
        int index = indexAtOrBefore(project);
        return index < 0 || project >= segments.get(index).end();
    }

    public int physical(int project) {
        if (segments.isEmpty()) return project;
        int index = indexAtOrBefore(project);
        if (index < 0) return segments.getFirst().physical();
        Segment segment = segments.get(index);
        if (project < segment.end()) return segment.physical() + project - segment.start();
        return segment.physical() + segment.length() - 1;
    }

    public int project(int physical, int near) {
        int best = near;
        long bestDistance = Long.MAX_VALUE;
        for (Segment segment : segments) {
            if (physical < segment.physical() || physical >= segment.physical() + segment.length()) continue;
            int project = segment.start() + physical - segment.physical();
            long distance = Math.abs((long) project - near);
            if (distance < bestDistance) {
                best = project;
                bestDistance = distance;
            }
        }
        return best;
    }

    public List<Integer> projectAll(int physical) {
        List<Integer> result = new ArrayList<>();
        for (Segment segment : segments) {
            if (physical >= segment.physical() && physical < segment.physical() + segment.length()) {
                result.add(segment.start() + physical - segment.physical());
            }
        }
        return result;
    }
}
