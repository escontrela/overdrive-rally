package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.OvalTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure, GL-free construction of cached track triangle meshes. All coordinates are derived from
 * the authoritative domain geometry ({@link OvalTrack} / {@link FinishLine}); nothing is
 * duplicated. No LibGDX GL types are touched, so every method is unit-testable without a GL
 * context. Geometry is built once by {@link OvalTerrainRenderer} at construction, never per frame.
 *
 * <h2>Kerbs ("pianos")</h2>
 * On each semicircle, on both edges, a kerb band of radial width {@code kerbWidth} sits
 * <em>outside</em> the usable asphalt: inner edge {@code [innerRadius - kerbWidth, innerRadius]},
 * outer edge {@code [outerRadius, outerRadius + kerbWidth]}. Kerb never invades
 * {@code innerRadius..outerRadius}. Each 180&deg; arc is split into {@code N} integer blocks with
 * {@code N = max(1, round(PI * r / blockSize))} where {@code r} is the representative track edge
 * radius ({@code innerRadius} for inner kerbs, {@code outerRadius} for outer kerbs), so block
 * size is ~{@code blockSize}; {@code deltaAngle = PI / N} closes each arc exactly. Adjacent blocks
 * share boundary angles (no gaps); block colors alternate red/white. Kerb ends are tangent to the
 * curve ends; no kerb is added on the straights. Both semicircles have identical structure (same
 * radius), so a kerb on the top arc has the same {@code N} as the matching kerb on the bottom arc.
 *
 * <h2>Finish line ("meta")</h2>
 * A checkered rectangle centered on {@link FinishLine#center()}, spanning the full
 * {@link FinishLine#length()} across the line, {@code depth} deep along the crossing direction,
 * with {@code columns} cells across and {@code rows} cells deep (Stage 1 renderer values:
 * 10 &times; 2 cells of 16 &times; 8 = 20 cells over 160 &times; 16, centered e.g. y = -8..8).
 * Colors alternate per cell. The visual depth is renderer-owned; domain geometry is not changed.
 */
final class OvalTrackGeometry {

    private OvalTrackGeometry() {
    }

    /** Packed float color for red kerb blocks. */
    static final float KERB_RED_PACKED = com.badlogic.gdx.graphics.Color.toFloatBits(0.86f, 0.10f, 0.12f, 1f);
    /** Packed float color for white kerb blocks. */
    static final float KERB_WHITE_PACKED = com.badlogic.gdx.graphics.Color.toFloatBits(0.95f, 0.95f, 0.95f, 1f);
    /** Packed float color for dark finish cells. */
    static final float FINISH_DARK_PACKED = com.badlogic.gdx.graphics.Color.toFloatBits(0.05f, 0.05f, 0.06f, 1f);
    /** Packed float color for light finish cells. */
    static final float FINISH_LIGHT_PACKED = com.badlogic.gdx.graphics.Color.toFloatBits(0.96f, 0.96f, 0.96f, 1f);

    // ------------------------------------------------------------------ asphalt

    /**
     * Cached asphalt band around the full oval: two semicircles joined by straights, closed.
     * Inner radius {@code track.innerRadius()}, outer {@code track.outerRadius()}, semicircle
     * centers {@code (0, +-straightLength/2)}, {@code arcSegments} segments per semicircle.
     * World-space UVs {@code (x / tileSize, -y / tileSize)} are continuous across segment
     * boundaries, the straights, and the closure. Constant {@code packedColor} for all vertices.
     */
    static TrackMesh asphaltMesh(OvalTrack track, int arcSegments, float tileSize, float packedColor) {
        if (arcSegments < 1) {
            throw new IllegalArgumentException("arcSegments must be >= 1");
        }
        int samples = 2 * (arcSegments + 1);
        float[] vertices = new float[samples * 2 * TrackMesh.FLOATS_PER_VERTEX];
        short[] triangles = new short[samples * 6];
        float innerRadius = track.innerRadius();
        float outerRadius = track.outerRadius();
        float halfStraight = track.straightHalfLength();
        for (int i = 0; i < samples; i++) {
            boolean top = i <= arcSegments;
            int step = top ? i : i - arcSegments - 1;
            double angle = Math.PI * step / arcSegments + (top ? 0 : Math.PI);
            float centerY = (top ? 1f : -1f) * halfStraight;
            for (int side = 0; side < 2; side++) {
                float radius = (side == 0) ? innerRadius : outerRadius;
                float x = radius * (float) Math.cos(angle);
                float y = centerY + radius * (float) Math.sin(angle);
                int offset = (i * 2 + side) * TrackMesh.FLOATS_PER_VERTEX;
                vertices[offset] = x;
                vertices[offset + 1] = y;
                vertices[offset + 2] = packedColor;
                vertices[offset + 3] = x / tileSize;
                vertices[offset + 4] = -y / tileSize;
            }
            int a = i * 2;
            int b = ((i + 1) % samples) * 2;
            int index = i * 6;
            triangles[index] = (short) a;
            triangles[index + 1] = (short) b;
            triangles[index + 2] = (short) (a + 1);
            triangles[index + 3] = (short) (a + 1);
            triangles[index + 4] = (short) b;
            triangles[index + 5] = (short) (b + 1);
        }
        return new TrackMesh(vertices, triangles);
    }

    // ------------------------------------------------------------------ kerbs

    /**
     * Build the four kerb strips (inner + outer edge, top + bottom semicircle) for {@code track}.
     * Order: top-inner, top-outer, bottom-inner, bottom-outer.
     */
    static List<KerbStrip> kerbStrips(OvalTrack track, float kerbWidth, float blockSize) {
        if (!(kerbWidth > 0f) || !Float.isFinite(kerbWidth)) {
            throw new IllegalArgumentException("kerbWidth must be positive finite");
        }
        if (!(blockSize > 0f) || !Float.isFinite(blockSize)) {
            throw new IllegalArgumentException("blockSize must be positive finite");
        }
        float innerRadius = track.innerRadius();
        float outerRadius = track.outerRadius();
        float halfStraight = track.straightHalfLength();
        List<KerbStrip> strips = new ArrayList<>(4);
        // top semicircle, angles [0, PI], center (0, +halfStraight)
        addKerbPair(strips, 0f, halfStraight, innerRadius, outerRadius, kerbWidth, blockSize, 0f, (float) Math.PI);
        // bottom semicircle, angles [PI, 2*PI], center (0, -halfStraight)
        addKerbPair(strips, 0f, -halfStraight, innerRadius, outerRadius, kerbWidth, blockSize,
                (float) Math.PI, (float) (2 * Math.PI));
        return strips;
    }

    private static void addKerbPair(List<KerbStrip> strips, float centerX, float centerY,
            float innerRadius, float outerRadius, float kerbWidth, float blockSize,
            float startAngle, float endAngle) {
        // inner edge kerb sits just inside the asphalt inner edge; never invades innerRadius..outerRadius
        strips.add(buildKerbStrip(centerX, centerY,
                innerRadius - kerbWidth, innerRadius, innerRadius, blockSize, startAngle, endAngle));
        // outer edge kerb sits just outside the asphalt outer edge
        strips.add(buildKerbStrip(centerX, centerY,
                outerRadius, outerRadius + kerbWidth, outerRadius, blockSize, startAngle, endAngle));
    }

    private static KerbStrip buildKerbStrip(float centerX, float centerY,
            float kerbInner, float kerbOuter, float edgeRadius, float blockSize,
            float startAngle, float endAngle) {
        int blocks = Math.max(1, (int) Math.round((Math.PI * edgeRadius) / blockSize));
        float deltaAngle = (endAngle - startAngle) / blocks; // == PI / blocks
        float[] vertices = new float[blocks * 4 * TrackMesh.FLOATS_PER_VERTEX];
        short[] triangles = new short[blocks * 6];
        for (int k = 0; k < blocks; k++) {
            double theta0 = startAngle + k * deltaAngle;
            double theta1 = startAngle + (k + 1) * deltaAngle;
            float packedColor = (k % 2 == 0) ? KERB_RED_PACKED : KERB_WHITE_PACKED;
            // a = inner @ theta0, a+1 = outer @ theta0, b = inner @ theta1, b+1 = outer @ theta1
            int a = k * 4;
            int b = a + 2;
            putVertex(vertices, a, centerX + kerbInner * (float) Math.cos(theta0),
                    centerY + kerbInner * (float) Math.sin(theta0), packedColor);
            putVertex(vertices, a + 1, centerX + kerbOuter * (float) Math.cos(theta0),
                    centerY + kerbOuter * (float) Math.sin(theta0), packedColor);
            putVertex(vertices, b, centerX + kerbInner * (float) Math.cos(theta1),
                    centerY + kerbInner * (float) Math.sin(theta1), packedColor);
            putVertex(vertices, b + 1, centerX + kerbOuter * (float) Math.cos(theta1),
                    centerY + kerbOuter * (float) Math.sin(theta1), packedColor);
            int index = k * 6;
            triangles[index] = (short) a;
            triangles[index + 1] = (short) b;
            triangles[index + 2] = (short) (a + 1);
            triangles[index + 3] = (short) (a + 1);
            triangles[index + 4] = (short) b;
            triangles[index + 5] = (short) (b + 1);
        }
        return new KerbStrip(centerX, centerY, kerbInner, kerbOuter, startAngle, endAngle, blocks,
                new TrackMesh(vertices, triangles));
    }

    private static void putVertex(float[] vertices, int vertexIndex, float x, float y, float packedColor) {
        int offset = vertexIndex * TrackMesh.FLOATS_PER_VERTEX;
        vertices[offset] = x;
        vertices[offset + 1] = y;
        vertices[offset + 2] = packedColor;
        vertices[offset + 3] = 0f; // solid texture UV
        vertices[offset + 4] = 0f;
    }

    // ------------------------------------------------------------------ finish line

    /**
     * Cached checkered finish-line rectangle. Centered on {@code line.center()}; {@code columns}
     * cells across the line direction, {@code rows} cells across {@code depth} along the crossing
     * direction; total across = {@code line.length()}, total depth = {@code depth}. Cell colors
     * alternate dark/light ({@code (col + row) % 2}). No coordinates are kept independently of
     * {@code line}; no holes, no overlap.
     */
    static TrackMesh finishMesh(FinishLine line, float depth, int columns, int rows) {
        if (!(depth > 0f) || !Float.isFinite(depth)) {
            throw new IllegalArgumentException("depth must be positive finite");
        }
        if (columns < 1 || rows < 1) {
            throw new IllegalArgumentException("columns and rows must be >= 1");
        }
        TrackPoint start = line.start();
        TrackPoint end = line.end();
        float length = line.length();
        float acrossX = (end.x() - start.x()) / length;
        float acrossY = (end.y() - start.y()) / length;
        // perpendicular to the line direction; pick sign toward the crossing direction
        float perpX = -acrossY;
        float perpY = acrossX;
        TrackPoint crossing = line.crossingDirection();
        if (perpX * crossing.x() + perpY * crossing.y() < 0f) {
            perpX = -perpX;
            perpY = -perpY;
        }
        TrackPoint center = line.center();
        float halfWidth = length / 2f;
        float halfDepth = depth / 2f;
        float cellAcross = length / columns;
        float cellDepth = depth / rows;

        float[] vertices = new float[columns * rows * 4 * TrackMesh.FLOATS_PER_VERTEX];
        short[] triangles = new short[columns * rows * 6];
        int vertexBase = 0;
        int triangleBase = 0;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < columns; col++) {
                float minA = -halfWidth + col * cellAcross;
                float maxA = minA + cellAcross;
                float minD = -halfDepth + row * cellDepth;
                float maxD = minD + cellDepth;
                float packedColor = ((col + row) % 2 == 0) ? FINISH_DARK_PACKED : FINISH_LIGHT_PACKED;
                // corners: 0=minA/minD, 1=maxA/minD, 2=maxA/maxD, 3=minA/maxD
                putVertex(vertices, vertexBase, center.x() + acrossX * minA + perpX * minD,
                        center.y() + acrossY * minA + perpY * minD, packedColor);
                putVertex(vertices, vertexBase + 1, center.x() + acrossX * maxA + perpX * minD,
                        center.y() + acrossY * maxA + perpY * minD, packedColor);
                putVertex(vertices, vertexBase + 2, center.x() + acrossX * maxA + perpX * maxD,
                        center.y() + acrossY * maxA + perpY * maxD, packedColor);
                putVertex(vertices, vertexBase + 3, center.x() + acrossX * minA + perpX * maxD,
                        center.y() + acrossY * minA + perpY * maxD, packedColor);
                int a = vertexBase;
                triangles[triangleBase] = (short) a;
                triangles[triangleBase + 1] = (short) (a + 3);
                triangles[triangleBase + 2] = (short) (a + 1);
                triangles[triangleBase + 3] = (short) (a + 1);
                triangles[triangleBase + 4] = (short) (a + 3);
                triangles[triangleBase + 5] = (short) (a + 2);
                vertexBase += 4;
                triangleBase += 6;
            }
        }
        return new TrackMesh(vertices, triangles);
    }
}
