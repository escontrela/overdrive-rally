package com.davidpe.overdriverally.application;

/**
 * Read-only presentation event from an actual resolved impulse. Strength is the
 * impulse per receiving body's mass (world units/s); projection is never a cue.
 * The renderer may choose volume, pitch and audibility without affecting physics.
 */
public record ImpactCue(Kind kind, float x, float y, float strength) {
  public enum Kind { CAR, SOLID, CONE }

  public ImpactCue {
    if (kind == null || !Float.isFinite(x) || !Float.isFinite(y)
        || !Float.isFinite(strength) || strength <= 0f)
      throw new IllegalArgumentException("Invalid impact cue");
  }
}
