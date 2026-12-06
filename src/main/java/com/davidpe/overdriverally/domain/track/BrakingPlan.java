package com.davidpe.overdriverally.domain.track;

import java.util.List;
import java.util.Objects;

/** Immutable, deterministic result of planning every braking zone of one circuit. */
public record BrakingPlan(List<BrakingZonePlan> zones) {

    public BrakingPlan {
        Objects.requireNonNull(zones, "zones");
        zones = List.copyOf(zones);
    }

    /** Placed panels in zone order, and within each zone in approach order 150 → 100 → 50. */
    public List<BrakingPanel> panels() {
        java.util.ArrayList<BrakingPanel> all = new java.util.ArrayList<>();
        for (BrakingZonePlan zone : zones) {
            all.addAll(zone.panels());
        }
        return List.copyOf(all);
    }
}
