package com.davidpe.overdriverally.infrastructure.gdx.scenery;

/** A fixed world-space daylight direction for the north-up sprite world. The height is an
 * artistic world-unit estimate, not a physical or collision dimension. Project the caster's
 * footprint along the sun ray and expand the penumbra; no screen-space jitter or heading-dependent
 * light direction. */
final class SunShadowProjection {
    static final float DX = .82f, DY = -.57f;
    record Shape(float x, float y, float width, float height, float rotation, float weight,
                 boolean round) {}

    private SunShadowProjection() {}

    static Shape project(float x, float y, float w, float h, float rotation,
                         float elevation, float weight, boolean round) {
        float length = Math.max(0, elevation);
        float ox = DX * length, oy = DY * length;
        // Enclose the extrusion in caster-local axes, so a car rotates but the sun never does.
        double radians = Math.toRadians(rotation);
        float alongX = (float)(ox*Math.cos(radians) + oy*Math.sin(radians));
        float alongY = (float)(-ox*Math.sin(radians) + oy*Math.cos(radians));
        float softness = 4f + length*.18f;
        return new Shape(x+ox*.68f, y+oy*.68f,
                w+Math.abs(alongX)*.72f+softness,
                h+Math.abs(alongY)*.72f+softness, rotation, weight, round);
    }
}
