package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** OVE-94: reusable straight/curved grandstand geometry shared by rendering and collision. */
class GrandstandTest {

    private static final ObstacleMaterial MATERIAL = new ObstacleMaterial(0.15f, 0.55f);

    @Test
    void straightModuleIsOneOrientedRectangleWithCorrectBounds() {
        StraightGrandstand stand = new StraightGrandstand(
                "straight", MATERIAL, 1000f, 200f, 10f, 20f, 90f, 200f, 60f, 4, 3, 80f);
        assertEquals(GrandstandKind.STRAIGHT, stand.kind());
        assertEquals(1, stand.pieces().size());
        assertEquals(new Aabb(-90f, -10f, 110f, 50f), stand.bounds());
        assertEquals(200f * 60f, area(stand.pieces().get(0)), 1e-2f);
        assertEquals(60f, stand.minimumThickness(), 1e-4f);
    }

    @Test
    void straightRotationGrowsTheAxisAlignedBounds() {
        StraightGrandstand rotated = new StraightGrandstand(
                "rotated", MATERIAL, 0f, 0f, 0f, 0f, 45f, 200f, 100f, 4, 3, 80f);
        Aabb bounds = rotated.bounds();
        assertTrue(bounds.width() > 190f && bounds.width() < 220f);
        assertTrue(bounds.height() > 190f && bounds.height() < 220f);
    }

    @Test
    void curvedModuleIsAHollowAnnularSectorWithoutGaps() {
        CurvedGrandstand stand = new CurvedGrandstand(
                "curve", MATERIAL, 5000f, 0f, 0f, 500f, 620f, 10f, 90f, 5, 4, 80f);
        List<ConvexPolygon> pieces = stand.pieces();
        assertTrue(pieces.size() >= 6, "a 90 degree sweep is split into convex pieces");
        for (ConvexPolygon piece : pieces) {
            assertTrue(piece.minimumWidth() > 0f);
        }
        // Consecutive pieces share their radial edge exactly: no gaps.
        for (int i = 0; i + 1 < pieces.size(); i++) {
            Set<Vec2> first = new HashSet<>(pieces.get(i).vertices());
            long shared = pieces.get(i + 1).vertices().stream().filter(first::contains).count();
            assertEquals(2, shared, "radial edge is shared by adjacent pieces");
        }
        for (ConvexPolygon piece : pieces) {
            for (Vec2 vertex : piece.vertices()) {
                float radius = vertex.length();
                assertTrue(radius >= 500f - 1e-2f && radius <= 620f + 1e-2f);
            }
        }
        // The hollow centre is not covered by any piece.
        for (ConvexPolygon piece : pieces) {
            assertFalse(piece.contains(0f, 0f), "the annular interior stays open");
        }
        assertEquals(120f, stand.depth(), 1e-4f);
    }

    @Test
    void curvedEndCapsAreClosedAndSweepDirectionIsSupported() {
        CurvedGrandstand clockwise = new CurvedGrandstand(
                "clockwise", MATERIAL, 0f, 0f, 0f, 300f, 400f, 20f, -60f, 4, 3, 60f);
        List<ConvexPolygon> pieces = clockwise.pieces();
        assertTrue(pieces.size() >= 4);
        for (int i = 0; i + 1 < pieces.size(); i++) {
            Set<Vec2> first = new HashSet<>(pieces.get(i).vertices());
            long shared = pieces.get(i + 1).vertices().stream().filter(first::contains).count();
            assertEquals(2, shared);
        }
        assertTrue(clockwise.bounds().minX() >= -1f);
    }

    @Test
    void rejectsInvalidDimensionsAndRadii() {
        assertThrows(IllegalArgumentException.class, () -> new StraightGrandstand(
                "bad", MATERIAL, 0f, 0f, 0f, 0f, 0f, -1f, 60f, 4, 3, 80f));
        assertThrows(IllegalArgumentException.class, () -> new StraightGrandstand(
                "bad", MATERIAL, 0f, 0f, 0f, 0f, 0f, 100f, 60f, 1, 3, 80f));
        assertThrows(IllegalArgumentException.class, () -> new CurvedGrandstand(
                "bad", MATERIAL, 0f, 0f, 0f, 0f, 100f, 0f, 90f, 4, 3, 80f));
        assertThrows(IllegalArgumentException.class, () -> new CurvedGrandstand(
                "bad", MATERIAL, 0f, 0f, 0f, 500f, 400f, 0f, 90f, 4, 3, 80f));
        assertThrows(IllegalArgumentException.class, () -> new CurvedGrandstand(
                "bad", MATERIAL, 0f, 0f, 0f, 500f, 600f, 0f, 0f, 4, 3, 80f));
        assertThrows(IllegalArgumentException.class, () -> new CurvedGrandstand(
                "bad", MATERIAL, 0f, 0f, 0f, 500f, 600f, 0f, 90f, 4, 0, 80f));
    }

    private static float area(ConvexPolygon polygon) {
        float area = 0f;
        for (int i = 0; i < polygon.vertexCount(); i++) {
            area += polygon.vertex(i).cross(polygon.vertex((i + 1) % polygon.vertexCount()));
        }
        return Math.abs(area) * 0.5f;
    }
}
