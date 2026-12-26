package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.SceneryPlacement;

/** Visual-only bounded idle motion. Each spectator has a stable, independent phase and rhythm. */
final class SpectatorIdle {
    private SpectatorIdle() {}

    static final class Clock {
        private double seconds;
        void advance(float delta, boolean active) {
            if (active && Float.isFinite(delta) && delta > 0) seconds += Math.min(delta, .1f);
        }
        double seconds() { return seconds; }
    }

    record Motion(float dx, float dy, float radius, double phase, double radiansPerSecond) {
        float displacement(double seconds) {
            return (float)Math.sin(phase + seconds * radiansPerSecond);
        }
    }

    /** Static props return null; movement is cached once and never changes the authored placement. */
    static Motion forPlacement(SceneryPlacement placement) {
        if (placement.kind() != SceneryPlacement.Kind.SPECTATOR) return null;
        long hash = Integer.toUnsignedLong(Float.floatToIntBits(placement.center().x()))
                * 0x9E3779B97F4A7C15L
                ^ Integer.toUnsignedLong(Float.floatToIntBits(placement.center().y()))
                * 0xC2B2AE3D27D4EB4FL;
        hash ^= hash >>> 33; hash *= 0xff51afd7ed558ccdL; hash ^= hash >>> 33;
        double phase = (hash & 0xffffL) / 65536d * 2 * Math.PI;
        double direction = ((hash >>> 16) & 0xffffL) / 65536d * 2 * Math.PI;
        // A seated person shifts in their seat. Standing people sway/step a little farther.
        float radius = placement.width() < 15f ? .95f : 2.6f;
        double period = 1.8d + ((hash >>> 32) & 0xffffL) / 65536d * 2.2d;
        return new Motion(radius * (float)Math.cos(direction), radius * (float)Math.sin(direction),
                radius, phase, 2 * Math.PI / period);
    }
}
