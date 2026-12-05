package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.FinishLine;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure, GL-free construction of cached track triangle meshes. All coordinates are derived from
 * the authoritative domain geometry ({@link PracticeTrack} / {@link FinishLine}); nothing is
 * duplicated. No LibGDX GL types are touched, so every method is unit-testable without a GL
 * context. Geometry is built once by {@link PracticeTrackTerrainRenderer} at construction, never
 * per frame.
 *
 * <h2>Asphalt</h2>
 * The asphalt band follows the ordered centerline samples: at each of {@code segments} equally
 * spaced arc-length positions the left and right edges are {@code centerline ± halfWidth} along
 * the local normal, closed into a ring. World-space UVs stay continuous along the whole loop.
 *
 * <h2>Kerbs ("pianos")</h2>
 * Two closed bands of width {@code kerbWidth} immediately outside the asphalt edges (left and
 * right of travel). The block count is {@code max(1, round(midBandLength / blockSize))}, where
 * {@code midBandLength} is the arc length along the middle of the band. Block boundaries are
 * radial (perpendicular to the centerline) and equally spaced in centerline progress, so the last
 * block closes the loop exactly and adjacent blocks share their boundary vertices. Curvature
 * makes the local pitch vary along the loop (shorter on the inside of tight turns, longer on the
 * outside); colors alternate red/white.
 *
 * <h2>Finish line ("meta")</h2>
 * A checkered rectangle centered on {@link FinishLine#center()}, spanning the full
 * {@link FinishLine#length()} across the line, {@code depth} deep along the crossing direction,
 * with {@code columns} cells across and {@code rows} cells deep. The visual depth is
 * renderer-owned; domain geometry is not changed.
 */
final class PracticeTrackGeometry {

    private PracticeTrackGeometry() {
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
     * Cached closed asphalt band around the full centerline. World-space UVs
     * {@code (x / tileSize, -y / tileSize)} are continuous along the loop and at the closure.
     */
    static TrackMesh asphaltMesh(PracticeTrack track, int segments, float tileSize, float packedColor) {
        if (segments < 3) {
            throw new IllegalArgumentException("segments must be >= 3");
        }
        if (!(tileSize > 0f) || !Float.isFinite(tileSize)) {
            throw new IllegalArgumentException("tileSize must be positive finite");
        }
        float length = track.centerlineLength();
        float halfWidth = track.halfWidth();
        float[] vertices = new float[segments * 2 * TrackMesh.FLOATS_PER_VERTEX];
        short[] triangles = new short[segments * 6];
        for (int i = 0; i < segments; i++) {
            float s = length * i / segments;
            TrackPoint point = track.pointAt(s);
            TrackPoint tangent = track.tangentAt(s);
            float normalX = -tangent.y();
            float normalY = tangent.x();
            for (int side = 0; side < 2; side++) {
                float sign = side == 0 ? 1f : -1f;
                float x = point.x() + sign * normalX * halfWidth;
                float y = point.y() + sign * normalY * halfWidth;
                putVertex(vertices, i * 2 + side, x, y, packedColor, x / tileSize, -y / tileSize);
            }
            int a = i * 2;
            int b = ((i + 1) % segments) * 2;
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
     * Builds the two kerb loops (left and right of travel) for {@code track}. Side 0 is left of
     * the driving direction, side 1 is right (the infield side of the clockwise loop).
     *
     * <p>The block count follows the edge distance of the band being striped: it is
     * {@code max(1, round(midBandLength / blockSize))} where {@code midBandLength} is the arc
     * length along the middle of the kerb band. Block boundaries are radial (perpendicular to the
     * centerline) and equally spaced in centerline progress, so the last block closes the loop
     * exactly and adjacent blocks share their boundary vertices (no gaps).
     */
    static List<KerbStrip> kerbStrips(PracticeTrack track, float kerbWidth, float blockSize) {
        if (!(kerbWidth > 0f) || !Float.isFinite(kerbWidth)) {
            throw new IllegalArgumentException("kerbWidth must be positive finite");
        }
        if (!(blockSize > 0f) || !Float.isFinite(blockSize)) {
            throw new IllegalArgumentException("blockSize must be positive finite");
        }
        float length = track.centerlineLength();
        float midBandLength = bandLength(track, track.halfWidth() + kerbWidth / 2f);
        int blocks = Math.max(1, Math.round(midBandLength / blockSize));
        float blockLength = length / blocks;
        List<KerbStrip> strips = new ArrayList<>(2);
        for (int side = 0; side < 2; side++) {
            float halfWidth = track.halfWidth();
            float inner = side == 0 ? halfWidth : -(halfWidth + kerbWidth);
            float outer = side == 0 ? halfWidth + kerbWidth : -halfWidth;
            float[] vertices = new float[blocks * 4 * TrackMesh.FLOATS_PER_VERTEX];
            short[] triangles = new short[blocks * 6];
            for (int k = 0; k < blocks; k++) {
                float s0 = k * blockLength;
                float s1 = (k + 1) * blockLength; // last block ends exactly at length()
                float packedColor = (k % 2 == 0) ? KERB_RED_PACKED : KERB_WHITE_PACKED;
                putEdgeVertex(track, vertices, k * 4, s0, inner, packedColor);
                putEdgeVertex(track, vertices, k * 4 + 1, s0, outer, packedColor);
                putEdgeVertex(track, vertices, k * 4 + 2, s1, inner, packedColor);
                putEdgeVertex(track, vertices, k * 4 + 3, s1, outer, packedColor);
                int a = k * 4;
                int b = a + 2;
                int index = k * 6;
                triangles[index] = (short) a;
                triangles[index + 1] = (short) b;
                triangles[index + 2] = (short) (a + 1);
                triangles[index + 3] = (short) (a + 1);
                triangles[index + 4] = (short) b;
                triangles[index + 5] = (short) (b + 1);
            }
            strips.add(new KerbStrip(side, blocks, kerbWidth, new TrackMesh(vertices, triangles)));
        }
        return strips;
    }

    private static void putEdgeVertex(PracticeTrack track, float[] vertices, int vertexIndex,
            float progress, float lateralOffset, float packedColor) {
        TrackPoint point = track.pointAt(progress);
        TrackPoint tangent = track.tangentAt(progress);
        float x = point.x() - tangent.y() * lateralOffset;
        float y = point.y() + tangent.x() * lateralOffset;
        putVertex(vertices, vertexIndex, x, y, packedColor, 0f, 0f);
    }

    /** Arc length along a line parallel to the centerline at {@code lateralOffset}. */
    private static float bandLength(PracticeTrack track, float lateralOffset) {
        int steps = 2048;
        float length = track.centerlineLength();
        float total = 0f;
        float previousX = 0f;
        float previousY = 0f;
        for (int i = 0; i <= steps; i++) {
            TrackPoint point = track.pointAt(length * i / steps);
            TrackPoint tangent = track.tangentAt(length * i / steps);
            float x = point.x() - tangent.y() * lateralOffset;
            float y = point.y() + tangent.x() * lateralOffset;
            if (i > 0) {
                total += (float) Math.hypot(x - previousX, y - previousY);
            }
            previousX = x;
            previousY = y;
        }
        return total;
    }

    private static void putVertex(float[] vertices, int vertexIndex, float x, float y,
            float packedColor, float u, float v) {
        int offset = vertexIndex * TrackMesh.FLOATS_PER_VERTEX;
        vertices[offset] = x;
        vertices[offset + 1] = y;
        vertices[offset + 2] = packedColor;
        vertices[offset + 3] = u;
        vertices[offset + 4] = v;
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
                        center.y() + acrossY * minA + perpY * minD, packedColor, 0f, 0f);
                putVertex(vertices, vertexBase + 1, center.x() + acrossX * maxA + perpX * minD,
                        center.y() + acrossY * maxA + perpY * minD, packedColor, 0f, 0f);
                putVertex(vertices, vertexBase + 2, center.x() + acrossX * maxA + perpX * maxD,
                        center.y() + acrossY * maxA + perpY * maxD, packedColor, 0f, 0f);
                putVertex(vertices, vertexBase + 3, center.x() + acrossX * minA + perpX * maxD,
                        center.y() + acrossY * minA + perpY * maxD, packedColor, 0f, 0f);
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
