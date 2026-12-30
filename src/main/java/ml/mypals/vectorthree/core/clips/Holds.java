package ml.mypals.vectorthree.core.clips;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Holds {
    public static final Holds NONE = new Holds(List.of());
    public static final int OPEN = Integer.MAX_VALUE;

    public record Hold(int start, int end, int delay) {
        public boolean open() {
            return end == OPEN;
        }

        public int length() {
            return end - start;
        }

        // Flashback's freeze delay lets the client run this many ticks into the freeze before it stops.
        public double settle() {
            return delay <= 0 ? 0 : delay <= 5 ? 0.999 : 1.999;
        }
    }

    private final List<Hold> holds;

    private Holds(List<Hold> holds) {
        this.holds = holds;
    }

    public static Holds pairs(List<Integer> ticks, List<Integer> delays) {
        List<Hold> holds = new ArrayList<>();
        for (int i = 0; i < ticks.size(); i += 2) {
            int end = i + 1 < ticks.size() ? ticks.get(i + 1) : OPEN;
            holds.add(new Hold(ticks.get(i), end, delays.get(i)));
        }
        return of(holds);
    }

    public static Holds of(List<Hold> raw) {
        List<Hold> sorted = new ArrayList<>(raw.stream().filter(hold -> hold.end() > hold.start()).toList());
        sorted.sort(Comparator.comparingInt(Hold::start));
        List<Hold> merged = new ArrayList<>();
        for (Hold hold : sorted) {
            Hold last = merged.isEmpty() ? null : merged.getLast();
            if (last != null && hold.start() <= last.end()) {
                merged.set(merged.size() - 1, new Hold(last.start(), Math.max(last.end(), hold.end()), last.delay()));
            } else {
                merged.add(hold);
            }
        }
        return merged.isEmpty() ? NONE : new Holds(List.copyOf(merged));
    }

    public boolean isEmpty() {
        return holds.isEmpty();
    }

    public List<Hold> list() {
        return holds;
    }

    public @Nullable Hold at(int tick) {
        for (Hold hold : holds) {
            if (tick < hold.start()) return null;
            if (tick < hold.end()) return hold;
        }
        return null;
    }

    private int insertion(int index) {
        int shift = 0;
        for (int i = 0; i < index; i++) shift += holds.get(i).length();
        return holds.get(index).start() - shift;
    }

    private int toTimeline(int base) {
        int shift = 0;
        for (int i = 0; i < holds.size(); i++) {
            Hold hold = holds.get(i);
            if (hold.open() || insertion(i) > base) break;
            shift += hold.length();
        }
        return base + shift;
    }

    public int extend(int baseEnd) {
        return toTimeline(baseEnd);
    }

    public TimeMap apply(TimeMap base) {
        if (holds.isEmpty()) return base;
        List<Integer> cuts = new ArrayList<>();
        int stop = Integer.MAX_VALUE;
        for (int i = 0; i < holds.size(); i++) {
            if (holds.get(i).open()) {
                stop = insertion(i);
                break;
            }
            cuts.add(insertion(i));
        }
        List<TimeMap.Segment> pieces = new ArrayList<>();
        for (TimeMap.Segment segment : base.segments()) {
            int end = Math.min(segment.end(), stop);
            int from = segment.start();
            for (int cut : cuts) {
                if (cut <= from || cut >= end) continue;
                pieces.add(new TimeMap.Segment(toTimeline(from), cut - from, segment.physical() + from - segment.start()));
                from = cut;
            }
            if (end > from) pieces.add(new TimeMap.Segment(toTimeline(from), end - from, segment.physical() + from - segment.start()));
        }
        return TimeMap.of(pieces);
    }

    // Flashback's export lets the client clock skip a freeze to catch up with the server; a hold keeps the archive
    // where it stopped, so the client clock must stay behind by the time it spent frozen.
    public double clientLag(double tick, int exportStart) {
        double lag = 0;
        for (Hold hold : holds) {
            if (hold.open() || hold.end() > tick) break;
            if (hold.end() <= exportStart) continue;
            lag += hold.end() - Math.max(hold.start(), exportStart) - hold.settle();
        }
        return lag;
    }
}
