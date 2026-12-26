package com.davidpe.overdriverally.application;

import java.util.List;

/**
 * Read-only presentation event from an actual resolved impulse. Strength is the
 * impulse per receiving body's mass (world units/s); projection is never a cue.
 * The renderer may choose volume, pitch and audibility without affecting physics.
 */
public record ImpactCue(Kind kind, float x, float y, float strength, List<Source> sources) {
  /** Participating body and resolved world motion. Each car produces its own coloured fragments. */
  public record Source(String driverId,float velocityX,float velocityY,float deltaVelocityX,float deltaVelocityY) {
    public Source {
      if(driverId==null || driverId.isBlank() || !Float.isFinite(velocityX)
          || !Float.isFinite(velocityY) || !Float.isFinite(deltaVelocityX)
          || !Float.isFinite(deltaVelocityY)) throw new IllegalArgumentException("Invalid impact source");
    }
  }

  public ImpactCue(Kind kind,float x,float y,float strength) {
    this(kind,x,y,strength,List.of());
  }
  public enum Kind { CAR, SOLID, CONE }

  public ImpactCue {
    sources=List.copyOf(sources);
    if (kind == null || !Float.isFinite(x) || !Float.isFinite(y)
        || !Float.isFinite(strength) || strength <= 0f)
      throw new IllegalArgumentException("Invalid impact cue");
  }
}
