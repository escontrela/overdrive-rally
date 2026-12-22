package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.infrastructure.gdx.ui.NotificationCard;

/** Lower-left rival label placement above the trainer card in virtual HUD coordinates. */
final class TrainingRivalHudLayout {
  static final float LEFT = NotificationCard.EDGE_MARGIN;
  static final float CARD_GAP = 14f;

  private TrainingRivalHudLayout() {}

  static float statusBaseline(float viewportWidth, float viewportHeight) {
    NotificationCard.Layout card = NotificationCard.layout(viewportWidth, viewportHeight,
        Stage1HudLayout.WIDTH, Stage1HudLayout.HEIGHT, Stage1HudLayout.BOTTOM);
    return card.y() + card.height() + CARD_GAP;
  }
}
