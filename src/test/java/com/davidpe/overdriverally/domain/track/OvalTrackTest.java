package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Pure JUnit geometry tests for {@link OvalTrack}; no LibGDX / GL backend required.
 */
class OvalTrackTest {

    private static final float EPS = 1.0e-3f;
    private static final OvalTrack TRACK = OvalTrack.FIRST_CIRCUIT;

    // ---- FIRST_CIRCUIT dimensions -------------------------------------------------

    @Test
    void firstCircuitHasRequiredDimensions() {
        assertEquals(1800f, TRACK.straightLength(), EPS);
        assertEquals(450f, TRACK.radius(), EPS);
        assertEquals(160f, TRACK.width(), EPS);
    }

    // ---- straights ----------------------------------------------------------------

    @Test
    void straightsAreAtXPlusMinusRadiusBetweenYPlusMinusStraightHalfLength() {
        // x = ±450 centerline between y = ±900.
        assertEquals(450f, TRACK.rightStraightX(), EPS);
        assertEquals(-450f, TRACK.leftStraightX(), EPS);
        assertEquals(900f, TRACK.straightHalfLength(), EPS);

        for (float y : new float[] {-900f, -450f, 0f, 450f, 900f}) {
            assertEquals(0f, TRACK.distanceFromCenterline(450f, y), EPS, "right straight at y=" + y);
            assertEquals(0f, TRACK.distanceFromCenterline(-450f, y), EPS, "left straight at y=" + y);
            assertTrue(TRACK.isAsphalt(450f, y));
            assertTrue(TRACK.isAsphalt(-450f, y));
        }
    }

    // ---- curve centers and radii --------------------------------------------------

    @Test
    void curveCentersAreAtOriginXPlusMinusStraightHalfLength() {
        assertEquals(new TrackPoint(0f, 900f), TRACK.topCurveCenter());
        assertEquals(new TrackPoint(0f, -900f), TRACK.bottomCurveCenter());
    }

    @Test
    void radiiAndWidthAreDerivedFromTrack() {
        assertEquals(160f, TRACK.width(), EPS);
        assertEquals(80f, TRACK.halfWidth(), EPS);
        assertEquals(370f, TRACK.innerRadius(), EPS);   // radius - width/2
        assertEquals(530f, TRACK.outerRadius(), EPS);   // radius + width/2
        assertEquals(450f, TRACK.radius(), EPS);        // centerline radius
    }

    // ---- bounds / bounding box ----------------------------------------------------

    @Test
    void boundsAreDerivedFromGeometry() {
        TrackBounds bounds = TRACK.bounds();
        assertEquals(-530f, bounds.minX(), EPS);   // -(radius + width/2)
        assertEquals(530f, bounds.maxX(), EPS);    // +(radius + width/2)
        assertEquals(-1430f, bounds.minY(), EPS);  // -(straightLength/2 + radius + width/2)
        assertEquals(1430f, bounds.maxY(), EPS);   // +(straightLength/2 + radius + width/2)
        assertEquals(1060f, bounds.width(), EPS);
        assertEquals(2860f, bounds.height(), EPS);
        assertEquals(new TrackPoint(0f, 0f), bounds.center());
    }

    // ---- centerline length --------------------------------------------------------

    @Test
    void centerlineLengthIsTwoStraightsPlusFullCircle() {
        float expected = 3600f + 900f * (float) Math.PI; // 6427.43...
        assertEquals(expected, TRACK.centerlineLength(), 0.01f);
        assertEquals(6427.43f, TRACK.centerlineLength(), 0.01f);
        assertEquals(2f * TRACK.straightLength() + 2f * (float) Math.PI * TRACK.radius(),
                TRACK.centerlineLength(), EPS);
    }

    // ---- centers are asphalt ------------------------------------------------------

    @Test
    void centerOfBothStraightsIsAsphalt() {
        // midpoint of each straight, on the centerline
        assertTrue(TRACK.isAsphalt(450f, 0f));
        assertTrue(TRACK.isAsphalt(-450f, 0f));
        assertEquals(0f, TRACK.distanceFromCenterline(450f, 0f), EPS);
        assertEquals(0f, TRACK.distanceFromCenterline(-450f, 0f), EPS);
    }

