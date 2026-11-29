package com.davidpe.overdriverally.application.menu;

import java.util.Objects;

/** Immutable option that can be presented by any menu. IDs are stable across reordering. */
public record MenuOption(String id, String label) {
  public MenuOption {
    if (id == null || id.isBlank()) throw new IllegalArgumentException("Menu option id is required");
    if (label == null || label.isBlank()) throw new IllegalArgumentException("Menu option label is required");
  }
}
