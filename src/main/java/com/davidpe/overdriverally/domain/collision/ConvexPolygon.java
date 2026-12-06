package com.davidpe.overdriverally.domain.collision;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Immutable strictly-convex polygon in world units, normalized to counter-clockwise winding.
 *
 * <p>Used both as the authoritative footprint of a static obstacle and as the geometric input of
 * the generic collision solver. The constructor rejects fewer than three vertices, repeated or
 * collinear vertices, zero area and non-convex input. Outward unit axes and bounds are cached once
 * so per-step collision queries allocate nothing.
 */
public final class ConvexPolygon {

    private static final float CONVEXITY_EPSILON = 1e-4f;
    private static final float AREA_EPSILON = 1e-4f;

    private final Vec2[] vertices;
    private final Vec2[] axes;
    private final Aabb bounds;
    private final Vec2 centroid;
    private final float minimumWidth;

    public ConvexPolygon(List<Vec2> input) {
        Objects.requireNonNull(input, "vertices");
        if (input.size() < 3) {
            throw new IllegalArgumentException("A convex polygon needs at least three vertices");
        }
        List<Vec2> points = new ArrayList<>(input.size());
        for (Vec2 point : input) {
            points.add(Objects.requireNonNull(point, "vertex"));
        }
        // Normalize to counter-clockwise. A clockwise polygon is a valid shape; rejecting it would
        // make data entry needlessly fragile. Self-intersecting or concave input still fails below.
        if (signedArea(points) < 0f) {
            java.util.Collections.reverse(points);
        }
        float area = signedArea(points);
        if (!(area > AREA_EPSILON) || !Float.isFinite(area)) {
            throw new IllegalArgumentException("Polygon area must be positive and finite");
        }
        for (int i = 0; i < points.size(); i++) {
            Vec2 previous = points.get((i - 1 + points.size()) % points.size());
            Vec2 current = points.get(i);
            Vec2 next = points.get((i + 1) % points.size());
            if (current.subtract(previous).lengthSquared() < 1e-8f) {
                throw new IllegalArgumentException("Polygon has a repeated consecutive vertex");
            }
            float turn = current.subtract(previous).cross(next.subtract(current));
            if (turn <= CONVEXITY_EPSILON) {
                throw new IllegalArgumentException("Polygon must be strictly convex");
            }
        }

        this.vertices = points.toArray(new Vec2[0]);
        this.axes = new Vec2[vertices.length];
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float sumX = 0f;
        float sumY = 0f;
        for (int i = 0; i < vertices.length; i++) {
            Vec2 a = vertices[i];
            Vec2 b = vertices[(i + 1) % vertices.length];
            Vec2 edge = b.subtract(a);
            axes[i] = edge.rightNormal().normalized();
            minX = Math.min(minX, a.x());
            minY = Math.min(minY, a.y());
            maxX = Math.max(maxX, a.x());
            maxY = Math.max(maxY, a.y());
            sumX += a.x();
            sumY += a.y();
        }
        this.bounds = new Aabb(minX, minY, maxX, maxY);
        this.centroid = new Vec2(sumX / vertices.length, sumY / vertices.length);
        this.minimumWidth = computeMinimumWidth();
    }

    /** Defensive-copy list of the normalized counter-clockwise vertices. */
    public List<Vec2> vertices() {
        return List.copyOf(Arrays.asList(vertices));
    }

    public int vertexCount() {
        return vertices.length;
    }

    public Vec2 vertex(int index) {
        return vertices[index];
    }

    public float x(int index) {
        return vertices[index].x();
    }

    public float y(int index) {
        return vertices[index].y();
    }

    /** Cached outward unit normals, one per edge. */
    public List<Vec2> axes() {
        return List.copyOf(Arrays.asList(axes));
    }

    public Vec2 axis(int index) {
        return axes[index];
    }

    public Aabb bounds() {
        return bounds;
    }

    /** Average of the vertices; inside every strictly-convex polygon. */
    public Vec2 centroid() {
        return centroid;
    }

    /** Smallest projection width over all edge normals (world units). */
    public float minimumWidth() {
        return minimumWidth;
    }

    public boolean contains(float x, float y) {
        for (int i = 0; i < vertices.length; i++) {
            Vec2 a = vertices[i];
            Vec2 edge = vertices[(i + 1) % vertices.length].subtract(a);
            if (edge.cross(new Vec2(x - a.x(), y - a.y())) < -1e-4f) {
                return false;
            }
        }
        return true;
    }

    private float computeMinimumWidth() {
        float minimum = Float.MAX_VALUE;
        for (Vec2 axis : axes) {
            float min = Float.MAX_VALUE;
            float max = -Float.MAX_VALUE;
            for (Vec2 vertex : vertices) {
                float projection = vertex.dot(axis);
                min = Math.min(min, projection);
                max = Math.max(max, projection);
            }
            minimum = Math.min(minimum, max - min);
        }
        return minimum;
    }

    private static float signedArea(List<Vec2> points) {
        float area = 0f;
        for (int i = 0; i < points.size(); i++) {
            Vec2 a = points.get(i);
            Vec2 b = points.get((i + 1) % points.size());
            area += a.cross(b);
        }
        return area * 0.5f;
    }
}
