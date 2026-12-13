package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSide;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

/** OVE-132/137: geometric sand recognition and smooth three-surface blending in the sampler. */
class SandSurfaceSamplerTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final TrackSurface SAND_SURFACE = new TrackSurface(TRACK,
            TrackDefinition.FIRST_CIRCUIT.runoff().sand());
    private static final float DT = DrivingTuning.SIMULATION_STEP_SECONDS;

    /** World point at {@code lateral} from the centreline with the track heading there. */
    private static float[] poseAt(float progress, float lateral) {
        TrackPoint center = TRACK.pointAt(progress);
        TrackPoint tangent = TRACK.tangentAt(progress);
        float x = center.x() - tangent.y() * lateral;
        float y = center.y() + tangent.x() * lateral;
        float heading = (float) ((Math.toDegrees(Math.atan2(tangent.x(), tangent.y())) + 360f)
                % 360f);
        return new float[] {x, y, heading};
    }

    private static void converge(SurfaceSampler sampler, float[] pose, int steps) {
        for (int i = 0; i < steps; i++) {
            sampler.update(pose[0], pose[1], pose[2], DT);
        }
    }

    @Test
    void carFullyOnSandUsesSandTuningBetweenAsphaltAndGrass() {
        // Outside of the tight top curve: sand runs from lateral 109 to about 347 there.
        float[] pose = poseAt(18_387f, 210f);
        SurfaceSampler sampler = new SurfaceSampler(SAND_SURFACE);
        assertEquals(1f, sampler.sandFractionAt(pose[0], pose[1], pose[2]), 1e-6f);
        assertEquals(0f, sampler.asphaltFractionAt(pose[0], pose[1], pose[2]), 1e-6f);
        assertEquals(0b1111, sampler.sandMaskAt(pose[0], pose[1], pose[2]));
        converge(sampler, pose, 400);
        assertEquals(DrivingTuning.SAND_LATERAL_GRIP, sampler.lateralGrip(), 0.02f);
        assertEquals(DrivingTuning.SAND_COAST_RESISTANCE, sampler.coastResistance(), 0.5f);
        assertEquals(DrivingTuning.SAND_ENGINE_SPEED_LIMIT, sampler.engineSpeedLimit(), 1f);
        assertEquals(1f, sampler.sandFraction(), 1e-6f);
        assertTrue(DrivingTuning.GRASS_LATERAL_GRIP < DrivingTuning.SAND_LATERAL_GRIP
                && DrivingTuning.SAND_LATERAL_GRIP < DrivingTuning.ASPHALT_LATERAL_GRIP);
        assertTrue(DrivingTuning.COAST_RESISTANCE < DrivingTuning.SAND_COAST_RESISTANCE
                && DrivingTuning.SAND_COAST_RESISTANCE < DrivingTuning.GRASS_COAST_RESISTANCE);
    }

    @Test
    void halfOnSandBlendsHalfwayWithoutAStep() {
        // Return straight heading east: centre 13 units past the kerb edge puts the two outer
        // wheels in sand (lateral 135) and the two inner wheels on the kerb edge (lateral 109).
        float[] pose = poseAt(30_000f, TrackSide.LEFT_OF_TRAVEL.sign()
                * (TRACK.halfWidth() + TrackSurface.KERB_WIDTH + 13f));
        SurfaceSampler sampler = new SurfaceSampler(SAND_SURFACE);
        assertEquals(0.5f, sampler.sandFractionAt(pose[0], pose[1], pose[2]), 1e-6f);
        assertEquals(0.5f, sampler.asphaltFractionAt(pose[0], pose[1], pose[2]), 1e-6f);
        converge(sampler, pose, 400);
        assertEquals(0.5f * DrivingTuning.ASPHALT_LATERAL_GRIP
                + 0.5f * DrivingTuning.SAND_LATERAL_GRIP, sampler.lateralGrip(), 0.02f);
    }

    @Test
    void reservedFinishStraightStaysGrassWithoutSand() {
        float[] pose = poseAt(500f, 170f);
        SurfaceSampler sampler = new SurfaceSampler(SAND_SURFACE);
        assertEquals(0f, sampler.sandFractionAt(pose[0], pose[1], pose[2]), 1e-6f);
        converge(sampler, pose, 400);
        assertEquals(DrivingTuning.GRASS_LATERAL_GRIP, sampler.lateralGrip(), 0.02f);
        assertEquals(DrivingTuning.GRASS_COAST_RESISTANCE, sampler.coastResistance(), 0.5f);
    }

    @Test
    void recoversAsphaltSmoothlyAfterSand() {
        SurfaceSampler sampler = new SurfaceSampler(SAND_SURFACE);
        float[] sandPose = poseAt(18_387f, 210f);
        converge(sampler, sandPose, 400);
        assertEquals(DrivingTuning.SAND_LATERAL_GRIP, sampler.lateralGrip(), 0.02f);

        float[] asphaltPose = poseAt(18_387f, 0f);
        sampler.update(asphaltPose[0], asphaltPose[1], asphaltPose[2], DT);
        assertTrue(sampler.lateralGrip() > DrivingTuning.SAND_LATERAL_GRIP
                        && sampler.lateralGrip() < DrivingTuning.ASPHALT_LATERAL_GRIP,
                "grip recovers through the transition, never steps");
        converge(sampler, asphaltPose, 600);
        assertEquals(DrivingTuning.ASPHALT_LATERAL_GRIP, sampler.lateralGrip(), 0.02f);
        assertEquals(0f, sampler.sandFraction(), 1e-6f);
    }

    @Test
    void blendHelpersCoverThreeSurfaces() {
        assertEquals(DrivingTuning.SAND_LATERAL_GRIP, SurfaceSampler.blendGrip(0f, 1f), 1e-6f);
        assertEquals(DrivingTuning.SAND_COAST_RESISTANCE, SurfaceSampler.blendResistance(0f, 1f),
                1e-6f);
        assertEquals(DrivingTuning.SAND_ENGINE_SPEED_LIMIT,
                SurfaceSampler.blendEngineSpeedLimit(0f, 1f), 1e-6f);
        assertEquals(0.25f * DrivingTuning.ASPHALT_LATERAL_GRIP
                        + 0.5f * DrivingTuning.SAND_LATERAL_GRIP
                        + 0.25f * DrivingTuning.GRASS_LATERAL_GRIP,
                SurfaceSampler.blendGrip(0.25f, 0.5f), 1e-6f);
        // The historic two-surface helpers keep their exact contracts.
        assertEquals(DrivingTuning.GRASS_LATERAL_GRIP, SurfaceSampler.blendGrip(0f), 1e-6f);
        assertEquals(DrivingTuning.COAST_RESISTANCE, SurfaceSampler.blendResistance(1f), 1e-6f);
    }

    @Test
    void surfaceWithoutSandKeepsHistoricGrassBehaviour() {
        SurfaceSampler sampler = new SurfaceSampler(new TrackSurface(TRACK));
        float[] pose = poseAt(18_387f, 210f);
        assertEquals(0f, sampler.sandFractionAt(pose[0], pose[1], pose[2]), 1e-6f);
        converge(sampler, pose, 400);
        assertEquals(DrivingTuning.GRASS_LATERAL_GRIP, sampler.lateralGrip(), 0.02f);
        assertEquals(0b1111, sampler.grassMaskAt(pose[0], pose[1], pose[2]));
    }
}
