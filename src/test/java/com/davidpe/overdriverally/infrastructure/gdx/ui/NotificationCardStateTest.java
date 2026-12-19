package com.davidpe.overdriverally.infrastructure.gdx.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * OVE-171 generic notification animation: arbitrary text, typewriter, fades, pause/modal freeze,
 * replacement mid-typing and expiry — with no lap event involved.
 */
class NotificationCardStateTest {

  private static final float EPS = 1e-4f;

  @Test
  void defaultsMatchTheTrainerPresentation() {
    NotificationCardState.Config config = NotificationCardState.Config.defaults();
    assertEquals(10f, config.durationSeconds(), EPS);
    assertEquals(0.35f, config.fadeInSeconds(), EPS);
    assertEquals(0.8f, config.fadeOutSeconds(), EPS);
    assertEquals(30f, config.charactersPerSecond(), EPS);
  }

  @Test
  void arbitraryMessageShowsTypesAndExpiresWithoutAnEmptyBox() {
    NotificationCardState state = new NotificationCardState();
    assertFalse(state.isVisible());
    assertEquals(0f, state.alpha(), EPS);

    state.show("One more lap, smooth inputs and patience.");
    assertTrue(state.isVisible());
    assertEquals("One more lap, smooth inputs and patience.", state.message());
    assertEquals(0, state.visibleCodePoints(), "typewriter starts empty");
    assertEquals("", state.visibleText());

    state.update(1f, true);
    assertEquals(30, state.visibleCodePoints(), "30 code points per second");
    assertEquals("One more lap, smooth inputs an", state.visibleText());

    state.update(9f, true);
    assertFalse(state.isVisible(), "hidden once the total duration elapses");
    assertEquals("", state.message());
    assertEquals("", state.visibleText());
    assertEquals(0f, state.alpha(), EPS);
  }

  @Test
  void replacementDuringTypingRestartsWithTheNewArbitraryMessage() {
    NotificationCardState state = new NotificationCardState();
    state.show("That was our slowest lap. Focus on the exits. We need more pace.");
    state.update(1f, true);
    assertEquals(30, state.visibleCodePoints());

    state.replace("Box box, tyres are fine. Keep digging.");
    assertTrue(state.isVisible());
    assertEquals("Box box, tyres are fine. Keep digging.", state.message());
    assertEquals(0f, state.elapsedSeconds(), EPS, "replacement restarts the animation");
    assertEquals(0, state.visibleCodePoints());

    state.update(0.5f, true);
    assertEquals("Box box, tyres ", state.visibleText());
  }

  @Test
  void pauseAndModalFreezeDoNotAdvanceTheAnimation() {
    NotificationCardState state = new NotificationCardState();
    state.show("New session best! Great line. Keep it up!");
    state.update(0.5f, true);
    float frozenAlpha = state.alpha();
    int frozenChars = state.visibleCodePoints();

    state.update(5f, false); // paused / initials modal: time must not pass for the card
    assertTrue(state.isVisible());
    assertEquals(frozenAlpha, state.alpha(), EPS);
    assertEquals(frozenChars, state.visibleCodePoints());
    assertEquals(0.5f, state.elapsedSeconds(), EPS);

    state.update(0f, true);
    state.update(-1f, true);
    state.update(Float.NaN, true);
    state.update(Float.POSITIVE_INFINITY, true);
    assertEquals(0.5f, state.elapsedSeconds(), EPS, "non-positive/non-finite deltas are ignored");

    state.update(0.5f, true);
    assertEquals(1f, state.elapsedSeconds(), EPS, "resumes exactly where it froze");
  }

  @Test
  void fadeInAndFadeOutFollowTheConfiguredWindows() {
    NotificationCardState state = new NotificationCardState();
    state.show("Fade check");
    assertEquals(0f, state.alpha(), EPS);
    state.update(0.175f, true);
    assertEquals(0.5f, state.alpha(), 1e-3f, "half of the 0.35s fade-in");
    state.update(0.175f, true);
    assertEquals(1f, state.alpha(), EPS, "fully visible after fade-in");
    state.update(9.25f, true); // 9.6s elapsed: 0.4s remain of the 0.8s fade-out
    assertEquals(0.5f, state.alpha(), 1e-3f, "half of the fade-out window");
    state.update(0.4f, true);
    assertFalse(state.isVisible());
  }

  @Test
  void customConfigDrivesDurationTypewriterAndFades() {
    NotificationCardState state = new NotificationCardState();
    state.show("Quick note", new NotificationCardState.Config(2f, 0.2f, 0.4f, 10f));
    state.update(0.1f, true);
    assertEquals(0.5f, state.alpha(), 1e-3f);
    assertEquals(1, state.visibleCodePoints(), "10 code points per second");
    state.update(1.7f, true); // 1.8s elapsed, last 0.2s of 0.4s fade-out
    assertEquals(0.5f, state.alpha(), 1e-3f);
    state.update(0.2f, true);
    assertFalse(state.isVisible());
  }

  @Test
  void typewriterNeverSplitsUnicodeCodePoints() {
    NotificationCardState state = new NotificationCardState();
    String message = "¡Buena vuelta, campeón! 🏁";
    state.show(message);
    // 10 code points = "¡Buena vue"; a surrogate pair counts once, never as two broken chars.
    state.update(1f / 3f, true);
    assertEquals(10, state.visibleCodePoints());
    state.update(10f, true);
    assertFalse(state.isVisible());

    state.show(message, new NotificationCardState.Config(10f, 0.35f, 0.8f, 1_000f));
    state.update(0.002f, true); // 2 code points revealed at 1000/s
    assertEquals("¡B", state.visibleText());
    state.update(0.02f, true); // enough to pass the flag code point as a whole
    assertTrue(state.visibleText().codePointCount(0, state.visibleText().length())
        <= message.codePointCount(0, message.length()));
    assertFalse(Character.isHighSurrogate(state.visibleText().charAt(state.visibleText().length() - 1)),
        "a reveal must never end inside a surrogate pair");
  }

  @Test
  void blankMessageShowsNothingAndInvalidConfigIsRejected() {
    NotificationCardState state = new NotificationCardState();
    state.show("Real message");
    state.show("   ");
    assertFalse(state.isVisible(), "blank messages never leave an empty card");

    assertThrows(IllegalArgumentException.class,
        () -> new NotificationCardState.Config(0f, 0.35f, 0.8f, 30f));
    assertThrows(IllegalArgumentException.class,
        () -> new NotificationCardState.Config(1f, 0.6f, 0.6f, 30f));
    assertThrows(IllegalArgumentException.class,
        () -> new NotificationCardState.Config(10f, 0.35f, 0.8f, 0f));
    assertThrows(IllegalArgumentException.class,
        () -> new NotificationCardState.Config(Float.NaN, 0.35f, 0.8f, 30f));
    assertThrows(NullPointerException.class, () -> state.show(null));
  }

  @Test
  void clearHidesImmediatelyAndIsIdempotent() {
    NotificationCardState state = new NotificationCardState();
    state.show("Temporary");
    state.clear();
    state.clear();
    assertFalse(state.isVisible());
    assertEquals("", state.message());
  }
}
