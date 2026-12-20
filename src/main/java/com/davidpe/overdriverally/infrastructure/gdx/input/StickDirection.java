package com.davidpe.overdriverally.infrastructure.gdx.input;

/**
 * Digital result of a stick sample (adapted from Cosmic Aces for OVE-184/185).
 *
 * <p>The rally's driving contract receives digital steering today (the keyboard sends -1/0/+1 and
 * the domain applies its own progressive steering), so the adapter preserves that semantics
 * instead of introducing proportional speed. A later change could raise the magnitude without
 * touching this type.
 */
public record StickDirection(boolean left, boolean right, boolean up, boolean down) {

  public static final StickDirection NEUTRAL =
      new StickDirection(false, false, false, false);

  /** True when no cardinal direction is active. */
  public boolean neutral() {
    return !left && !right && !up && !down;
  }

  /** True when at least one direction is active. */
  public boolean any() {
    return !neutral();
  }

  /** Horizontal sign for driving and menus: -1 left, 0 neutral, 1 right. */
  public int horizontal() {
    return (right ? 1 : 0) - (left ? 1 : 0);
  }

  /** OR-combines two samples so keyboard arrows and the stick can hold the same direction. */
  public StickDirection or(StickDirection other) {
    if (other == null) {
      return this;
    }
    return new StickDirection(left || other.left, right || other.right, up || other.up,
        down || other.down);
  }
}