    @Test
    void centerOfBothCurvesIsAsphalt() {
        // midpoint of each semicircle, on the centerline
        float topMidY = 900f + 450f;    // 1350
        float bottomMidY = -900f - 450f; // -1350
        assertTrue(TRACK.isAsphalt(0f, topMidY));
        assertTrue(TRACK.isAsphalt(0f, bottomMidY));
        assertEquals(0f, TRACK.distanceFromCenterline(0f, topMidY), EPS);
        assertEquals(0f, TRACK.distanceFromCenterline(0f, bottomMidY), EPS);
    }

    @Test
    void curveCentersOfCurvatureAreInfieldGrass() {
        // sanity: centers of curvature (0,±900) are infield grass, distinct from centerline
        assertFalse(TRACK.isAsphalt(0f, 900f));
        assertFalse(TRACK.isAsphalt(0f, -900f));
    }

    // ---- edges --------------------------------------------------------------------

    @Test
    void innerAndOuterEdgesAreAsphaltAndGrassJustOutside() {
        float inner = TRACK.innerRadius(); // 370
        float outer = TRACK.outerRadius(); // 530

        // right straight, y=0
        assertEquals(-TRACK.halfWidth(), TRACK.distanceFromCenterline(inner, 0f), EPS);
        assertEquals(TRACK.halfWidth(), TRACK.distanceFromCenterline(outer, 0f), EPS);
        assertTrue(TRACK.isAsphalt(inner, 0f), "inner edge");
        assertTrue(TRACK.isAsphalt(outer, 0f), "outer edge");
        assertTrue(TRACK.isAsphalt(inner + EPS, 0f), "just inside inner edge");
        assertTrue(TRACK.isAsphalt(outer - EPS, 0f), "just inside outer edge");
        assertFalse(TRACK.isAsphalt(inner - 1f, 0f), "inner grass just outside inner edge");
        assertFalse(TRACK.isAsphalt(outer + 1f, 0f), "outer grass just outside outer edge");

        // left straight, y=0 (mirrored)
        assertTrue(TRACK.isAsphalt(-inner, 0f));
        assertTrue(TRACK.isAsphalt(-outer, 0f));
        assertTrue(TRACK.isAsphalt(-inner - EPS, 0f), "just inside inner edge (left)");
        assertTrue(TRACK.isAsphalt(-outer + EPS, 0f), "just inside outer edge (left)");
        assertFalse(TRACK.isAsphalt(-inner + 1f, 0f), "inner grass just outside inner edge (left)");
        assertFalse(TRACK.isAsphalt(-outer - 1f, 0f), "outer grass just outside outer edge (left)");
    }

    @Test
    void innerAndOuterEdgesOnCurvesAreAsphaltAndGrassJustOutside() {
        float inner = TRACK.innerRadius();
        float outer = TRACK.outerRadius();

        // top curve, center (0,900): inner edge radius `inner`, outer edge radius `outer`
        assertTrue(TRACK.isAsphalt(0f, 900f + inner), "inner edge of top curve");
        assertTrue(TRACK.isAsphalt(0f, 900f + outer), "outer edge of top curve");
        assertFalse(TRACK.isAsphalt(0f, 900f + inner - 1f), "inner grass on top curve");
        assertFalse(TRACK.isAsphalt(0f, 900f + outer + 1f), "outer grass on top curve");

        // bottom curve, center (0,-900)
        assertTrue(TRACK.isAsphalt(0f, -900f - inner), "inner edge of bottom curve");
        assertTrue(TRACK.isAsphalt(0f, -900f - outer), "outer edge of bottom curve");
        assertFalse(TRACK.isAsphalt(0f, -900f - inner + 1f), "inner grass on bottom curve");
        assertFalse(TRACK.isAsphalt(0f, -900f - outer - 1f), "outer grass on bottom curve");
    }

    // ---- inner / outer grass ------------------------------------------------------

