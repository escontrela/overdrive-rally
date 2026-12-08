package com.davidpe.overdriverally.domain.track;

import java.util.Objects;

/**
 * Immutable product identity of a selectable circuit.
 *
 * <p>The descriptor keeps three concepts explicitly separate: the stable catalog {@code id} used by
 * menus and in-memory preferences, the human-readable {@code displayName} shown in the Hall of Fame,
 * and the authoritative {@code trackId} that owns geometry and the Hall of Fame records file. The
 * display name never replaces the track id: Monza is shown as {@code MONZA} while its records remain
 * stored under {@code practice-track-monza-v6}.
 */
public record CircuitDescriptor(String id, String displayName, String trackId) {

  public CircuitDescriptor {
    requireText(id, "Circuit id");
    requireText(displayName, "Circuit display name");
    requireText(trackId, "Circuit track id");
  }

  private static void requireText(String value, String label) {
    Objects.requireNonNull(value, label);
    if (value.isBlank()) throw new IllegalArgumentException(label + " is required");
  }
}
