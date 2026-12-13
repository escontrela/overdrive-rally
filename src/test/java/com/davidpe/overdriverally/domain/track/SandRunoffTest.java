package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** OVE-132/134: pure sand geometry, pit reservation, clamps and determinism. */
class SandRunoffTest {

    private static final TrackDefinition DEF = TrackDefinition.FIRST_CIRCUIT;
    private static final PracticeTrack TRACK = DEF.track();
    private static final SandRunoff SAND = DEF.runoff().sand();
    private static final TrackSurface SURFACE = new TrackSurface(TRACK, SAND);

    private static TrackPoint pointAt(float progress, float lateral) {
        TrackPoint center = TRACK.pointAt(progress);
        TrackPoint tangent = TRACK.tangentAt(progress);
        return new TrackPoint(center.x() - tangent.y() * lateral,
                center.y() + tangent.x() * lateral);
    }

    @Test
    void innerEdgeIsTheOuterKerbEdgeAndOuterEdgeNeverInvadesTrack() {
        assertEquals(TRACK.halfWidth() + TrackSurface.KERB_WIDTH, SAND.innerLateral(), 1e-4f);
        for (int i = 0; i < SAND.sampleCount(); i += 7) {
            for (TrackSide side : TrackSide.values()) {
                float outer = SAND.outerLateralAtSample(i, side);
                if (outer <= SAND.innerLateral()) {
                    continue; // absent band: the stored edge is the kerb edge itself
                }
                TrackPoint edge = pointAt(SAND.sampleProgress(i), side.sign() * outer);
                assertFalse(SURFACE.isAsphaltLike(edge.x(), edge.y()),
                        "outer sand edge off asphalt at sample " + i + " " + side);
                if (outer > SAND.innerLateral() + 4f) {
                    TrackPoint inside = pointAt(SAND.sampleProgress(i),
                            side.sign() * (SAND.innerLateral() + 2f));
                    assertTrue(SAND.isSand(inside.x(), inside.y()),
                            "just beyond the kerb is sand at sample " + i + " " + side);
                }
                TrackPoint kerb = pointAt(SAND.sampleProgress(i),
                        side.sign() * (SAND.innerLateral() - 2f));
                assertFalse(SAND.isSand(kerb.x(), kerb.y()), "kerb is never sand");
            }
        }
    }

    @Test
    void wholeFinishStraightIsReservedOnBothSidesWithSmoothTapers() {
        ProgressInterval pit = DEF.runoff().pitStraightExclusion();
        assertTrue(pit.contains(0f), "finish inside the reservation");
        assertTrue(pit.span() > 8000f && pit.span() < 9000f,
                "the complete straight is reserved, span=" + pit.span());
        for (int i = 0; i < SAND.sampleCount(); i++) {
            float progress = SAND.sampleProgress(i);
            if (pit.contains(progress)) {
                assertEquals(0f, SAND.widthBeyondKerbAt(progress, TrackSide.LEFT_OF_TRAVEL), 0f);
                assertEquals(0f, SAND.widthBeyondKerbAt(progress, TrackSide.RIGHT_OF_TRAVEL), 0f);
            }
        }
        for (float lateral : new float[] {150f, -150f, 260f, -260f}) {
            TrackPoint point = pointAt(600f, lateral);
            assertFalse(SAND.isSand(point.x(), point.y()),
                    "no sand on the reserved straight at lateral " + lateral);
        }
        // Taper: halfway through the transition the band is partial, past it full width returns.
        float transition = DEF.runoff().config().pitTransitionLength();
        float midWest = pit.endProgress() + transition * 0.5f;
        float westWidth = SAND.widthBeyondKerbAt(midWest, TrackSide.RIGHT_OF_TRAVEL);
        assertTrue(westWidth > 0f, "sand tapers back in west of the straight");
        float pastWest = pit.endProgress() + transition + 600f;
        assertTrue(SAND.widthBeyondKerbAt(pastWest, TrackSide.RIGHT_OF_TRAVEL) > 40f,
                "full sand past the west transition");
        float midEast = pit.startProgress() - transition * 0.5f;
        assertTrue(pit.distanceOutside(midEast) > 300f && pit.distanceOutside(midEast) < 400f);
        assertTrue(SAND.widthBeyondKerbAt(midEast, TrackSide.LEFT_OF_TRAVEL) > 0f,
                "sand tapers back in east of the straight");
    }

