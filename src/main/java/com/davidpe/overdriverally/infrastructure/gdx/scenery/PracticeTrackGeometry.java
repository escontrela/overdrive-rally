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
 * <h2>Kerbs ("pianos") and straight edge lines</h2>
 * Two closed ribbons of width {@code kerbWidth} immediately outside the asphalt edges (left and
 * right of travel) are built from the same radial block boundaries. The loop is classified into
 * straight and curve runs from a smoothed heading change over a fixed arc-length window; short
 * runs are removed deterministically so there are no isolated segments. Curve blocks use the full
 * kerb width and alternate red/white; straight blocks use a thinner white edge line. Shared block
 * boundaries reuse the same outer offset, so widths taper over one block at a transition without
 * gaps or overlaps. The last block closes the loop exactly, including the finish-line seam.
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

    /** Arc-length window used to smooth the straight/curve classification. */
    static final float CURVE_WINDOW_LENGTH = 200f;
    /** Heading change over {@link #CURVE_WINDOW_LENGTH} that starts a curve. */
    static final float CURVE_THRESHOLD_DEGREES = 3f;
    /** Minimum curve run; shorter islands are merged into the surrounding straight. */
    static final int MIN_CURVE_BLOCKS = 4;
    /** Minimum straight run; shorter gaps are merged into the surrounding curve. */
    static final int MIN_STRAIGHT_BLOCKS = 4;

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
     * Builds the two edge ribbons (left and right of travel) for {@code track}. Side 0 is left of
     * the driving direction, side 1 is right (the infield side of the clockwise loop).
     *
     * <p>The block count follows the edge distance of the full curve band: it is
     * {@code max(1, round(midBandLength / blockSize))} where {@code midBandLength} is the arc
     * length along the middle of the maximum-width kerb band. Block boundaries are radial
     * (perpendicular to the centerline) and equally spaced in centerline progress, so the last
     * block closes the loop exactly and adjacent blocks share their boundary vertices (no gaps).
     *
     * <p>Curve blocks use {@code kerbWidth} and alternate red/white. Straight blocks use the
     * thinner {@code straightWidth} and are white. A boundary is full-width only when both
     * adjacent blocks are curves, so the first/last block of a curve run tapers over one block
     * and the adjacent straight line stays thin. The boundary width is computed once and shared
     * by both neighboring blocks, eliminating gaps and overlaps at every transition and at the
     * finish seam.
     */
    static List<KerbStrip> kerbStrips(PracticeTrack track, float kerbWidth, float straightWidth,
            float blockSize) {
        if (!(kerbWidth > 0f) || !Float.isFinite(kerbWidth)) {
            throw new IllegalArgumentException("kerbWidth must be positive finite");
        }
        if (!(straightWidth > 0f) || !Float.isFinite(straightWidth)
                || straightWidth >= kerbWidth) {
            throw new IllegalArgumentException("straightWidth must be positive and thinner than kerbWidth");
        }
        if (!(blockSize > 0f) || !Float.isFinite(blockSize)) {
            throw new IllegalArgumentException("blockSize must be positive finite");
        }
        float length = track.centerlineLength();
        float midBandLength = bandLength(track, track.halfWidth() + kerbWidth / 2f);
        int blocks = Math.max(1, Math.round(midBandLength / blockSize));
        float blockLength = length / blocks;
        boolean[] curveBlocks = curveBlocks(track, blocks);
        List<KerbStrip> strips = new ArrayList<>(2);
        float halfWidth = track.halfWidth();
        for (int side = 0; side < 2; side++) {
            float[] vertices = new float[blocks * 4 * TrackMesh.FLOATS_PER_VERTEX];
            short[] triangles = new short[blocks * 6];
            for (int k = 0; k < blocks; k++) {
                float s0 = k * blockLength;
                float s1 = (k + 1) * blockLength; // last block ends exactly at length()
                boolean curved = curveBlocks[k];
                float packedColor = curved
                        ? (k % 2 == 0 ? KERB_RED_PACKED : KERB_WHITE_PACKED)
                        : KERB_WHITE_PACKED;
                float startWidth = kerbWidthAtBoundary(curveBlocks, k, kerbWidth, straightWidth);
                float endWidth = kerbWidthAtBoundary(curveBlocks, k + 1, kerbWidth, straightWidth);
                float asphaltStart = side == 0 ? halfWidth : -halfWidth;
                float outerStart = side == 0 ? halfWidth + startWidth : -(halfWidth + startWidth);
                float outerEnd = side == 0 ? halfWidth + endWidth : -(halfWidth + endWidth);
                // Keep the same winding as the asphalt ring: side 1 stores its outer edge first.
                if (side == 0) {
                    putEdgeVertex(track, vertices, k * 4, s0, asphaltStart, packedColor);
                    putEdgeVertex(track, vertices, k * 4 + 1, s0, outerStart, packedColor);
                    putEdgeVertex(track, vertices, k * 4 + 2, s1, asphaltStart, packedColor);
                    putEdgeVertex(track, vertices, k * 4 + 3, s1, outerEnd, packedColor);
                } else {
                    putEdgeVertex(track, vertices, k * 4, s0, outerStart, packedColor);
                    putEdgeVertex(track, vertices, k * 4 + 1, s0, asphaltStart, packedColor);
                    putEdgeVertex(track, vertices, k * 4 + 2, s1, outerEnd, packedColor);
                    putEdgeVertex(track, vertices, k * 4 + 3, s1, asphaltStart, packedColor);
                }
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

    /**
     * Deterministic circular straight/curve classification for the block midpoints. The signed
     * turn is the shortest heading change between the tangents half a window before and after the
     * block; absolute turns above the threshold are curves. Short runs are flipped until stable so
     * there are no isolated straights/curves or jitter, including across progress zero.
     */
    static boolean[] curveBlocks(PracticeTrack track, int blocks) {
        if (blocks < 1) {
            throw new IllegalArgumentException("blocks must be >= 1");
        }
        float length = track.centerlineLength();
        boolean[] curve = new boolean[blocks];
        float halfWindow = CURVE_WINDOW_LENGTH / 2f;
        for (int k = 0; k < blocks; k++) {
            float progress = length * (k + 0.5f) / blocks;
            float before = headingDegrees(track, progress - halfWindow);
            float after = headingDegrees(track, progress + halfWindow);
            curve[k] = Math.abs(shortestArc(after - before)) > CURVE_THRESHOLD_DEGREES;
        }
        for (int pass = 0; pass < 4; pass++) {
            boolean changed = flipShortRuns(curve, true, MIN_CURVE_BLOCKS);
            changed |= flipShortRuns(curve, false, MIN_STRAIGHT_BLOCKS);
            if (!changed) {
                break;
            }
        }
        return curve;
    }

    private static float kerbWidthAtBoundary(boolean[] curve, int boundary, float kerbWidth,
            float straightWidth) {
        int blocks = curve.length;
        boolean full = curve[Math.floorMod(boundary - 1, blocks)] && curve[Math.floorMod(boundary, blocks)];
        return full ? kerbWidth : straightWidth;
    }

    /** Flips every circular run of {@code target} shorter than {@code minLength}. */
    private static boolean flipShortRuns(boolean[] flags, boolean target, int minLength) {
        int n = flags.length;
        int start = -1;
        for (int i = 0; i < n; i++) {
            if (flags[i] != flags[Math.floorMod(i - 1, n)]) {
                start = i;
                break;
            }
        }
        if (start < 0) {
            return false;
        }
        boolean changed = false;
        int i = start;
        int remaining = n;
        while (remaining > 0) {
            boolean value = flags[i];
            int runLength = 1;
            while (runLength < remaining && flags[Math.floorMod(i + runLength, n)] == value) {
                runLength++;
            }
            if (value == target && runLength < minLength) {
                for (int j = 0; j < runLength; j++) {
                    flags[Math.floorMod(i + j, n)] = !target;
                }
                changed = true;
            }
            i = Math.floorMod(i + runLength, n);
            remaining -= runLength;
        }
        return changed;
    }

    private static float headingDegrees(PracticeTrack track, float progress) {
        TrackPoint tangent = track.tangentAt(progress);
        return (float) Math.toDegrees(Math.atan2(tangent.x(), tangent.y()));
    }

    private static float shortestArc(float degrees) {
        float value = degrees % 360f;
        if (value > 180f) value -= 360f;
        if (value <= -180f) value += 360f;
        return value;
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
