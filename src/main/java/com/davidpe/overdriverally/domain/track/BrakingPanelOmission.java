package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/** A requested panel distance that was deliberately not placed, with a stable human-readable reason. */
public record BrakingPanelOmission(int metres, String reason) {

    public BrakingPanelOmission {
        if (metres <= 0) {
            throw new IllegalArgumentException("metres must be positive");
        }
        Objects.requireNonNull(reason, "reason");
        if (reason.isBlank()) {
            throw new IllegalArgumentException("omission reason must not be blank");
        }
    }
}