    @Test
    void curveExteriorsAreWiderThanInteriorsAndStraights() {
        // Tight top curve (S04): left is the outside.
        float leftAtS04 = SAND.widthBeyondKerbAt(16_800f, TrackSide.LEFT_OF_TRAVEL);
        float rightAtS04 = SAND.widthBeyondKerbAt(16_800f, TrackSide.RIGHT_OF_TRAVEL);
        assertTrue(leftAtS04 > rightAtS04 + 40f,
                "exterior wider than interior at S04: " + leftAtS04 + " vs " + rightAtS04);
        // Cone group G3 sits on the outside of the same bend family.
        assertTrue(SAND.widthBeyondKerbAt(18_387f, TrackSide.LEFT_OF_TRAVEL)
                > SAND.widthBeyondKerbAt(18_387f, TrackSide.RIGHT_OF_TRAVEL) + 60f);
        // The widest exterior anywhere beats the nominal straight width.
        float maxWidth = 0f;
        for (int i = 0; i < SAND.sampleCount(); i++) {
            maxWidth = Math.max(maxWidth,
                    SAND.widthBeyondKerbAt(SAND.sampleProgress(i), TrackSide.LEFT_OF_TRAVEL));
            maxWidth = Math.max(maxWidth,
                    SAND.widthBeyondKerbAt(SAND.sampleProgress(i), TrackSide.RIGHT_OF_TRAVEL));
        }
        assertTrue(maxWidth > DEF.runoff().config().straightWidthBeyondKerb() + 40f,
                "curve exteriors exceed straight width: " + maxWidth);
    }

    @Test
    void organicRippleVariesTheEdgeDeterministically() {
        // Return straight outside the reservation: the width is not a uniform band.
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float progress = 29_000f; progress < 32_000f; progress += SAND.sampleStep()) {
            float width = SAND.widthBeyondKerbAt(progress, TrackSide.RIGHT_OF_TRAVEL);
            min = Math.min(min, width);
            max = Math.max(max, width);
        }
        assertTrue(max - min > 15f, "organic variation on the straight: " + min + ".." + max);

