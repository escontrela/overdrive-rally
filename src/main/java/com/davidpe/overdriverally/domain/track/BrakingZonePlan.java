package com.davidpe.overdriverally.domain.track;

import java.util.List;
import java.util.Objects;

/**
 * Result for one zone: the panels that fitted, in approach order 150 → 100 → 50 → entry, and the
 * distances that were omitted with the reason. This is the data needed to document and test the
 * deterministic braking table without duplicating planner logic in prose.
 */
public record BrakingZonePlan(
        BrakingZone zone,
        List<BrakingPanel> panels,
        List<BrakingPanelOmission> omissions) {

    public BrakingZonePlan {
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(panels, "panels");
        Objects.requireNonNull(omissions, "omissions");
        panels = List.copyOf(panels);
        omissions = List.copyOf(omissions);
    }
}
