package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.StaticObstacle;
import java.util.List;
import java.util.Objects;

/**
 * Straight grandstand module: one oriented rectangular footprint of {@code length × depth}.
 *
 * <p>The centre is in world coordinates, {@code headingDegrees} is the direction of the length
 * axis using the game convention (clockwise from +Y), and {@code progress}/{@code lateralOffset}
 * keep the track placement traceable without making this model depend on the track. The footprint,
 * bounds and thickness are cached once; the solver and renderer read the same values.
 */
public final class StraightGrandstand implements Grandstand {

    private static final float MAX_DIMENSION = 20_000f;

    private final String id;
    private final ObstacleMaterial material;
    private final float progress;
    private final float lateralOffset;
    private final float centerX;
    private final float centerY;
    private final float headingDegrees;
    private final float length;
    private final float depth;
    private final int rows;
    private final int aisles;
    private final float clearanceFromKerb;
    private final List<ConvexPolygon> pieces;
    private final Aabb bounds;

    public StraightGrandstand(String id, ObstacleMaterial material, float progress,
            float lateralOffset, float centerX, float centerY, float headingDegrees, float length,
            float depth, int rows, int aisles, float clearanceFromKerb) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Grandstand requires a non-blank id");
        }
        this.id = id;
        this.material = Objects.requireNonNull(material, "material");
        requireFinite(progress, "progress");
        requireFinite(lateralOffset, "lateralOffset");
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(headingDegrees, "headingDegrees");
        requireFinite(clearanceFromKerb, "clearanceFromKerb");
        if (!Float.isFinite(length) || length <= 0f || length > MAX_DIMENSION) {
            throw new IllegalArgumentException("length must be finite and positive");
        }
        if (!Float.isFinite(depth) || depth <= 0f || depth > MAX_DIMENSION) {
            throw new IllegalArgumentException("depth must be finite and positive");
        }
        if (rows < 2) {
            throw new IllegalArgumentException("A grandstand needs at least two stepped rows");
        }
        if (aisles < 1) {
            throw new IllegalArgumentException("A grandstand needs at least one aisle");
        }
        if (clearanceFromKerb < 0f) {
            throw new IllegalArgumentException("clearanceFromKerb must be non-negative");
        }
        this.progress = progress;
        this.lateralOffset = lateralOffset;
        this.centerX = centerX;
        this.centerY = centerY;
        this.headingDegrees = headingDegrees;
        this.length = length;
        this.depth = depth;
        this.rows = rows;
        this.aisles = aisles;
        this.clearanceFromKerb = clearanceFromKerb;
        ConvexPolygon footprint = StaticObstacle.rectanglePiece(centerX, centerY, headingDegrees,
                length, depth);
        this.pieces = List.of(footprint);
        this.bounds = footprint.bounds();
    }

    @Override public String id() { return id; }
    @Override public ObstacleMaterial material() { return material; }
    @Override public List<ConvexPolygon> pieces() { return pieces; }
    @Override public Aabb bounds() { return bounds; }
    @Override public GrandstandKind kind() { return GrandstandKind.STRAIGHT; }
    @Override public int rows() { return rows; }
    @Override public int aisles() { return aisles; }
    @Override public float depth() { return depth; }
    @Override public float clearanceFromKerb() { return clearanceFromKerb; }
    @Override public float minimumThickness() { return Math.min(length, depth); }

    public float progress() { return progress; }
    public float lateralOffset() { return lateralOffset; }
    public float centerX() { return centerX; }
    public float centerY() { return centerY; }
    public float headingDegrees() { return headingDegrees; }
    public float length() { return length; }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
