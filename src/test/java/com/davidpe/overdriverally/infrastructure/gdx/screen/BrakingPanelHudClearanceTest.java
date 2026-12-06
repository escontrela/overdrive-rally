package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.track.BrakingPanel;
import com.davidpe.overdriverally.domain.track.BrakingPanelPlanner;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;
import com.davidpe.overdriverally.infrastructure.gdx.ui.TrackMinimap;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-87/OVE-91 regression: the real Stage 1 framing must never hide a braking plate under the
 * fixed HUD. This is a pure geometric check, no GL and no window.
 *
 * <p><b>Framing model.</b> Once the car is moving, {@code FollowCameraState} converges to
 * {@code camera = car + anticipation}; anticipation is capped at 130 world units along the travel
 * direction. The car therefore sits at the horizontal centre of the 800x600 world viewport and at
 * 50% vertically, shifted by {@code -anticipation / zoom}. The old evidence capture rendered a
 * single frame after teleporting the car, so it still used the 35% spawn framing and made a safe
 * sign look trapped in the lower-left corner. The approach and pass captures now let the camera
 * converge first.
 *
 * <p>800x600 and 1280x720 share the same logical 800x600 {@code FitViewport}, so the HUD and world
 * rectangles are identical in logical coordinates; the evidence captures verify both pixel sizes.
 */
class BrakingPanelHudClearanceTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final float MAX_ANTICIPATION = 130f;
    private static final float STEP = 5f;
    /** Samples cover the evidence approach/pass range around each plate. */
    private static final float MIN_CAR_OFFSET = -120f;
    private static final float MAX_CAR_OFFSET = 320f;
    /** Camera/plate offsets used by the approach (300 before) and pass (-60 after) captures. */
    private static final float EVIDENCE_APPROACH_OFFSET = 300f;
    private static final float EVIDENCE_PASS_OFFSET = -60f;

    /** Conservative plate AABB: the planner's footprint margin covers the renderer border. */
    private static final float HALF_ACROSS = BrakingPanelPlanner.PANEL_WIDTH_ACROSS / 2f
            + BrakingPanelPlanner.FOOTPRINT_MARGIN;
    private static final float HALF_ALONG = BrakingPanelPlanner.PANEL_LENGTH_ALONG / 2f
            + BrakingPanelPlanner.FOOTPRINT_MARGIN;

    private static final List<ScreenRect> HUD = hudRects();

    @Test
    void everyPanelStaysClearOfEveryHudRegionAtAllZoomsAndInBothDirections() {
        for (BrakingPanel panel : TrackDefinition.FIRST_CIRCUIT.planBrakingPanels().panels()) {
            for (CameraDistance level : CameraDistance.values()) {
                for (float anticipation = 0f; anticipation <= MAX_ANTICIPATION;
                        anticipation += MAX_ANTICIPATION / 2f) {
                    for (float carOffset = MIN_CAR_OFFSET; carOffset <= MAX_CAR_OFFSET;
                            carOffset += STEP) {
                        assertClear(panel, level, anticipation, carOffset, false);
                    }
                }
            }
        }
    }

    @Test
    void approachAndPassEvidenceFramesShowTheWholePlate() {
        for (BrakingPanel panel : TrackDefinition.FIRST_CIRCUIT.planBrakingPanels().panels()) {
            for (CameraDistance level : CameraDistance.values()) {
                assertClear(panel, level, MAX_ANTICIPATION, EVIDENCE_APPROACH_OFFSET, true);
                assertClear(panel, level, MAX_ANTICIPATION, EVIDENCE_PASS_OFFSET, true);
            }
        }
    }

    private static void assertClear(BrakingPanel panel, CameraDistance level, float anticipation,
            float carOffset, boolean requireOnScreen) {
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
        float carX = VirtualScreenSize.WIDTH / 2f - tangent.x() * anticipation / zoom;
        float carY = VirtualScreenSize.HEIGHT / 2f - tangent.y() * anticipation / zoom;
        float centreX = carX + (tangent.x() * carOffset + offsetX) / zoom;
        float centreY = carY + (tangent.y() * carOffset + offsetY) / zoom;
        ScreenRect plate = new ScreenRect(centreX - HALF_ACROSS / zoom,
                centreY - HALF_ALONG / zoom, centreX + HALF_ACROSS / zoom,
                centreY + HALF_ALONG / zoom);

        String context = panel.zoneId() + " " + panel.metres() + " m at " + level
                + " zoom " + zoom + ", car offset " + carOffset + ", anticipation "
                + anticipation + ": " + plate;
        if (requireOnScreen) {
            assertTrue(plate.inside(VirtualScreenSize.WIDTH, VirtualScreenSize.HEIGHT),
                    context + " must be fully visible");
        }
        for (ScreenRect hud : HUD) {
            assertFalse(plate.intersects(hud), context + " must not overlap " + hud);
        }
    }

    private static List<ScreenRect> hudRects() {
        List<ScreenRect> rects = new ArrayList<>();
        // Lower-left dashboard.
        rects.add(new ScreenRect(Stage1HudLayout.LEFT, Stage1HudLayout.BOTTOM,
                Stage1HudLayout.LEFT + Stage1HudLayout.WIDTH,
                Stage1HudLayout.BOTTOM + Stage1HudLayout.HEIGHT));
        // Upper-left lap timer; its top is the shared screen margin and it grows down.
        rects.add(new ScreenRect(Stage1HudLayout.LAP_TIMER_X,
                Stage1HudLayout.LAP_TIMER_TOP - LapTimerHud.PANEL_HEIGHT,
                Stage1HudLayout.LAP_TIMER_X + LapTimerHud.PANEL_WIDTH,
                Stage1HudLayout.LAP_TIMER_TOP));
        // Upper-right minimap, anchored with its own fixed margin.
        float minimapX = VirtualScreenSize.WIDTH - TrackMinimap.EDGE_MARGIN - TrackMinimap.PANEL_WIDTH;
        float minimapY = VirtualScreenSize.HEIGHT - TrackMinimap.EDGE_MARGIN - TrackMinimap.PANEL_HEIGHT;
        rects.add(new ScreenRect(minimapX, minimapY,
                minimapX + TrackMinimap.PANEL_WIDTH, minimapY + TrackMinimap.PANEL_HEIGHT));
        return List.copyOf(rects);
    }

    /** Axis-aligned rectangle in logical HUD/world coordinates. */
    private record ScreenRect(float left, float bottom, float right, float top) {

        boolean intersects(ScreenRect other) {
            return right >= other.left && left <= other.right
                    && top >= other.bottom && bottom <= other.top;
        }

        boolean inside(float width, float height) {
            return left >= 0f && bottom >= 0f && right <= width && top <= height;
        }
    }
}
