package com.davidpe.overdriverally.infrastructure.gdx.ui;

import java.util.Objects;

/**
 * Generic, render-free animation state for a single trainer notification card (OVE-171).
 *
 * <p>This class knows only arbitrary text, an optional {@link Config} and elapsed animation time.
 * It knows nothing about laps, rankings, circuits, portraits or drawing: any caller can show any
 * short message, replace the visible message while it is still typing, update it only while the
 * game is actively running, and clear it. {@link NotificationCard} draws this state.
 *
 * <p>Timing is in seconds. The fade-in covers the first {@code fadeInSeconds}; the fade-out covers
 * the last {@code fadeOutSeconds} before {@code durationSeconds}. Typing reveals
 * {@code charactersPerSecond} Unicode code points per second (surrogate pairs are never split).
 */
public final class NotificationCardState {

  /** Default total visibility from activation, including both fades. */
  public static final float DEFAULT_DURATION_SECONDS = 10f;
  /** Default fade-in at activation. */
  public static final float DEFAULT_FADE_IN_SECONDS = 0.35f;
  /** Default fade-out at the end of the visibility window. */
  public static final float DEFAULT_FADE_OUT_SECONDS = 0.8f;
  /** Default typewriter speed, in Unicode code points per second. */
  public static final float DEFAULT_CHARACTERS_PER_SECOND = 30f;

  /** Optional animation configuration; {@link #defaults()} matches the OVE-171 presentation. */
  public record Config(float durationSeconds, float fadeInSeconds, float fadeOutSeconds,
      float charactersPerSecond) {

    public Config {
      if (!Float.isFinite(durationSeconds) || durationSeconds <= 0f) {
        throw new IllegalArgumentException("durationSeconds must be finite and positive");
      }
      if (!Float.isFinite(fadeInSeconds) || fadeInSeconds < 0f) {
        throw new IllegalArgumentException("fadeInSeconds must be finite and non-negative");
      }
      if (!Float.isFinite(fadeOutSeconds) || fadeOutSeconds < 0f) {
        throw new IllegalArgumentException("fadeOutSeconds must be finite and non-negative");
      }
      if (fadeInSeconds + fadeOutSeconds > durationSeconds) {
        throw new IllegalArgumentException("fadeInSeconds + fadeOutSeconds must not exceed durationSeconds");
      }
      if (!Float.isFinite(charactersPerSecond) || charactersPerSecond <= 0f) {
        throw new IllegalArgumentException("charactersPerSecond must be finite and positive");
      }
    }

    public static Config defaults() {
      return new Config(DEFAULT_DURATION_SECONDS, DEFAULT_FADE_IN_SECONDS,
          DEFAULT_FADE_OUT_SECONDS, DEFAULT_CHARACTERS_PER_SECOND);
    }
  }

  private String message = "";
  private Config config = Config.defaults();
  private float elapsedSeconds;
  private boolean visible;

  /** Shows {@code text} with {@link Config#defaults()}, replacing any visible message. */
  public void show(String text) {
    show(text, Config.defaults());
  }

  /**
   * Shows {@code text} with {@code config}, replacing any visible message and restarting its
   * animation from zero. A blank message shows nothing (no empty card). There is no queue: the
   * previous message is discarded.
   */
  public void show(String text, Config config) {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(config, "config");
    if (text.isBlank()) {
      clear();
      return;
    }
    this.message = text;
    this.config = config;
    this.elapsedSeconds = 0f;
    this.visible = true;
  }

  /** Explicit alias of {@link #show(String)} for callers that replace a typing message. */
  public void replace(String text) {
    show(text);
  }

  /** Explicit alias of {@link #show(String, Config)}. */
  public void replace(String text, Config config) {
    show(text, config);
  }

  /**
   * Advances the animation by {@code deltaSeconds} only while {@code active} is true. Paused,
   * suspended or modal time passes {@code active=false} and freezes the card, so a message is not
   * lost while another screen/modal owns the player. Non-positive and non-finite deltas are ignored.
   * Reaching the configured duration hides and clears the message.
   */
  public void update(float deltaSeconds, boolean active) {
    if (!visible || !active || !Float.isFinite(deltaSeconds) || deltaSeconds <= 0f) {
      return;
    }
    elapsedSeconds += deltaSeconds;
    if (elapsedSeconds >= config.durationSeconds()) {
      clear();
    }
  }

  /** Hides the card and forgets the current message. Safe to call when already hidden. */
  public void clear() {
    visible = false;
    message = "";
    elapsedSeconds = 0f;
  }

  public boolean isVisible() {
    return visible;
  }

  /** The full message being shown, or {@code ""} when hidden. */
  public String message() {
    return message;
  }

  public Config config() {
    return config;
  }

  public float elapsedSeconds() {
    return elapsedSeconds;
  }

  /** Overall opacity in {@code [0, 1]}: fade-in, steady, then fade-out; {@code 0} when hidden. */
  public float alpha() {
    if (!visible) {
      return 0f;
    }
    float alpha = 1f;
    if (config.fadeInSeconds() > 0f && elapsedSeconds < config.fadeInSeconds()) {
      alpha = elapsedSeconds / config.fadeInSeconds();
    }
    float remaining = config.durationSeconds() - elapsedSeconds;
    if (config.fadeOutSeconds() > 0f && remaining < config.fadeOutSeconds()) {
      alpha = Math.min(alpha, Math.max(0f, remaining / config.fadeOutSeconds()));
    }
    return Math.max(0f, Math.min(1f, alpha));
  }

  /** Number of Unicode code points revealed by the typewriter at the current elapsed time. */
  public int visibleCodePoints() {
    if (!visible) {
      return 0;
    }
    int total = message.codePointCount(0, message.length());
    long revealed = (long) Math.floor(elapsedSeconds * config.charactersPerSecond());
    if (revealed <= 0L) {
      return 0;
    }
    return (int) Math.min((long) total, revealed);
  }

  /** The revealed prefix of the full message, sliced on code-point boundaries only. */
  public String visibleText() {
    if (!visible) {
      return "";
    }
    int count = visibleCodePoints();
    if (count == 0) {
      return "";
    }
    int end = message.offsetByCodePoints(0, count);
    return message.substring(0, end);
  }
}
