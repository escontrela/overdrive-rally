package com.davidpe.overdriverally.infrastructure.gdx.scenery;

/**
 * One cached kerb ("piano") loop on one side of the Practice Track.
 *
 * <p>The strip runs along the whole closed centerline, offset outside the asphalt edge, and is
 * split into {@link #blocks()} equal arc-length blocks so the last block closes the loop exactly.
 * Adjacent blocks share boundary vertices; colors alternate red/white per block (see {@link
 * PracticeTrackGeometry}).
 *
 * @param side 0 = left of the driving direction, 1 = right (infield side of the clockwise loop)
 * @param blocks integer block count {@code N >= 1}
 * @param width kerb band width (asphalt edge to outer kerb edge)
 * @param mesh cached triangle mesh for all blocks of this strip
 */
public record KerbStrip(int side, int blocks, float width, TrackMesh mesh) {

    public KerbStrip {
        if (side != 0 && side != 1) {
            throw new IllegalArgumentException("side must be 0 (left) or 1 (right)");
        }
        if (blocks < 1) {
            throw new IllegalArgumentException("blocks must be >= 1");
        }
        if (!(width > 0f) || !Float.isFinite(width)) {
            throw new IllegalArgumentException("width must be positive finite");
        }
        if (mesh == null) {
            throw new IllegalArgumentException("mesh is required");
        }
    }
}
