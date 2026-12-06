package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.track.Grandstand;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-93 PO follow-up: the three main-straight groups must be visible together, not just exist as
 * separate data modules. This is a presentation-level check because it uses the real farthest
 * gameplay zoom, but it only reads pure grandstand bounds; it does not create a window.
 */
class MainStraightGrandstandPanoramaTest {

    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};
    private static final float SCREEN_MARGIN = 20f;
    /** PO follow-up: the three wider groups must still leave a clearly visible grass gap. */
    private static final float MIN_GAP_PIXELS = 60f;

    @Test
    void threeMainStraightGroupsFitTogetherAtTheFarthestZoom() {
        List<Grandstand> groups = TrackDefinition.FIRST_CIRCUIT.grandstands().stream()
                .filter(stand -> stand.id().startsWith("GS-S00"))
                .sorted(Comparator.comparingDouble(Grandstand::progress))
                .toList();
        assertEquals(3, groups.size(), "three separate main-straight groups");
        Aabb union = groups.get(0).bounds();
        for (int i = 1; i < groups.size(); i++) {
            union = union.union(groups.get(i).bounds());
        }

        for (int[] resolution : RESOLUTIONS) {
            int width = resolution[0];
            int height = resolution[1];
            float zoom = CameraDistance.ULTRA_LEJANA.zoomFactor();
            float visibleWidth = width * zoom;
            float visibleHeight = height * zoom;
            float left = union.centerX() - visibleWidth / 2f;
            float right = union.centerX() + visibleWidth / 2f;
            float bottom = union.centerY() - visibleHeight / 2f;
            float top = union.centerY() + visibleHeight / 2f;

            assertTrue(union.width() + 2f * SCREEN_MARGIN <= visibleWidth,
                    "three groups fit horizontally at " + width + "x" + height);
            assertTrue(union.height() + 2f * SCREEN_MARGIN <= visibleHeight,
                    "the group depth fits vertically at " + width + "x" + height);
            for (Grandstand group : groups) {
                Aabb bounds = group.bounds();
                assertTrue(bounds.minX() >= left + SCREEN_MARGIN
                                && bounds.maxX() <= right - SCREEN_MARGIN
                                && bounds.minY() >= bottom + SCREEN_MARGIN
                                && bounds.maxY() <= top - SCREEN_MARGIN,
                        group.id() + " is fully inside the centered panorama");
            }
            for (int i = 0; i + 1 < groups.size(); i++) {
                float gapWorld = gapX(groups.get(i).bounds(), groups.get(i + 1).bounds());
                float gapPixels = gapWorld / visibleWidth * width;
                assertTrue(gapPixels >= MIN_GAP_PIXELS,
                        "grass gap between main-straight groups stays clearly visible on screen");
            }
        }
    }

    private static float gapX(Aabb first, Aabb second) {
        return Math.max(first.minX(), second.minX()) - Math.min(first.maxX(), second.maxX());
    }
}
