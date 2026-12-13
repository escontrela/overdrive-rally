package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * One of the three original top-down broadleaf tree sprites prepared for OVE-138. The variant is
 * presentation data only: a stable id, the texture path under {@code assets/images/scenery/} and
 * the fraction of the drawn sprite square reached by the visible art.
 *
 * <p>{@code canopyRadiusFraction} is the distance from the sprite centre to the farthest visible
 * corner of the alpha silhouette (canopy plus its baked soft shadow, measured at alpha &gt; 10),
 * divided by the 512 px sprite size. Any rotation of the sprite therefore stays inside a disc of
 * that radius around the placement centre; {@link TreePlacement#exclusionRadius()} adds the
 * safety margin on top of it. The fractions are covered by a resource test that re-measures the
 * committed PNGs, so art and geometry cannot silently drift apart.
 */
public enum TreeVariant {

    OLIVE("tree-broadleaf-olive-v1",
            "assets/images/scenery/tree-broadleaf-olive-v1.png", 0.582f),
    FOREST("tree-broadleaf-forest-v1",
            "assets/images/scenery/tree-broadleaf-forest-v1.png", 0.461f),
    SAGE("tree-broadleaf-sage-v1",
            "assets/images/scenery/tree-broadleaf-sage-v1.png", 0.423f);

    private final String id;
    private final String texturePath;
    private final float canopyRadiusFraction;

    TreeVariant(String id, String texturePath, float canopyRadiusFraction) {
        this.id = Objects.requireNonNull(id, "id");
        this.texturePath = Objects.requireNonNull(texturePath, "texturePath");
        if (!Float.isFinite(canopyRadiusFraction) || canopyRadiusFraction <= 0f) {
            throw new IllegalArgumentException("canopy radius fraction must be positive finite");
        }
        this.canopyRadiusFraction = canopyRadiusFraction;
    }

    /** Stable variant id, equal to the file base name of the prepared PNG. */
    public String id() {
        return id;
    }

    /** Internal texture path loaded once by the tree renderer. */
    public String texturePath() {
        return texturePath;
    }

    /** Visible-art radius from the sprite centre, as a fraction of the drawn sprite square. */
    public float canopyRadiusFraction() {
        return canopyRadiusFraction;
    }
}
