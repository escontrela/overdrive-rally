package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.ObstacleMaterial;
import com.davidpe.overdriverally.domain.collision.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Curved grandstand module: an annular sector between {@code innerRadius} and {@code outerRadius}
 * around a world centre, from {@code startDegrees} through {@code sweepDegrees}.
 *
 * <p>The sector is subdivided into small convex annular pieces that share their radial edges, so
 * there are no gaps and the hollow interior is never filled. Piece size is limited to
 * {@value #MAX_PIECE_SWEEP_DEGREES} degrees, keeping the chord approximation around one world unit
 * compared with the ~34-unit car width. Angles are degrees counter-clockwise from world +X. Pieces,
 * bounds and thickness are cached once.
 */
public final class CurvedGrandstand implements Grandstand {

    /**
     * Maximum angular span of one convex collision piece. At the configured inner radii (about
     * 1 140–1 175) a 5° piece has a chord error near 1.1 units, far below the ~34-unit car width.
     */
    public static final float MAX_PIECE_SWEEP_DEGREES = 5f;

    private final String id;
    private final ObstacleMaterial material;
    private final float progress;
    private final float centerX;
    private final float centerY;
    private final float innerRadius;
    private final float outerRadius;
    private final float startDegrees;
    private final float sweepDegrees;
    private final int rows;
    private final int aisles;
    private final float clearanceFromKerb;
    private final List<ConvexPolygon> pieces;
    private final Aabb bounds;
    private final float minimumThickness;

    public CurvedGrandstand(String id, ObstacleMaterial material, float progress, float centerX,
            float centerY, float innerRadius, float outerRadius, float startDegrees,
            float sweepDegrees, int rows, int aisles, float clearanceFromKerb) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Grandstand requires a non-blank id");
        }
        this.id = id;
        this.material = Objects.requireNonNull(material, "material");
        requireFinite(progress, "progress");
        requireFinite(centerX, "centerX");
        requireFinite(centerY, "centerY");
        requireFinite(startDegrees, "startDegrees");
        requireFinite(sweepDegrees, "sweepDegrees");
        requireFinite(clearanceFromKerb, "clearanceFromKerb");
        if (!Float.isFinite(innerRadius) || innerRadius <= 0f) {
            throw new IllegalArgumentException("innerRadius must be finite and positive");
        }
        if (!Float.isFinite(outerRadius) || outerRadius <= innerRadius) {
            throw new IllegalArgumentException("outerRadius must be finite and greater than innerRadius");
        }
        if (Math.abs(sweepDegrees) < 1f || Math.abs(sweepDegrees) > 359f) {
            throw new IllegalArgumentException("sweepDegrees must be in [-359, -1] or [1, 359]");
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
        this.centerX = centerX;
        this.centerY = centerY;
        this.innerRadius = innerRadius;
        this.outerRadius = outerRadius;
        this.startDegrees = startDegrees;
        this.sweepDegrees = sweepDegrees;
        this.rows = rows;
        this.aisles = aisles;
        this.clearanceFromKerb = clearanceFromKerb;
        this.pieces = buildPieces();
        Aabb combined = pieces.get(0).bounds();
        for (int i = 1; i < pieces.size(); i++) {
            combined = combined.union(pieces.get(i).bounds());
        }
        this.bounds = combined;
        this.minimumThickness = Math.min(depth(),
                (float) Math.toRadians(Math.abs(sweepDegrees)) * innerRadius);
    }

    @Override public String id() { return id; }
    @Override public ObstacleMaterial material() { return material; }
    @Override public List<ConvexPolygon> pieces() { return pieces; }
    @Override public Aabb bounds() { return bounds; }
    @Override public GrandstandKind kind() { return GrandstandKind.CURVED; }
    @Override public int rows() { return rows; }
    @Override public int aisles() { return aisles; }
    @Override public float depth() { return outerRadius - innerRadius; }
    @Override public float clearanceFromKerb() { return clearanceFromKerb; }
    @Override public float minimumThickness() { return minimumThickness; }

    public float progress() { return progress; }
    public float centerX() { return centerX; }
    public float centerY() { return centerY; }
    public float innerRadius() { return innerRadius; }
    public float outerRadius() { return outerRadius; }
    public float startDegrees() { return startDegrees; }
    public float sweepDegrees() { return sweepDegrees; }

    private List<ConvexPolygon> buildPieces() {
        int count = Math.max(1, (int) Math.ceil(Math.abs(sweepDegrees) / MAX_PIECE_SWEEP_DEGREES));
        List<ConvexPolygon> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            float a0 = startDegrees + sweepDegrees * i / count;
            float a1 = startDegrees + sweepDegrees * (i + 1) / count;
            result.add(new ConvexPolygon(List.of(
                    polar(innerRadius, a0), polar(outerRadius, a0),
                    polar(outerRadius, a1), polar(innerRadius, a1))));
        }
        return List.copyOf(result);
    }

    private Vec2 polar(float radius, float degrees) {
        double radians = Math.toRadians(degrees);
        return new Vec2(centerX + radius * (float) Math.cos(radians),
                centerY + radius * (float) Math.sin(radians));
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}
