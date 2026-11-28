package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure JUnit tests for the single immutable authoritative track configuration; no LibGDX / GL.
 */
class TrackDefinitionTest {

    private static final float EPS = 1.0e-3f;
    private static final TrackDefinition CONFIG = TrackDefinition.FIRST_CIRCUIT;

    @Test
    void singleAuthoritativeConfigurationConnectsOvalTrackFirstCircuit() {
        // connects OvalTrack.FIRST_CIRCUIT(1800, 450, 160); no second oval model, no repeated constants
        assertSame(OvalTrack.FIRST_CIRCUIT, CONFIG.track());
        assertEquals(1800f, CONFIG.track().straightLength(), EPS);
        assertEquals(450f, CONFIG.track().radius(), EPS);
        assertEquals(160f, CONFIG.track().width(), EPS);
    }

    @Test
    void stableIdentity() {
        assertEquals(TrackDefinition.FIRST_CIRCUIT_ID, CONFIG.id());
        assertEquals("first-circuit", CONFIG.id());
        assertEquals(CONFIG.id(), TrackDefinition.FIRST_CIRCUIT.id());
    }

    @Test
    void spawnAstraAt450Minus80NosePositiveY() {
        Spawn spawn = CONFIG.spawn();
        assertEquals(new TrackPoint(450f, -80f), spawn.position());
        assertEquals(450f, spawn.position().x(), EPS);
        assertEquals(-80f, spawn.position().y(), EPS);
        // 0° = +Y nose convention
        assertEquals(Spawn.NOSE_TOWARD_POSITIVE_Y, spawn.orientationDegrees(), EPS);
        assertEquals(0f, spawn.orientationDegrees(), EPS);
    }

    @Test
    void spawnIsOnAsphaltAndBehindFinishLine() {
        Spawn spawn = CONFIG.spawn();
        OvalTrack track = CONFIG.track();
        assertTrue(track.isAsphalt(spawn.position().x(), spawn.position().y()), "spawn on asphalt");
        assertEquals(0f, track.distanceFromCenterline(spawn.position().x(), spawn.position().y()), EPS);

        FinishLine finish = CONFIG.finishLine();
        // crossing +Y: car sitting at spawn is behind the line (smaller y than the line, nose +Y)
        assertTrue(spawn.position().y() < finish.center().y(), "car starts behind finish line");
        assertEquals(finish.crossingDirection(), new TrackPoint(0f, 1f));
        // spawn shares the right straight with the finish line, on the centerline
        assertEquals(finish.center().x(), spawn.position().x(), EPS);
    }

    @Test
    void finishLineSpansFullWidthAcrossRightStraightCrossingPositiveY() {
        FinishLine finish = CONFIG.finishLine();
        assertEquals(new TrackPoint(370f, 0f), finish.start());
        assertEquals(new TrackPoint(530f, 0f), finish.end());
        assertEquals(new TrackPoint(450f, 0f), finish.center());
        assertEquals(new TrackPoint(0f, 1f), finish.crossingDirection()); // +Y

        // meta atraviesa 160 (full track width); endpoints match inner/outer asphalt edges
        assertEquals(160f, finish.length(), EPS);
        assertEquals(CONFIG.track().width(), finish.length(), EPS);
        assertEquals(CONFIG.track().innerRadius(), finish.start().x(), EPS);
        assertEquals(CONFIG.track().outerRadius(), finish.end().x(), EPS);
        assertEquals(CONFIG.track().rightStraightX(), finish.center().x(), EPS);

        // both endpoints are on the asphalt edge, center on the centerline
        OvalTrack track = CONFIG.track();
        assertTrue(track.isAsphalt(finish.start().x(), finish.start().y()));
        assertTrue(track.isAsphalt(finish.end().x(), finish.end().y()));
        assertTrue(track.isAsphalt(finish.center().x(), finish.center().y()));
    }

    @Test
    void finishLineDerivedFromRightStraightAndWidth() {
        OvalTrack track = CONFIG.track();
        FinishLine rederived = FinishLine.acrossRightStraight(track);
        assertEquals(CONFIG.finishLine(), rederived);
        assertEquals(new TrackPoint(track.innerRadius(), 0f), rederived.start());
        assertEquals(new TrackPoint(track.outerRadius(), 0f), rederived.end());
    }