        RunoffLayout replanned = RunoffPlanner.plan(TRACK, DEF.grandstands(), DEF.cones(),
                DEF.planBrakingPanels().panels(), DEF.runoff().pitStraightExclusion(),
                DEF.runoff().config());
        for (int i = 0; i < SAND.sampleCount(); i++) {
            for (TrackSide side : TrackSide.values()) {
                assertEquals(SAND.outerLateralAtSample(i, side),
                        replanned.sand().outerLateralAtSample(i, side), 0f,
                        "deterministic sample " + i + " " + side);
            }
        }
    }

    @Test
    void sandEdgeStaysClearOfGrandstands() {
        float margin = DEF.runoff().config().grandstandSandMargin();
        for (int i = 0; i < SAND.sampleCount(); i++) {
            for (TrackSide side : TrackSide.values()) {
                float outer = SAND.outerLateralAtSample(i, side);
                if (outer <= SAND.innerLateral()) {
                    continue;
                }
                TrackPoint edge = pointAt(SAND.sampleProgress(i), side.sign() * outer);
                float distance = RunoffPlanner.distanceToGrandstands(edge.x(), edge.y(),
                        DEF.grandstands());
                assertTrue(distance >= margin - 0.1f,
                        "sand edge clear of grandstands at sample " + i + ": " + distance);
            }
        }
    }

    @Test
    void conesAndPanelsSitFullyInsideTheSandBand() {
        for (ConePlacement cone : DEF.cones()) {
            TrackSide side = cone.lateralOffset() >= 0f
                    ? TrackSide.LEFT_OF_TRAVEL : TrackSide.RIGHT_OF_TRAVEL;
            float outer = SAND.outerLateralAt(cone.progress(), side);
            assertTrue(outer >= Math.abs(cone.lateralOffset()) + ConePlacement.HALF_EXTENT + 18f,
                    "cone " + cone.id() + " fully inside sand, edge at " + outer);
        }
        ProgressInterval pit = DEF.runoff().pitStraightExclusion();
        for (BrakingPanel panel : DEF.planBrakingPanels().panels()) {
            if (pit.contains(panel.progress())) {
                assertEquals(0f, SAND.widthBeyondKerbAt(panel.progress(), panel.side()), 0f,
                        "S01 panels stay on the reserved straight grass");
                continue;
            }
            float signedLat = TRACK.lateralDistanceAt(panel.position().x(), panel.position().y());
            TrackPoint tangent = TRACK.tangentAt(panel.progress());
            float halfAcross = BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f * Math.abs(tangent.y())
                    + BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f * Math.abs(tangent.x());
            float outer = SAND.outerLateralAt(panel.progress(), panel.side());
            assertTrue(outer >= Math.abs(signedLat) + halfAcross + 5f,
                    "panel " + panel.zoneId() + "/" + panel.metres() + " edge clear: outer="
                            + outer + " footprint lat=" + (Math.abs(signedLat) + halfAcross));
        }
    }

    @Test
    void hugeDesiredWidthsAreClampedOffNeighbouringArms() {
        RunoffConfig huge = RunoffConfig.DEFAULT.withMaxExteriorWidthBeyondKerb(900f);
        RunoffLayout layout = RunoffPlanner.plan(TRACK, DEF.grandstands(), DEF.cones(),
                DEF.planBrakingPanels().panels(), DEF.runoff().pitStraightExclusion(), huge);
        SandRunoff sand = layout.sand();
        TrackSurface surface = new TrackSurface(TRACK, sand);
        RunoffPlanner.ReferencePoints reference = new RunoffPlanner.ReferencePoints(TRACK,
                huge.localExclusionArc());
        float forbidden = TRACK.halfWidth() + TrackSurface.KERB_WIDTH
                + huge.neighborClearanceBeyondKerb();
        boolean clampedSomewhere = false;
        for (int i = 0; i < sand.sampleCount(); i++) {
            for (TrackSide side : TrackSide.values()) {
                float outer = sand.outerLateralAtSample(i, side);
                if (outer <= sand.innerLateral()) {
                    continue;
                }
                TrackPoint edge = pointAt(SAND.sampleProgress(i), side.sign() * outer);
                assertFalse(surface.isAsphaltLike(edge.x(), edge.y()),
                        "clamped edge off asphalt at sample " + i);
                float other = reference.distanceToOtherArms(edge.x(), edge.y(),
                        sand.sampleProgress(i));
                assertTrue(other >= forbidden - 1f,
                        "clamped edge keeps neighbour clearance at sample " + i + ": " + other);
                if (sand.widthBeyondKerbAt(sand.sampleProgress(i), side)
                        < huge.maxExteriorWidthBeyondKerb()) {
                    clampedSomewhere = true;
                }
            }
        }
        assertTrue(clampedSomewhere, "a 900-unit desire was actually clamped somewhere");
    }

    @Test
    void emptyRunoffHasNoSandAnywhere() {
        SandRunoff empty = SandRunoff.empty(TRACK);
        TrackPoint point = pointAt(18_387f, 200f);
        assertFalse(empty.isSand(point.x(), point.y()));
        assertFalse(new TrackSurface(TRACK).isSand(point.x(), point.y()),
                "historic surface has no sand");
        assertThrows(IllegalArgumentException.class, () -> SAND.isSand(Float.NaN, 0f));
    }

    @Test
    void progressIntervalWrapsAcrossTheFinish() {
        ProgressInterval pit = DEF.runoff().pitStraightExclusion();
        assertTrue(pit.wraps());
        assertTrue(pit.contains(0f));
        assertTrue(pit.contains(TRACK.centerlineLength() - 10f));
        assertTrue(pit.contains(4000f));
        assertFalse(pit.contains(10_000f));
        assertEquals(350f, pit.distanceOutside(pit.endProgress() + 350f), 1e-3f);
        assertEquals(0f, pit.distanceOutside(1000f), 0f);
        List<BrakingPanel> panels = DEF.planBrakingPanels().panels();
        assertFalse(panels.isEmpty());
    }
}
