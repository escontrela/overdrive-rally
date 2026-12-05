package com.davidpe.overdriverally.application.race;

/** Pure three-letter A-Z editor used when a lap qualifies for the local ranking. */
public final class TrainingInitialsEditor {
  public static final int LENGTH = 3;
  private final char[] letters = {'A', 'A', 'A'};
  private int cursor;

  public String initials() { return new String(letters); }
  public int cursor() { return cursor; }
  public char letterAt(int index) {
    if (index < 0 || index >= LENGTH) throw new IllegalArgumentException("Initial index out of range");
    return letters[index];
  }
  public boolean isSelected(int index) { return cursor == index; }
  public void move(int delta) { cursor = Math.max(0, Math.min(LENGTH - 1, cursor + Integer.signum(delta))); }
  public void cycle(int delta) {
    if (delta == 0) return;
    letters[cursor] = (char) ('A' + Math.floorMod(letters[cursor] - 'A' + Integer.signum(delta), 26));
  }
}
