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
    void singleAuthoritativeConfigurationConnectsPracticeTrackFirstCircuit() {
        assertSame(PracticeTrack.FIRST_CIRCUIT, CONFIG.track());
        assertEquals(160f, CONFIG.track().width(), EPS);
    }

    @Test
    void stableIdentity() {
        assertEquals(TrackDefinition.FIRST_CIRCUIT_ID, CONFIG.id());
        assertEquals("practice-track-monza-v2", CONFIG.id(), "layout revision id");
        assertEquals("first-circuit", TrackDefinition.LEGACY_OVAL_TRACK_ID, "preserved oval identity");
        assertEquals(CONFIG.id(), TrackDefinition.FIRST_CIRCUIT.id());
    }

    @Test
    void spawnIs240BehindTheFinishLineNoseWest() {
        Spawn spawn = CONFIG.spawn();
        assertEquals(1320f, spawn.position().x(), 0.5f);
        assertEquals(-1560f, spawn.position().y(), 0.5f);
        assertEquals(270f, spawn.orientationDegrees(), EPS, "nose toward -X (west)");
        assertTrue(CONFIG.track().isAsphalt(spawn.position().x(), spawn.position().y()), "spawn on asphalt");

        float progress = CONFIG.track().progressAt(spawn.position().x(), spawn.position().y());
        float expected = CONFIG.track().centerlineLength() - TrackDefinition.SPAWN_BEHIND_FINISH;
        assertEquals(expected, progress, 1.5f, "240 world units before the meta");
    }

    @Test
    void finishLineSpansFullWidthAcrossTheTrackCrossingWest() {
        FinishLine finish = CONFIG.finishLine();
        assertEquals(1080f, finish.center().x(), 0.5f);
        assertEquals(-1560f, finish.center().y(), 0.5f);
        assertEquals(1080f, finish.start().x(), 0.5f);
        assertEquals(-1640f, finish.start().y(), 0.5f);
        assertEquals(1080f, finish.end().x(), 0.5f);
        assertEquals(-1480f, finish.end().y(), 0.5f);
        assertEquals(-1f, finish.crossingDirection().x(), EPS);
        assertEquals(0f, finish.crossingDirection().y(), EPS);

        assertEquals(160f, finish.length(), EPS, "full track width");
        assertEquals(CONFIG.track().width(), finish.length(), EPS);
        // both endpoints are on the asphalt edge, center on the centerline
        assertTrue(CONFIG.track().isAsphalt(finish.start().x(), finish.start().y()));
        assertTrue(CONFIG.track().isAsphalt(finish.end().x(), finish.end().y()));
        assertTrue(CONFIG.track().isAsphalt(finish.center().x(), finish.center().y()));
    }

    @Test
    void finishLineIsDerivedFromTheTrackAtProgressZero() {
        FinishLine rederived = FinishLine.acrossTrack(CONFIG.track(), 0f);
        assertEquals(CONFIG.finishLine(), rederived);
    }

    @Test
    void headingConventionMatchesSpawn() {
        // degrees clockwise from +Y: north 0, east 90, south 180, west 270
        assertEquals(0f, TrackDefinition.headingDegrees(new TrackPoint(0f, 1f)), EPS);
        assertEquals(90f, TrackDefinition.headingDegrees(new TrackPoint(1f, 0f)), EPS);
        assertEquals(180f, TrackDefinition.headingDegrees(new TrackPoint(0f, -1f)), EPS);
        assertEquals(270f, TrackDefinition.headingDegrees(new TrackPoint(-1f, 0f)), EPS);
    }

    @Test
    void boundsAreDerivedFromTheSingleGeometry() {
        TrackBounds bounds = CONFIG.track().bounds();
        assertTrue(bounds.width() > 5000f, "track spans the approved 6000-unit silhouette");
        assertTrue(bounds.height() > 3000f);
        // asphalt bounds contain the finish line
        assertTrue(bounds.minX() <= 1080f && 1080f <= bounds.maxX());
        assertTrue(bounds.minY() <= -1640f && -1480f <= bounds.maxY());
    }

    // ---- immutability -------------------------------------------------------------

    @Test
    void recordsAreImmutableValueTypes() {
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
        assertThrows(IllegalArgumentException.class, () -> new Spawn(new TrackPoint(1320f, -1560f), Float.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new Spawn(new TrackPoint(1320f, -1560f), Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
                () -> new Spawn(new TrackPoint(1320f, -1560f), Float.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsInvalidFinishLine() {
        TrackPoint a = new TrackPoint(1080f, -1640f);
        TrackPoint b = new TrackPoint(1080f, -1480f);
        TrackPoint dir = new TrackPoint(-1f, 0f);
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
}
