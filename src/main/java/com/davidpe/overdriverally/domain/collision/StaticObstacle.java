package com.davidpe.overdriverally.domain.collision;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Generic immutable static obstacle: id, material and one or more convex pieces. This is the
 * non-track-specific object the collision engine accepts; a rotated rectangular wall, a prop or a
 * grandstand all use the same contract.
 */
public final class StaticObstacle implements TrackObstacle {

    private final String id;
    private final ObstacleMaterial material;
    private final List<ConvexPolygon> pieces;
    private final Aabb bounds;
    private final float minimumThickness;

    public StaticObstacle(String id, ObstacleMaterial material, List<ConvexPolygon> pieces) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("StaticObstacle requires a non-blank id");
        }
        this.id = id;
        this.material = Objects.requireNonNull(material, "material");
        Objects.requireNonNull(pieces, "pieces");
        if (pieces.isEmpty()) {
            throw new IllegalArgumentException("StaticObstacle requires at least one piece");
        }
        List<ConvexPolygon> copy = new ArrayList<>(pieces.size());
        Aabb combined = null;
        float minimum = Float.MAX_VALUE;
        for (ConvexPolygon piece : pieces) {
            ConvexPolygon validated = Objects.requireNonNull(piece, "piece");
            copy.add(validated);
            combined = combined == null ? validated.bounds() : combined.union(validated.bounds());
            minimum = Math.min(minimum, validated.minimumWidth());
        }
        this.pieces = List.copyOf(copy);
        this.bounds = combined;
        this.minimumThickness = minimum;
    }

    /** One oriented rectangle. {@code headingDegrees} follows the car convention (clockwise from +Y). */
    public static StaticObstacle rectangle(String id, ObstacleMaterial material, float centerX,
            float centerY, float headingDegrees, float length, float depth) {
        return new StaticObstacle(id, material,
                List.of(rectanglePiece(centerX, centerY, headingDegrees, length, depth)));
    }

    /** Counter-clockwise rectangle corners; shared by obstacles and tests. */
    public static ConvexPolygon rectanglePiece(float centerX, float centerY, float headingDegrees,
            float length, float depth) {
        if (!Float.isFinite(centerX) || !Float.isFinite(centerY)
                || !Float.isFinite(headingDegrees) || !Float.isFinite(length)
                || !Float.isFinite(depth) || length <= 0f || depth <= 0f) {
            throw new IllegalArgumentException("Rectangle needs finite positive dimensions");
        }
        double radians = Math.toRadians(headingDegrees);
        Vec2 along = new Vec2((float) Math.sin(radians), (float) Math.cos(radians));
        Vec2 right = new Vec2((float) Math.cos(radians), (float) -Math.sin(radians));
        Vec2 centre = new Vec2(centerX, centerY);
        float halfLength = length / 2f;
        float halfDepth = depth / 2f;
        return new ConvexPolygon(List.of(
                centre.subtract(along.scale(halfLength)).subtract(right.scale(halfDepth)),
                centre.add(along.scale(halfLength)).subtract(right.scale(halfDepth)),
                centre.add(along.scale(halfLength)).add(right.scale(halfDepth)),
                centre.subtract(along.scale(halfLength)).add(right.scale(halfDepth))));
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public ObstacleMaterial material() {
        return material;
    }

    @Override
    public List<ConvexPolygon> pieces() {
        return pieces;
    }

    @Override
    public Aabb bounds() {
        return bounds;
    }

    @Override
    public float minimumThickness() {
        return minimumThickness;
    }
}
