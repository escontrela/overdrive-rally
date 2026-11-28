package com.davidpe.overdriverally.domain.player;

/**
 * Nose heading in degrees, measured clockwise from {@code +Y} ("north").
 *
 * <p><b>OVE-15 contract.</b> Aligned with {@link com.davidpe.overdriverally.domain.track.Spawn}:
 * {@code 0°} points to {@code +Y}, {@code 90°} to {@code +X}, {@code 180°} to {@code -Y} and
 * {@code 270°} to {@code -X}. The unit forward and right vectors follow the agreed convention
 * (positive steering turns right):
 *
 * <pre>
 * forward = (sin heading, cos heading)
 * right   = (cos heading, -sin heading)
 * </pre>
 *
 * Values are normalized to {@code [0, 360)} so equivalent angles compare equal. Conversion to
 * LibGDX {@code SpriteBatch} rotation (counter-clockwise) is {@code -heading}.
 */
public record Heading(float degrees) {

  public static final float FULL_TURN_DEGREES = 360f;

  public static final Heading NORTH = new Heading(0f);
  public static final Heading EAST = new Heading(90f);
  public static final Heading SOUTH = new Heading(180f);
  public static final Heading WEST = new Heading(270f);

  public Heading {
    if (!Float.isFinite(degrees)) {
      throw new IllegalArgumentException("Heading must be finite");
    }
    degrees = normalize(degrees);
  }

  /** Wraps {@code degrees} into {@code [0, 360)}. */
  public static float normalize(float degrees) {
    if (!Float.isFinite(degrees)) {
      throw new IllegalArgumentException("Heading must be finite");
    }
    float wrapped = degrees % FULL_TURN_DEGREES;
    if (wrapped < 0f) {
      wrapped += FULL_TURN_DEGREES;
    }
    return wrapped;
  }

  public float radians() {
    return (float) Math.toRadians(degrees);
  }

  /** Forward unit vector X component: {@code sin(heading)}. */
  public float forwardX() {
    return (float) Math.sin(radians());
  }

  /** Forward unit vector Y component: {@code cos(heading)}. */
  public float forwardY() {
    return (float) Math.cos(radians());
  }

  /** Right unit vector X component: {@code cos(heading)}. */
  public float rightX() {
    return (float) Math.cos(radians());
  }

  /** Right unit vector Y component: {@code -sin(heading)}. */
  public float rightY() {
    return (float) -Math.sin(radians());
  }

  /** LibGDX {@code SpriteBatch} rotation for this heading; clockwise heading -> negative rotation. */
  public float spriteRotationDegrees() {
    return -degrees;
  }
}
