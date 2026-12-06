package com.davidpe.overdriverally.domain.collision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** OVE-94: pure, deterministic convex geometry used by both rendering and collisions. */
class ConvexPolygonTest {

    @Test
    void normalizesClockwiseInputToCounterClockwise() {
        ConvexPolygon polygon = new ConvexPolygon(List.of(
                new Vec2(0f, 0f), new Vec2(0f, 10f), new Vec2(10f, 10f), new Vec2(10f, 0f)));
        assertEquals(4, polygon.vertexCount());
        assertTrue(signedArea(polygon) > 0f, "stored winding is counter-clockwise");
    }

    @Test
    void cachesOutwardAxesBoundsAndThickness() {
        ConvexPolygon polygon = StaticObstacle.rectanglePiece(0f, 0f, 0f, 20f, 10f);
        assertEquals(new Aabb(-5f, -10f, 5f, 10f), polygon.bounds());
        assertEquals(10f, polygon.minimumWidth(), 1e-4f);
        for (int i = 0; i < polygon.vertexCount(); i++) {
            Vec2 axis = polygon.axis(i);
            assertEquals(1f, axis.length(), 1e-4f, "axis is unit length");
            Vec2 middle = polygon.vertex(i)
                    .add(polygon.vertex((i + 1) % polygon.vertexCount())).scale(0.5f);
            assertTrue(axis.dot(middle) >= axis.dot(polygon.centroid()) - 1e-3f,
                    "axis points away from the centre");
        }
    }

    @Test
    void containmentIsConsistentWithBounds() {
        ConvexPolygon polygon = StaticObstacle.rectanglePiece(5f, 5f, 35f, 20f, 10f);
        assertTrue(polygon.contains(5f, 5f));
        assertFalse(polygon.contains(100f, 100f));
    }

    @Test
    void rejectsDegenerateConcaveAndRepeatedInput() {
        assertThrows(IllegalArgumentException.class, () -> new ConvexPolygon(List.of(
                new Vec2(0f, 0f), new Vec2(1f, 0f))));
        assertThrows(IllegalArgumentException.class, () -> new ConvexPolygon(List.of(
                new Vec2(0f, 0f), new Vec2(1f, 0f), new Vec2(0f, 0f))));
        assertThrows(IllegalArgumentException.class, () -> new ConvexPolygon(List.of(
                new Vec2(0f, 0f), new Vec2(10f, 0f), new Vec2(5f, 1f), new Vec2(0f, 10f))));
        assertThrows(IllegalArgumentException.class, () -> new ConvexPolygon(List.of(
                new Vec2(0f, 0f), new Vec2(10f, 0f), new Vec2(20f, 0f))));
    }

    @Test
    void vectorMathRejectsNonFiniteValues() {
        assertThrows(IllegalArgumentException.class, () -> new Vec2(Float.NaN, 0f));
        assertThrows(IllegalArgumentException.class, () -> new Vec2(0f, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> new Vec2(0f, 0f).normalized());
        assertEquals(5f, new Vec2(3f, 4f).length(), 1e-6f);
        assertEquals(0f, new Vec2(1f, 0f).dot(new Vec2(0f, 1f)), 0f);
    }

    private static float signedArea(ConvexPolygon polygon) {
        float area = 0f;
        for (int i = 0; i < polygon.vertexCount(); i++) {
            area += polygon.vertex(i).cross(polygon.vertex((i + 1) % polygon.vertexCount()));
        }
        return area * 0.5f;
    }
}
