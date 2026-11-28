package com.davidpe.overdriverally.infrastructure.gdx.scenery;

/**
 * One cached kerb ("piano") band on one edge of one semicircle.
 *
 * <p>A kerb strip wraps exactly one semicircular edge. It spans the radial range
 * {@code [innerRadius, outerRadius]} outside the asphalt (kerbs never invade
 * {@code track.innerRadius()..track.outerRadius()}), runs tangentially from {@link #startAngle()}
 * to {@link #endAngle()} (a 180&deg; arc, {@code endAngle - startAngle == PI}), and is split into
 * {@link #blocks()} equal angular blocks of {@code PI / blocks} ({@code deltaAngle}) so the last
 * block closes the arc exactly. Adjacent blocks share boundary angles; colors alternate
 * red/white per block (see {@link OvalTrackGeometry}). No kerb is added on the straights.
 *
 * @param centerX arc center x
 * @param centerY arc center y
 * @param innerRadius kerb inner (smaller) radius
 * @param outerRadius kerb outer (larger) radius
 * @param startAngle arc start angle in radians
 * @param endAngle arc end angle in radians ({@code startAngle + PI})
 * @param blocks integer block count {@code N >= 1}
 * @param mesh cached triangle mesh for all blocks of this strip
 */
public record KerbStrip(
        float centerX,
        float centerY,
        float innerRadius,
        float outerRadius,
        float startAngle,
        float endAngle,
        int blocks,
        TrackMesh mesh) {

    /** Angular width of each block in radians: {@code PI / blocks}; the last block closes 180&deg;. */
    public float deltaAngle() {
        return (float) Math.PI / blocks;
    }

    /** Kerb band radial width ({@code outerRadius - innerRadius}). */
    public float radialWidth() {
        return outerRadius - innerRadius;
    }
}
