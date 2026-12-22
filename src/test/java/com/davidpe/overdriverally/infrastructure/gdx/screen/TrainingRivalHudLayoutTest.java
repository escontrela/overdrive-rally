package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.infrastructure.gdx.ui.NotificationCard;
import org.junit.jupiter.api.Test;

class TrainingRivalHudLayoutTest {
  @Test
  void rivalStatusSitsAboveTrainerCardAtBothRequestedResolutions() {
    for (float[] resolution : new float[][] {{800f, 600f}, {1280f, 720f}}) {
      float width = resolution[0];
      float height = resolution[1];
      NotificationCard.Layout card = NotificationCard.layout(width, height,
          Stage1HudLayout.WIDTH, Stage1HudLayout.HEIGHT, Stage1HudLayout.BOTTOM);
      float baseline = TrainingRivalHudLayout.statusBaseline(width, height);
      assertEquals(card.x(), TrainingRivalHudLayout.LEFT);
      assertTrue(baseline >= card.y() + card.height() + TrainingRivalHudLayout.CARD_GAP);
      assertTrue(baseline < height - 100f, "status stays clear of the upper lap timer and minimap");
      assertTrue(card.x() + card.width() < Stage1HudLayout.LEFT,
          "trainer card stays clear of the lower-right instrument");
    }
  }
}