    @Test
    void infieldAndOutfieldAreGrass() {
        assertFalse(TRACK.isAsphalt(0f, 0f));           // circuit center, infield grass
        assertFalse(TRACK.isAsphalt(0f, 900f));         // curve center of curvature
        assertFalse(TRACK.isAsphalt(450f, 5000f));      // far outside
        assertFalse(TRACK.isAsphalt(10000f, 0f));       // far outside
        assertTrue(TRACK.distanceFromCenterline(0f, 0f) < 0f, "infield has negative distance");
        assertTrue(TRACK.distanceFromCenterline(10000f, 0f) > 0f, "outfield has positive distance");
    }

    // ---- joins --------------------------------------------------------------------

    @Test
    void straightCurveJoinsAreConsistent() {
        float r = TRACK.radius();                 // 450
        float inner = TRACK.innerRadius();        // 370
        float outer = TRACK.outerRadius();        // 530
        float joinY = TRACK.straightHalfLength(); // 900

        for (float signX : new float[] {-1f, 1f}) {
            for (float signY : new float[] {-1f, 1f}) {
                float cx = signX * r;             // join x = ±450
                float jy = signY * joinY;         // join y = ±900

                // centerline join point is asphalt
                assertEquals(0f, TRACK.distanceFromCenterline(cx, jy), EPS);
                assertTrue(TRACK.isAsphalt(cx, jy), "join centerline");

                // inner edge at join is asphalt boundary; outer edge at join is asphalt boundary
                float innerX = signX * inner;     // ±370
                float outerX = signX * outer;     // ±530
                assertTrue(TRACK.isAsphalt(innerX, jy), "inner edge at join");
                assertTrue(TRACK.isAsphalt(outerX, jy), "outer edge at join");
                assertEquals(-TRACK.halfWidth(), TRACK.distanceFromCenterline(innerX, jy), EPS);
                assertEquals(TRACK.halfWidth(), TRACK.distanceFromCenterline(outerX, jy), EPS);

                // just outside each edge at the join is grass
                assertFalse(TRACK.isAsphalt(innerX - signX * 1f, jy), "inner grass at join");
                assertFalse(TRACK.isAsphalt(outerX + signX * 1f, jy), "outer grass at join");

                // continuity across the join, both straight-side and curve-side
                float before = TRACK.distanceFromCenterline(cx, jy - signY * EPS);
                float after = TRACK.distanceFromCenterline(cx, jy + signY * EPS);
                assertEquals(before, after, 0.05f, "distance continuous across join");
                assertTrue(TRACK.isAsphalt(cx, jy - signY * EPS));
                assertTrue(TRACK.isAsphalt(cx, jy + signY * EPS));
            }
        }
    }

    // ---- invalid dimensions -------------------------------------------------------

    @Test
    void rejectsInvalidStraightLength() {
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(0f, 450f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(-1800f, 450f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(Float.NaN, 450f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(Float.POSITIVE_INFINITY, 450f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(Float.NEGATIVE_INFINITY, 450f, 160f));
    }

    @Test
    void rejectsInvalidRadius() {
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 0f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, -450f, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, Float.NaN, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, Float.POSITIVE_INFINITY, 160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, Float.NEGATIVE_INFINITY, 160f));
    }

    @Test
    void rejectsInvalidWidth() {
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, 0f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, -160f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, Float.NEGATIVE_INFINITY));
    }

    @Test
    void rejectsWidthNotSmallerThanDiameter() {
        // contract: width < diameter; width == diameter rejected
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, 900f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, 901f));
        assertThrows(IllegalArgumentException.class, () -> new OvalTrack(1800f, 450f, 100000f));
    }

    @Test
    void rejectsNonFiniteQueryCoordinates() {
        assertThrows(IllegalArgumentException.class, () -> TRACK.distanceFromCenterline(Float.NaN, 0f));
        assertThrows(IllegalArgumentException.class, () -> TRACK.distanceFromCenterline(0f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> TRACK.distanceFromCenterline(Float.POSITIVE_INFINITY, 0f));
        assertThrows(IllegalArgumentException.class, () -> TRACK.distanceFromCenterline(0f, Float.NEGATIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> TRACK.isAsphalt(Float.NaN, 0f));
        assertThrows(IllegalArgumentException.class, () -> TRACK.isAsphalt(0f, Float.NaN));
    }
}
