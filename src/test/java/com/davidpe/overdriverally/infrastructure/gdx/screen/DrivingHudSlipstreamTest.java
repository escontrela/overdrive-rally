package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.badlogic.gdx.graphics.Color;
import com.davidpe.overdriverally.domain.player.Slipstream;
import com.davidpe.overdriverally.domain.track.TrackDistanceScale;
import org.junit.jupiter.api.Test;

class DrivingHudSlipstreamTest {
  @Test void onlyChargedSpeedDigitsStayYellowIncludingDuringRelease() {
    Color normal = DrivingHud.speedColor(Slipstream.Snapshot.NONE);
    Color yellow = DrivingHud.speedColor(new Slipstream.Snapshot(1f, true));
    assertEquals(new Color(1f, 1f, 1f, .98f), normal);
    assertEquals(new Color(1f, .90f, .12f, .98f), yellow);
    assertNotEquals(normal, yellow);
    assertEquals(yellow, DrivingHud.speedColor(new Slipstream.Snapshot(.5f, true)));
    assertEquals(yellow, DrivingHud.speedColor(new Slipstream.Snapshot(.001f, false)));
    assertEquals(normal, DrivingHud.speedColor(new Slipstream.Snapshot(0f, false)));
  }

  @Test void readoutShowsMeasuredSpeedNotAnAddedOrPredictedBonus() {
    float scale = TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND;
    assertEquals(200, Stage1HudReadout.speedKmh(200f / scale));
    assertEquals(205, Stage1HudReadout.speedKmh(205f / scale));
    assertEquals(210, Stage1HudReadout.speedKmh(210f / scale));
  }
}
