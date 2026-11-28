package com.davidpe.overdriverally.application;

import java.util.Optional;

/**
 * Arcade attract loop state: alternates the two rest pages, Welcome and Hall of Fame, every
 * {@link #INTERVAL_SECONDS} seconds without interaction.
 *
 * <p>No LibGDX dependency and no side effects: the composition root calls {@link #enter(Page)} when
 * a rest page is shown (starting a complete interval) and {@link #tick(double)} once per frame with
 * the render delta while a rest page is visible; the returned page is materialised as the next
 * screen. Time is accumulated from frame deltas only — never a wall clock, thread or frame count.
 *
 * <p>A single tick rotates at most once: after a long stall the loop moves to the next page once
 * and discards any excess time, so the new interval starts complete. Zero, negative and non-finite
 * deltas are ignored. The threshold is inclusive and tolerates floating-point accumulation at 30,
 * 60 or 144 frames per second. No pause, no visible timer and no gameplay rules.
 */
public final class AttractCycle {

  /** Seconds of inactivity on a rest page before switching to the other page. */
  public static final double INTERVAL_SECONDS = 10.0;

  /**
   * Tolerance applied to the accumulated delta so frames at any supported refresh rate sum to
   * exactly ten seconds. Far below the smallest delta of any supported frame rate.
   */
  private static final double THRESHOLD_EPSILON_SECONDS = 1.0e-6;

  /** The two rest pages alternated while nobody is playing. */
  public enum Page {
    WELCOME,
    HALL_OF_FAME
  }

  private Page page = Page.WELCOME;
  private double elapsedSeconds;

  /** Returns the rest page currently represented by the visible screen. */
  public Page page() {
    return page;
  }

  /** Returns how much of the current interval has already been accumulated, in seconds. */
  public double elapsedSeconds() {
    return elapsedSeconds;
  }

  /**
   * Synchronises the loop with a rest page that has just been shown and starts a complete interval.
   * Entering Welcome or Hall of Fame never inherits time from an earlier page or from Stage 1.
   */
  public void enter(Page page) {
    this.page = page == null ? Page.WELCOME : page;
    elapsedSeconds = 0.0;
  }

  /**
   * Advances the countdown by one frame.
   *
   * @param deltaSeconds frame delta in seconds; zero, negative and non-finite values are ignored
   * @return the new rest page exactly when this call rotated the loop once, otherwise empty
   */
  public Optional<Page> tick(double deltaSeconds) {
    if (!Double.isFinite(deltaSeconds) || deltaSeconds <= 0.0) {
      return Optional.empty();
    }
    elapsedSeconds += deltaSeconds;
    if (elapsedSeconds + THRESHOLD_EPSILON_SECONDS < INTERVAL_SECONDS) {
      return Optional.empty();
    }
    // Excess after a long stall is discarded so one tick can never skip several pages.
    elapsedSeconds = 0.0;
    page = page == Page.WELCOME ? Page.HALL_OF_FAME : Page.WELCOME;
    return Optional.of(page);
  }

  @Override
  public String toString() {
    return "AttractCycle{page=" + page + ", elapsed=" + elapsedSeconds + '}';
  }
}
