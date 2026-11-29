package com.davidpe.overdriverally.application.menu;

/** Result of a menu action, including the visible window for scrolling presenters. */
public record MenuResult(Kind kind, String selectedId, int selectedIndex,
                         int visibleStart, int visibleEnd) {
  public enum Kind { FOCUSED, CONFIRMED, BACK }
}
