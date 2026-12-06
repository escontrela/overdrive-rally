package com.davidpe.overdriverally.domain.track;

/**
 * Pure request for one small cone group on the outer shoulder of a curve. The generic planner
 * turns it into validated {@link ConePlacement}s without knowing Practice Track or Monza.
 *
 * @param id stable group id
 * @param progress arc progress of the group centre
 * @param outsideSign +1 when the outside is left of travel, -1 when it is right
 * @param count number of cones (2 or 3 in the active configuration)
 * @param spacing arc separation between consecutive cones
 * @param lateralClearance grass distance from the outer kerb to the nearest footprint edge
 */
public record ConeGroupRequest(String id, float progress, float outsideSign, int count,
        float spacing, float lateralClearance) {

    public ConeGroupRequest {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("ConeGroupRequest requires a non-blank id");
        }
        if (!Float.isFinite(progress)) {
            throw new IllegalArgumentException("progress must be finite");
        }
        if (outsideSign != 1f && outsideSign != -1f) {
            throw new IllegalArgumentException("outsideSign must be +1 or -1");
        }
        if (count < 2 || count > 3) {
            throw new IllegalArgumentException("A cone group has 2 or 3 cones");
        }
        if (!Float.isFinite(spacing) || spacing <= 0f) {
            throw new IllegalArgumentException("spacing must be positive finite");
        }
        if (!Float.isFinite(lateralClearance) || lateralClearance < 0f) {
            throw new IllegalArgumentException("lateralClearance must be non-negative finite");
        }
    }
}
