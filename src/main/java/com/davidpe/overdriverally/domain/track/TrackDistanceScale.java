package com.davidpe.overdriverally.domain.track;

/**
 * Single, pure conversion between the simulation's world units and the HUD's metric scale.
 *
 * <p>The HUD is calibrated so the OVE-74 asphalt speed ceiling of 909.1 world units per second
 * reads as 200 km/h: {@link #KMH_PER_WORLD_UNIT_PER_SECOND} = 0.22. That calibration is a
 * presentation contract, not a physics change. Braking panels show real metres, so the inverse
 * conversion is derived once here:
 *
 * <pre>
 * worldUnitsPerMetre = 3.6 / 0.22 = 16.363636…
 * </pre>
 *
 * <p>No code may interpret 100 world units as 100 metres. The simulation speed never changes to
 * make a sign fit; only the arc-length placement uses this conversion.
 */
public final class TrackDistanceScale {

    /** HUD display calibration: km/h per world-unit/second. */
    public static final float KMH_PER_WORLD_UNIT_PER_SECOND = 0.22f;

    /** World units that represent one physical metre under the HUD calibration. */
    public static final float WORLD_UNITS_PER_METRE = 3.6f / KMH_PER_WORLD_UNIT_PER_SECOND;

    private TrackDistanceScale() {
    }

    /** Converts a positive distance in metres to world units. */
    public static float metresToWorldUnits(float metres) {
        if (!Float.isFinite(metres) || metres <= 0f) {
            throw new IllegalArgumentException("metres must be positive finite");
        }
        return metres * WORLD_UNITS_PER_METRE;
    }
}
