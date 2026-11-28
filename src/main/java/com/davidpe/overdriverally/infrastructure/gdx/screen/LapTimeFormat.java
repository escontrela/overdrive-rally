package com.davidpe.overdriverally.infrastructure.gdx.screen;

/** Shared race-time formatting, truncated to completed milliseconds. */
final class LapTimeFormat {
  private LapTimeFormat() {}
  static void append(StringBuilder target, double seconds) {
    target.setLength(0);
    long ms = (long) (seconds * 1000);
    target.append(ms / 60000).append(':');
    long s = ms / 1000 % 60;
    if (s < 10) target.append('0');
    target.append(s).append('.');
    long remainder = ms % 1000;
    if (remainder < 100) target.append('0');
    if (remainder < 10) target.append('0');
    target.append(remainder);
  }
}
