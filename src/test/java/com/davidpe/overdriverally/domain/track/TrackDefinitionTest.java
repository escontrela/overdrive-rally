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
        assertEquals(194f, CONFIG.track().width(), EPS);
    }

    @Test
    void stableIdentity() {
        assertEquals(TrackDefinition.FIRST_CIRCUIT_ID, CONFIG.id());
        assertEquals("practice-track-monza-v9", CONFIG.id(), "layout revision after OVE-149 handling change");
        assertEquals("first-circuit", TrackDefinition.LEGACY_OVAL_TRACK_ID, "preserved oval identity");
        assertEquals(CONFIG.id(), TrackDefinition.FIRST_CIRCUIT.id());
        assertEquals(22, CONFIG.cones().size(),
                "three shoulder groups of three cones plus the 13-cone OVE-165 centerline row");
    }

    @Test
    void spawnIsBehindTheFinishLineNoseWest() {
        Spawn spawn = CONFIG.spawn();
        TrackPoint expected = CONFIG.track().pointAt(
                CONFIG.track().centerlineLength() - TrackDefinition.SPAWN_BEHIND_FINISH);
        assertEquals(expected.x(), spawn.position().x(), 0.5f);
        assertEquals(expected.y(), spawn.position().y(), 0.5f);
        assertEquals(270f, spawn.orientationDegrees(), EPS, "nose toward -X (west)");
        assertTrue(CONFIG.track().isAsphalt(spawn.position().x(), spawn.position().y()), "spawn on asphalt");

        float progress = CONFIG.track().progressAt(spawn.position().x(), spawn.position().y());
        float expectedProgress = CONFIG.track().centerlineLength() - TrackDefinition.SPAWN_BEHIND_FINISH;
        assertEquals(expectedProgress, progress, 1.5f, "the spawn gap before the meta");
    }

    @Test
    void finishLineSpansFullWidthAcrossTheTrackCrossingWest() {
        FinishLine finish = CONFIG.finishLine();
        // design (680, 560) through the OVE-72 uniform route scale: 6 * 2.6 * delta
        float metaX = 6f * PracticeTrack.ROUTE_SCALE * (680f - 500f);
        float metaY = 6f * PracticeTrack.ROUTE_SCALE * (300f - 560f);
        assertEquals(metaX, finish.center().x(), 0.5f);
        assertEquals(metaY, finish.center().y(), 0.5f);
        float half = CONFIG.track().halfWidth();
        assertEquals(metaX, finish.start().x(), 0.5f);
        assertEquals(metaY - half, finish.start().y(), 0.5f);
        assertEquals(metaX, finish.end().x(), 0.5f);
        assertEquals(metaY + half, finish.end().y(), 0.5f);
        assertEquals(-1f, finish.crossingDirection().x(), EPS);
        assertEquals(0f, finish.crossingDirection().y(), EPS);

        assertEquals(194f, finish.length(), EPS, "full new track width");
        assertEquals(CONFIG.track().width(), finish.length(), EPS);
        // both endpoints are on the asphalt edge within the documented <= 1 unit tolerance
        assertTrue(CONFIG.track().isAsphalt(finish.start().x(), finish.start().y() + 1f));
        assertTrue(CONFIG.track().isAsphalt(finish.end().x(), finish.end().y() - 1f));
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
        assertTrue(bounds.width() > 5000f * PracticeTrack.ROUTE_SCALE, "track spans the scaled silhouette");
        assertTrue(bounds.height() > 3000f * PracticeTrack.ROUTE_SCALE);
        // asphalt bounds contain the finish line
        FinishLine finish = CONFIG.finishLine();
        assertTrue(bounds.minX() <= finish.center().x() && finish.center().x() <= bounds.maxX());
        assertTrue(bounds.minY() <= finish.start().y() && finish.end().y() <= bounds.maxY());
    }

    @Test
    void routeScaleIsUniformWhileWidthAndCarScaleStayIntact() {
        PracticeTrack track = CONFIG.track();
        assertEquals(194f, track.width(), EPS, "OVE-87 widened asphalt");
        float k = 6f * PracticeTrack.ROUTE_SCALE;
        // design frame -> world: meta (680, 560), first gate CP-S01-EXIT (281.79, 549.76)
        FinishLine finish = CONFIG.finishLine();
        TrackGate gate = track.checkpoints().get(0);
        assertEquals(k * (680f - 500f), finish.center().x(), 0.5f);
        assertEquals(k * (300f - 560f), finish.center().y(), 0.5f);
        assertEquals(k * (281.79f - 500f), gate.center().x(), 0.5f);
        assertEquals(k * (300f - 549.76f), gate.center().y(), 0.5f);
        // isotropic: x and y design deltas give the same world factor
        assertEquals((finish.center().x() - gate.center().x()) / (680f - 281.79f),
                (finish.center().y() - gate.center().y()) / (549.76f - 560f), 0.05f, "same X/Y factor");
        // the spawn keeps the car-scale gap behind the finish on the same straight
        Spawn spawn = CONFIG.spawn();
        assertEquals(finish.center().y(), spawn.position().y(), 1f);
        assertEquals(TrackDefinition.SPAWN_BEHIND_FINISH, spawn.position().x() - finish.center().x(), 1f);
    }

    // ---- immutability -------------------------------------------------------------

    @Test
    void recordsAreImmutableValueTypes() {
        TrackDefinition copy = new TrackDefinition(
                CONFIG.id(), CONFIG.track(), CONFIG.spawn(), CONFIG.finishLine(),
                CONFIG.brakingZones(), CONFIG.obstacles(), CONFIG.cones(), CONFIG.runoff(),
                CONFIG.pitLane(), CONFIG.sceneryConfiguration(), CONFIG.lightingProfile());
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
