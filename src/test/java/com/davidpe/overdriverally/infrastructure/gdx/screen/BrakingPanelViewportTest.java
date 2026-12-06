package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.BrakingPanel;
import com.davidpe.overdriverally.domain.track.BrakingPanelPlanner;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;
import org.junit.jupiter.api.Test;

/**
 * OVE-87/OVE-91 regression: every braking plate used by the evidence frames must fit completely
 * inside the world viewport at all four camera zoom levels. This is a pure geometric check, no GL
 * and no window.
 *
 * <p><b>Framing model.</b> Once the car is moving, {@code FollowCameraState} converges to
 * {@code camera = car + anticipation}; anticipation is capped at 130 world units along the travel
 * direction. The car therefore sits at the horizontal centre of the 800x600 world viewport and at
 * 50% vertically, shifted by {@code -anticipation / zoom}. The camera is allowed to converge before
 * the approach and pass captures so the plate is measured against the real driving framing.
 *
 * <p><b>HUD exclusion.</b> The HUD is a floating layer drawn over the world; a plate may be covered
 * by the speedometer, lap timer or minimap depending on the framing. That is accepted product
 * behaviour and is not part of this test. The contract checked here is that the plate itself is not
 * clipped by the viewport.
 *
 * <p>800x600 and 1280x720 share the same logical 800x600 {@code FitViewport}, so the world
 * rectangles are identical in logical coordinates; the real evidence captures verify both pixel
 * sizes.
 */
class BrakingPanelViewportTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final float MAX_ANTICIPATION = 130f;
    /** Camera/plate offsets used by the approach (300 before) and pass (-60 after) captures. */
    private static final float EVIDENCE_APPROACH_OFFSET = 300f;
    private static final float EVIDENCE_PASS_OFFSET = -60f;

    /** Conservative plate AABB: the planner's footprint margin covers the renderer border. */
    private static final float HALF_ACROSS = BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f
            + BrakingPanelPlanner.FOOTPRINT_MARGIN;
    private static final float HALF_ALONG = BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f
            + BrakingPanelPlanner.FOOTPRINT_MARGIN;

    @Test
    void approachAndPassFramesKeepEveryPlateInsideTheViewport() {
        for (BrakingPanel panel : TrackDefinition.FIRST_CIRCUIT.planBrakingPanels().panels()) {
            for (CameraDistance level : CameraDistance.values()) {
                assertInsideViewport(panel, level, EVIDENCE_APPROACH_OFFSET, "approach");
                assertInsideViewport(panel, level, EVIDENCE_PASS_OFFSET, "pass");
            }
        }
    }

    private static void assertInsideViewport(BrakingPanel panel, CameraDistance level,
            float carOffset, String moment) {
        TrackPoint tangent = TRACK.tangentAt(panel.progress());
        TrackPoint left = new TrackPoint(-tangent.y(), tangent.x());
        float lateral = TRACK.halfWidth() + TrackSurface.KERB_WIDTH
                + BrakingPanelPlanner.GRASS_GAP
                + BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f;
        float offsetX = left.x() * panel.side().sign() * lateral;
        float offsetY = left.y() * panel.side().sign() * lateral;
        float zoom = level.zoomFactor();

        // carOffset > 0: the car is still before the plate (approach);
        // carOffset < 0: the car has already passed it (pass).
        float carX = VirtualScreenSize.WIDTH / 2f - tangent.x() * MAX_ANTICIPATION / zoom;
        float carY = VirtualScreenSize.HEIGHT / 2f - tangent.y() * MAX_ANTICIPATION / zoom;
        float centreX = carX + (tangent.x() * carOffset + offsetX) / zoom;
        float centreY = carY + (tangent.y() * carOffset + offsetY) / zoom;
        ScreenRect plate = new ScreenRect(centreX - HALF_ACROSS / zoom,
                centreY - HALF_ALONG / zoom, centreX + HALF_ACROSS / zoom,
                centreY + HALF_ALONG / zoom);

        String context = panel.zoneId() + " " + panel.metres() + " m " + moment + " at " + level
                + " zoom " + zoom + ": " + plate;
        assertTrue(plate.inside(VirtualScreenSize.WIDTH, VirtualScreenSize.HEIGHT),
                context + " must be fully visible");
    }

    /** Axis-aligned rectangle in logical world/viewport coordinates. */
    private record ScreenRect(float left, float bottom, float right, float top) {

        boolean inside(float width, float height) {
            return left >= 0f && bottom >= 0f && right <= width && top <= height;
        }
    }
}
