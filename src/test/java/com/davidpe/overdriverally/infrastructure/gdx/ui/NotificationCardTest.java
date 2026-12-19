package com.davidpe.overdriverally.infrastructure.gdx.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * OVE-171 widget contract: virtual-HUD layout clear of the dashboard/minimap, the simple
 * show/replace API delegating to the generic state, and the supplied pixel-art portrait resource.
 */
class NotificationCardTest {

  private static final float EPS = 1e-4f;
  /** Stage1HudLayout: lower-left dashboard spans x 20..284, y 20..70 in the 800x600 viewport. */
  private static final float DASHBOARD_RIGHT = 284f;
  private static final float DASHBOARD_BOTTOM = 20f;
  private static final float DASHBOARD_TOP = 70f;
  /** TrackMinimap: 184x136 panel anchored top-right with an 18 margin -> its bottom edge. */
  private static final float MINIMAP_BOTTOM =
      VirtualScreenSize.HEIGHT - 18f - 136f;

  @Test
  void horizontalCardAnchorsLeftAndReservesSpaceForRightHud() {
    NotificationCard.Layout layout = NotificationCard.layout(800f, 600f,
        264f, 50f, DASHBOARD_BOTTOM);
    assertEquals(NotificationCard.EDGE_MARGIN, layout.x(), EPS);
    assertEquals(NotificationCard.PREFERRED_WIDTH, layout.width(), EPS);
    assertEquals(50f, layout.height(), EPS);
    assertTrue(layout.x() + layout.width() + NotificationCard.EDGE_MARGIN
        <= 800f - NotificationCard.EDGE_MARGIN - 264f);
    assertEquals(layout.width(), NotificationCard.layout(800f, 600f,
        116f, 116f, DASHBOARD_BOTTOM).width(), EPS,
        "shrinking the dial must not shrink the trainer message");
    assertEquals(DASHBOARD_BOTTOM, layout.y(), EPS);
    // The card band (bottom-anchored at the dashboard bottom, even a tall three-line card)
    // stays far below the minimap region, so it can never overlap it at 800x600.
    assertTrue(DASHBOARD_TOP < MINIMAP_BOTTOM, "dashboard band and minimap band are disjoint");
    assertTrue(layout.y() + layout.height() < MINIMAP_BOTTOM,
        "dashboard-sized card clears the minimap bottom");
  }

  @Test
  void layoutShrinksInsteadOfCrossingTheRightMarginOnNarrowViewports() {
    NotificationCard.Layout layout = NotificationCard.layout(250f, 600f,
        264f, 50f, DASHBOARD_BOTTOM);
    assertTrue(layout.width() < NotificationCard.PREFERRED_WIDTH);
    assertTrue(layout.x() + layout.width() <= 250f - NotificationCard.EDGE_MARGIN + EPS);
    assertThrows(IllegalArgumentException.class,
        () -> NotificationCard.layout(0f, 600f, 264f, 50f, DASHBOARD_BOTTOM));
    assertThrows(IllegalArgumentException.class,
        () -> NotificationCard.layout(800f, Float.NaN, 264f, 50f, DASHBOARD_BOTTOM));
  }

  @Test
  void widgetShowReplaceAndUpdateDelegateToTheGenericState() {
    NotificationCardState shared = new NotificationCardState();
    NotificationCard card = new NotificationCard(shared, null);
    try {
      card.show("Arbitrary trainer sentence, no lap attached.");
      assertTrue(card.isVisible());
      assertEquals(shared, card.state());
      card.update(1f, true);
      assertEquals(30, card.state().visibleCodePoints());

      card.replace("Replacement arrives mid-typing.");
      assertEquals("Replacement arrives mid-typing.", shared.message());
      assertEquals(0f, shared.elapsedSeconds(), EPS);

      card.update(5f, false); // modal/pause freeze passes through the widget
      assertEquals(0f, shared.elapsedSeconds(), EPS);
      card.clear();
      assertFalse(card.isVisible());
    } finally {
      card.dispose();
      card.dispose(); // idempotent
    }
    assertThrows(IllegalStateException.class, () -> card.show("after dispose"));
  }

  @Test
  void suppliedPixelArtPortraitExistsAtTheWidgetPath() throws Exception {
    assertEquals("assets/images/ui/trainer_portrait.png", NotificationCard.DEFAULT_PORTRAIT_PATH);
    try (InputStream stream = getClass().getResourceAsStream(
        "/assets/images/ui/trainer_portrait.png")) {
      assertNotNull(stream, "the committed OVE-171 portrait must be on the classpath");
      BufferedImage image = ImageIO.read(stream);
      assertNotNull(image);
      assertEquals(1254, image.getWidth());
      assertEquals(1254, image.getHeight());
    }
  }
}