    @Test
    void derivedGeometryDelegatesToSingleSourceOfTruth() {
        OvalTrack track = CONFIG.track();
        assertEquals(track.bounds(), new TrackBounds(-530f, -1430f, 530f, 1430f));
        assertEquals(1060f, track.bounds().width(), EPS);
        assertEquals(2860f, track.bounds().height(), EPS);
        assertEquals(370f, track.innerRadius(), EPS);
        assertEquals(530f, track.outerRadius(), EPS);
        assertEquals(new TrackPoint(0f, 900f), track.topCurveCenter());
        assertEquals(new TrackPoint(0f, -900f), track.bottomCurveCenter());
        assertEquals(3600f + 900f * (float) Math.PI, track.centerlineLength(), 0.01f);
    }

    // ---- immutability -------------------------------------------------------------

    @Test
    void recordsAreImmutableValueTypes() {
        // records expose no mutators; equal copies are equal
        TrackDefinition copy = new TrackDefinition(
                CONFIG.id(), CONFIG.track(), CONFIG.spawn(), CONFIG.finishLine());
        assertEquals(CONFIG, copy);
        assertEquals(CONFIG.hashCode(), copy.hashCode());
    }

    // ---- invalid values -----------------------------------------------------------

    @Test
    void rejectsNullsAndBlankIdentity() {
        assertThrows(NullPointerException.class,
                () -> new TrackDefinition(null, CONFIG.track(), CONFIG.spawn(), CONFIG.finishLine()));
        assertThrows(IllegalArgumentException.class,
                () -> new TrackDefinition("", CONFIG.track(), CONFIG.spawn(), CONFIG.finishLine()));
        assertThrows(IllegalArgumentException.class,
                () -> new TrackDefinition("  ", CONFIG.track(), CONFIG.spawn(), CONFIG.finishLine()));
        assertThrows(NullPointerException.class,
                () -> new TrackDefinition("x", null, CONFIG.spawn(), CONFIG.finishLine()));
        assertThrows(NullPointerException.class,
                () -> new TrackDefinition("x", CONFIG.track(), null, CONFIG.finishLine()));
        assertThrows(NullPointerException.class,
                () -> new TrackDefinition("x", CONFIG.track(), CONFIG.spawn(), null));
    }

    @Test
    void rejectsInvalidTrackPoint() {
        assertThrows(IllegalArgumentException.class, () -> new TrackPoint(Float.NaN, 0f));
        assertThrows(IllegalArgumentException.class, () -> new TrackPoint(0f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new TrackPoint(Float.POSITIVE_INFINITY, 0f));
        assertThrows(IllegalArgumentException.class, () -> new TrackPoint(0f, Float.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsInvalidSpawn() {
        assertThrows(NullPointerException.class, () -> new Spawn(null, 0f));
        assertThrows(IllegalArgumentException.class, () -> new Spawn(new TrackPoint(450f, -80f), Float.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new Spawn(new TrackPoint(450f, -80f), Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
                () -> new Spawn(new TrackPoint(450f, -80f), Float.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsInvalidFinishLine() {
        TrackPoint a = new TrackPoint(370f, 0f);
        TrackPoint b = new TrackPoint(530f, 0f);
        TrackPoint dir = new TrackPoint(0f, 1f);
        assertThrows(NullPointerException.class, () -> new FinishLine(null, b, dir));
        assertThrows(NullPointerException.class, () -> new FinishLine(a, null, dir));
        assertThrows(NullPointerException.class, () -> new FinishLine(a, b, null));
        assertThrows(IllegalArgumentException.class, () -> new FinishLine(a, a, dir));
        assertThrows(IllegalArgumentException.class, () -> new FinishLine(a, b, new TrackPoint(0f, 0f)));
    }

    @Test
    void rejectsInvalidTrackBounds() {
        assertThrows(IllegalArgumentException.class, () -> new TrackBounds(Float.NaN, 0f, 1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> new TrackBounds(0f, 0f, Float.POSITIVE_INFINITY, 1f));
        assertThrows(IllegalArgumentException.class, () -> new TrackBounds(1f, 0f, 0f, 1f)); // maxX < minX
        assertThrows(IllegalArgumentException.class, () -> new TrackBounds(0f, 1f, 1f, 0f)); // maxY < minY
    }

    @Test
    void invalidTrackDimensionsRejectedPerExistingContract() {
        // same contract as OvalTrack: positive finite dims, width < diameter
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(0f, 450f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 0f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, 0f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(Float.NaN, 450f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, Float.NaN, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, 900f)); // width == diameter
    }
}
