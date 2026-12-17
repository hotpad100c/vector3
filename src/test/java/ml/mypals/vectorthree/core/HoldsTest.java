package ml.mypals.vectorthree.core;

import ml.mypals.vectorthree.core.clips.Holds;
import ml.mypals.vectorthree.core.clips.TimeMap;
import ml.mypals.vectorthree.core.clips.TimeMap.Segment;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class HoldsTest {
    private final TimeMap replay = TimeMap.of(List.of(new Segment(0, 200, 0)));

    @Test
    void pairFreezesAndPushesTheRestBack() {
        Holds holds = Holds.pairs(List.of(50, 80), List.of(0, 0));
        TimeMap map = holds.apply(replay);
        assertEquals(49, map.physical(49));
        assertEquals(49, map.physical(50));
        assertEquals(49, map.physical(79));
        assertEquals(50, map.physical(80));
        assertEquals(199, map.physical(229));
        assertEquals(230, holds.extend(200));
        assertNotNull(holds.at(50));
        assertNull(holds.at(80));
    }

    @Test
    void secondPairShiftsByBoth() {
        Holds holds = Holds.pairs(List.of(10, 20, 100, 140), List.of(0, 0, 0, 0));
        TimeMap map = holds.apply(replay);
        assertEquals(89, map.physical(99));
        assertEquals(89, map.physical(139));
        assertEquals(90, map.physical(140));
        assertEquals(250, holds.extend(200));
        assertEquals(140, map.project(90, 0));
    }

    @Test
    void unpairedFreezeHoldsToTheEnd() {
        Holds holds = Holds.pairs(List.of(10, 20, 60), List.of(0, 0, 0));
        TimeMap map = holds.apply(replay);
        assertEquals(49, map.physical(59));
        assertEquals(49, map.physical(1000));
        assertEquals(210, holds.extend(200));
        assertNotNull(holds.at(5000));
    }

    @Test
    void holdsWorkInsideClips() {
        TimeMap clips = TimeMap.of(List.of(new Segment(0, 100, 500), new Segment(150, 50, 0)));
        TimeMap map = Holds.pairs(List.of(160, 170), List.of(0, 0)).apply(clips);
        assertEquals(599, map.physical(120));
        assertEquals(9, map.physical(165));
        assertEquals(10, map.physical(170));
        assertEquals(210, map.end());
    }

    @Test
    void overlappingPairsMerge() {
        Holds holds = Holds.of(List.of(new Holds.Hold(10, 30, 0), new Holds.Hold(20, 50, 0)));
        assertEquals(1, holds.list().size());
        assertEquals(240, holds.extend(200));
    }

    @Test
    void exportClientClockStaysBehind() {
        Holds holds = Holds.pairs(List.of(50, 80), List.of(0, 0));
        assertEquals(0, holds.clientLag(79, 0));
        assertEquals(30, holds.clientLag(80, 0));
        assertEquals(20, holds.clientLag(90, 60));
        assertEquals(0, holds.clientLag(90, 85));
    }

    @Test
    void markersFollowTheirFrame() {
        TimeMap map = Holds.pairs(List.of(50, 80), List.of(0, 0)).apply(replay);
        assertEquals(List.of(40), map.projectAll(40));
        assertEquals(List.of(49), map.projectAll(49));
        assertEquals(List.of(80), map.projectAll(50));
        assertEquals(List.of(130), map.projectAll(100));
        TimeMap clips = TimeMap.of(List.of(new Segment(0, 50, 0), new Segment(100, 50, 0)));
        assertEquals(List.of(10, 110), clips.projectAll(10));
        assertEquals(List.of(), clips.projectAll(70));
    }
}
