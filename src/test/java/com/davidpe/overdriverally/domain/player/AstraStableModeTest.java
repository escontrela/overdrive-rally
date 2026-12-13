package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class AstraStableModeTest {
  @Test
  void stableStepMatchesOriginalMainEquationsOnEachSurface() {
    for (float grip : new float[] {8f, 3.5f, 2f}) {
      Astra car = new Astra(10f, 20f);
      car.setVelocity(30f, 400f);
      car.setWheelAngles(25f, 25f);
      float dt = 1f / 120f;
      float expectedLong = 400f - 120f * dt;
      float expectedLat = 30f * (float) Math.exp(-grip * dt);
      float ratio = expectedLong / 300f;
      float yaw = (float) Math.toDegrees(expectedLong / 40f
          * (float) Math.tan(Math.toRadians(25f / (1f + ratio * ratio)))) * dt;
      car.advance(new DrivingActions(0f, 0f, 1f, false, true), dt, grip, 120f);
      assertEquals(expectedLong, car.velocityY(), 0.0001f);
      assertEquals(expectedLat, car.velocityX(), 0.0001f);
      assertEquals(yaw, car.headingDegrees(), 0.0001f);
      assertEquals(10f + expectedLat * dt, car.x(), 0.0001f);
      assertEquals(20f + expectedLong * dt, car.y(), 0.0001f);
      assertEquals(0f, car.rearSlipRatio());
    }
  }
}
