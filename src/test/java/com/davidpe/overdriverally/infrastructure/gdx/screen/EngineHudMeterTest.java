package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.davidpe.overdriverally.domain.player.EngineTransmission;
import org.junit.jupiter.api.Test;

class EngineHudMeterTest {

  @Test
  void mapsIdleRedlineAndLimiterToTheVisibleRange() {
    assertEquals(0f, EngineHudMeter.progress(EngineTransmission.IDLE_RPM), 0f);
    assertEquals((EngineTransmission.REDLINE_RPM - EngineTransmission.IDLE_RPM)
        / (EngineTransmission.LIMITER_RPM - EngineTransmission.IDLE_RPM),
        EngineHudMeter.redlineStart(), 0f);
    assertEquals(1f, EngineHudMeter.progress(EngineTransmission.LIMITER_RPM), 0f);
  }

  @Test
  void clampsTheMarkerAtBothEnds() {
    assertEquals(0f, EngineHudMeter.progress(0f), 0f);
    assertEquals(1f, EngineHudMeter.progress(EngineTransmission.LIMITER_RPM + 500f), 0f);
  }

  @Test
  void rejectsNonFiniteRpm() {
    assertThrows(IllegalArgumentException.class, () -> EngineHudMeter.progress(Float.NaN));
    assertThrows(IllegalArgumentException.class, () -> EngineHudMeter.progress(Float.POSITIVE_INFINITY));
  }
}
