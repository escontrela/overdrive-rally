package com.davidpe.overdriverally.infrastructure.gdx.scenery;

/**
 * Projection parameters for {@link ProjectedShadowRenderer}.
 *
 * <p>Pure, immutable and independent of any specific prop: the owner supplies the ground footprint
 * and the current height, and the style answers how the shadow grows, shifts and fades. Offsets are
 * expressed in world units per world unit of height along the same fixed light direction, so a
 * shadow never leaves the ground plane and higher objects read farther from their sprite.
 */
public record ProjectedShadowStyle(
        float footprintScale,
        float sizePerHeight,
        float maxSizeGrowth,
        float baseOffsetX,
        float baseOffsetY,
        float offsetPerHeightX,
        float offsetPerHeightY,
        float baseAlpha,
        float alphaFalloffPerHeight,
        float maxAlphaLoss,
        float tintR,
        float tintG,
        float tintB) {

    public ProjectedShadowStyle {
        requireNonNegative(footprintScale, "footprintScale");
        requireNonNegative(sizePerHeight, "sizePerHeight");
        requireNonNegative(maxSizeGrowth, "maxSizeGrowth");
        requireFinite(baseOffsetX, "baseOffsetX");
        requireFinite(baseOffsetY, "baseOffsetY");
        requireFinite(offsetPerHeightX, "offsetPerHeightX");
        requireFinite(offsetPerHeightY, "offsetPerHeightY");
        requireUnit(baseAlpha, "baseAlpha");
        requireNonNegative(alphaFalloffPerHeight, "alphaFalloffPerHeight");
        requireUnit(maxAlphaLoss, "maxAlphaLoss");
        requireUnit(tintR, "tintR");
        requireUnit(tintG, "tintG");
        requireUnit(tintB, "tintB");
    }

    /** Shadow diameter for a ground footprint at the given visual height. */
    public float sizeFor(float footprint, float height) {
        float base = Math.max(0f, footprint) * footprintScale;
        return base + Math.min(maxSizeGrowth, sizePerHeight * Math.max(0f, height));
    }

    /** Ground alpha; higher objects cast a fainter shadow. */
    public float alphaFor(float height) {
        float loss = Math.min(maxAlphaLoss, alphaFalloffPerHeight * Math.max(0f, height));
        return baseAlpha * (1f - loss);
    }

    /** World X displacement of the shadow from the object's ground projection. */
    public float offsetXFor(float height) {
        return baseOffsetX + offsetPerHeightX * Math.max(0f, height);
    }

    /** World Y displacement of the shadow from the object's ground projection. */
    public float offsetYFor(float height) {
        return baseOffsetY + offsetPerHeightY * Math.max(0f, height);
    }

    private static void requireFinite(float value, String name) {
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }

    private static void requireNonNegative(float value, String name) {
        if (!Float.isFinite(value) || value < 0f) {
            throw new IllegalArgumentException(name + " must be finite and non-negative");
        }
    }

    private static void requireUnit(float value, String name) {
        if (!Float.isFinite(value) || value < 0f || value > 1f) {
            throw new IllegalArgumentException(name + " must be in [0, 1]");
        }
    }
}
