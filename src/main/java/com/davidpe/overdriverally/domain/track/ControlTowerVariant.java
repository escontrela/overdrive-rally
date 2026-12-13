package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Prepared control-tower sprite variant (OVE-160). Presentation data only: a stable id, the
 * texture path under {@code assets/images/tracks/monza/control-towers/}, the pixel dimensions of
 * the prepared PNG and the measured visible-silhouette fractions used to derive the solid
 * footprint from the drawn sprite rectangle.
 *
 * <p>The single {@link #OVAL_V1} art is the generated elongated oval/ship-shaped tower: grey
 * roof and curved concrete apron on top, a fully glazed curved frontage along the lower long
 * edge of the image, concrete support columns protruding from both long sides and one exterior
 * inclined stair at the right-hand end. In LibGDX drawing the image bottom edge faces local
 * {@code -Y}, so the glazed frontage is the sprite's local {@code -Y} side; placements rotate
 * (and optionally mirror) the sprite so that side faces the track. Twin towers share this
 * variant but differ in their {@code mirrored} flag, which puts the stair at opposite ends so
 * the pair does not look like two exact copies.
 *
 * <p>{@code visibleWidthFraction}/{@code visibleHeightFraction} are the alpha&nbsp;&gt;&nbsp;10
 * silhouette bounding box of the 2172×724 PNG (2060×623&nbsp;px:
 * x&nbsp;∈&nbsp;[66,&nbsp;2125], y&nbsp;∈&nbsp;[56,&nbsp;678]) divided by the full image size.
 * The remaining transparent matte (66/46&nbsp;px left/right, 56/45&nbsp;px top/bottom) is
 * padding, never solid geometry. A resource test re-measures the committed PNG, so art and
 * footprint cannot silently drift apart.
 */
public enum ControlTowerVariant {

    OVAL_V1("control-tower-oval-v1",
            "assets/images/tracks/monza/control-towers/control-tower-oval-v1.png",
            2172, 724, 2060f / 2172f, 623f / 724f);

    private final String id;
    private final String texturePath;
    private final int imageWidthPx;
    private final int imageHeightPx;
    private final float visibleWidthFraction;
    private final float visibleHeightFraction;

    ControlTowerVariant(String id, String texturePath, int imageWidthPx, int imageHeightPx,
            float visibleWidthFraction, float visibleHeightFraction) {
        this.id = Objects.requireNonNull(id, "id");
        this.texturePath = Objects.requireNonNull(texturePath, "texturePath");
        if (imageWidthPx <= 0 || imageHeightPx <= 0) {
            throw new IllegalArgumentException("control tower image pixels must be positive");
        }
        if (!Float.isFinite(visibleWidthFraction) || visibleWidthFraction <= 0f
                || visibleWidthFraction > 1f) {
            throw new IllegalArgumentException(
                    "visibleWidthFraction must be in (0, 1]: " + visibleWidthFraction);
        }
        if (!Float.isFinite(visibleHeightFraction) || visibleHeightFraction <= 0f
                || visibleHeightFraction > 1f) {
            throw new IllegalArgumentException(
                    "visibleHeightFraction must be in (0, 1]: " + visibleHeightFraction);
        }
        this.imageWidthPx = imageWidthPx;
        this.imageHeightPx = imageHeightPx;
        this.visibleWidthFraction = visibleWidthFraction;
        this.visibleHeightFraction = visibleHeightFraction;
    }

    /** Stable variant id, equal to the file base name of the prepared PNG. */
    public String id() {
        return id;
    }

    /** Internal texture path loaded once by the control-tower renderer. */
    public String texturePath() {
        return texturePath;
    }

    /** Prepared PNG width in pixels. */
    public int imageWidthPx() {
        return imageWidthPx;
    }

    /** Prepared PNG height in pixels. */
    public int imageHeightPx() {
        return imageHeightPx;
    }

    /** Visible silhouette (alpha &gt; 10) width as a fraction of the full drawn sprite width. */
    public float visibleWidthFraction() {
        return visibleWidthFraction;
    }

    /** Visible silhouette (alpha &gt; 10) height as a fraction of the full drawn sprite height. */
    public float visibleHeightFraction() {
        return visibleHeightFraction;
    }

    /** Aspect ratio (width / height in pixels) of the full drawn sprite rectangle. */
    public float aspectRatio() {
        return (float) imageWidthPx / (float) imageHeightPx;
    }
}
