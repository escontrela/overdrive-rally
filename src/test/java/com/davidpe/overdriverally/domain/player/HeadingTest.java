package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Pure JUnit tests for the {@link Heading} direction/wrap convention (no GL). */
class HeadingTest {

  private static final float EPS = 1e-4f;

  @Test
  void cardinalsPointToWorldAxes() {
    // forward = (sin, cos), right = (cos, -sin); 0° = +Y, 90° = +X, 180° = -Y, 270° = -X.
    assertEquals(0f, Heading.NORTH.forwardX(), EPS);
    assertEquals(1f, Heading.NORTH.forwardY(), EPS);
    assertEquals(1f, Heading.NORTH.rightX(), EPS);
    assertEquals(0f, Heading.NORTH.rightY(), EPS);

    assertEquals(1f, Heading.EAST.forwardX(), EPS);
    assertEquals(0f, Heading.EAST.forwardY(), EPS);
    assertEquals(0f, Heading.EAST.rightX(), EPS);
    assertEquals(-1f, Heading.EAST.rightY(), EPS);

    assertEquals(0f, Heading.SOUTH.forwardX(), EPS);
    assertEquals(-1f, Heading.SOUTH.forwardY(), EPS);
    assertEquals(-1f, Heading.SOUTH.rightX(), EPS);
    assertEquals(0f, Heading.SOUTH.rightY(), EPS);

    assertEquals(-1f, Heading.WEST.forwardX(), EPS);
    assertEquals(0f, Heading.WEST.forwardY(), EPS);
    assertEquals(0f, Heading.WEST.rightX(), EPS);
    assertEquals(1f, Heading.WEST.rightY(), EPS);
  }

  @Test
  void forwardAndRightAreOrthogonalUnitVectors() {
    for (float degrees : new float[] {0f, 30f, 45f, 90f, 137f, 180f, 271f, 359f}) {
      Heading h = new Heading(degrees);
      float dot = h.forwardX() * h.rightX() + h.forwardY() * h.rightY();
      assertEquals(0f, dot, 1e-4f);
      assertEquals(1f, (float) Math.hypot(h.forwardX(), h.forwardY()), 1e-4f);
      assertEquals(1f, (float) Math.hypot(h.rightX(), h.rightY()), 1e-4f);
    }
  }

  @Test
  void wrapsToFullTurnRange() {
    assertEquals(0f, new Heading(360f).degrees(), EPS);
    assertEquals(270f, new Heading(-90f).degrees(), EPS);
    assertEquals(90f, new Heading(450f).degrees(), EPS);
    assertEquals(0f, new Heading(720f).degrees(), EPS);
    assertEquals(0f, new Heading(0f).degrees(), EPS);
    assertEquals(180f, new Heading(180f).degrees(), EPS);
    // equivalent angles compare equal after wrap
    assertEquals(Heading.NORTH, new Heading(360f));
    assertEquals(Heading.EAST, new Heading(-270f));
  }

  @Test
  void spriteRotationIsNegatedHeading() {
    assertEquals(0f, Heading.NORTH.spriteRotationDegrees(), EPS);
    assertEquals(-90f, Heading.EAST.spriteRotationDegrees(), EPS);
    assertEquals(-180f, Heading.SOUTH.spriteRotationDegrees(), EPS);
    assertEquals(-270f, Heading.WEST.spriteRotationDegrees(), EPS);
  }

  @Test
  void rejectsNonFinite() {
    assertThrows(IllegalArgumentException.class, () -> new Heading(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> new Heading(Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> Heading.normalize(Float.NaN));
  }
}
