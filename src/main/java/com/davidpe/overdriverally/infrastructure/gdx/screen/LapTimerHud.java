package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.davidpe.overdriverally.domain.race.LapTimer;

/** Reusable, resource-free timing panel. Borrows renderer/font and restores the font state. */
final class LapTimerHud {
  private static final Color PANEL = new Color(0.025f, 0.035f, 0.05f, 0.48f);
  private static final Color BORDER = new Color(0.96f, 0.98f, 1f, 0.72f);
  private static final Color CURRENT_ACCENT = new Color(0.94f, 0.97f, 1f, 0.95f);
  private static final Color LAST_ACCENT = new Color(0.22f, 0.72f, 1f, 0.95f);
  private static final Color BEST_ACCENT = new Color(1f, 0.68f, 0.18f, 0.95f);
  private static final Color BLINK_DIM = new Color(1f, 1f, 1f, 0.30f);
  private static final float BLINK_SECONDS = 1.5f;
  private final GlyphLayout layout = new GlyphLayout();
  private final StringBuilder current = new StringBuilder(20);
  private final StringBuilder last = new StringBuilder(20);
  private final StringBuilder best = new StringBuilder(20);
  private final StringBuilder difference = new StringBuilder(16);
  private final Color savedColor = new Color();
  private int completed;
  private double previousBest = Double.NaN;
  private boolean previousInvalid;
  private float lastPulse;
  private float bestPulse;

  void draw(LapTimer timer, float delta, SpriteBatch batch, ShapeRenderer shapes,
      BitmapFont font, float x, float top) {
    lastPulse = Math.max(0f, lastPulse - delta);
    bestPulse = Math.max(0f, bestPulse - delta);
    boolean invalid = timer.lastLapInvalid();
    if (completed != timer.completedLaps() || invalid != previousInvalid) {
      completed = timer.completedLaps();
      previousInvalid = invalid;
      lastPulse = BLINK_SECONDS;
      if (Double.compare(previousBest, timer.bestSeconds()) != 0) bestPulse = BLINK_SECONDS;
      previousBest = timer.bestSeconds();
    }
    float height = 76f;
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.setProjectionMatrix(batch.getProjectionMatrix());
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    float y = top - height, w = 170f, r = 7f;
    shapes.rect(x + r, y, w - 2 * r, height);
    shapes.rect(x, y + r, r, height - 2 * r);
    shapes.rect(x + w - r, y + r, r, height - 2 * r);
    shapes.arc(x + r, y + r, r, 180, 90, 10);
    shapes.arc(x + w - r, y + r, r, 270, 90, 10);
    shapes.arc(x + w - r, top - r, r, 0, 90, 10);
    shapes.arc(x + r, top - r, r, 90, 90, 10);
    shapes.setColor(CURRENT_ACCENT);
    shapes.rect(x + 10f, top - 23f, 2f, 12f);
    shapes.setColor(LAST_ACCENT);
    shapes.rect(x + 10f, top - 43f, 2f, 12f);
    shapes.setColor(BEST_ACCENT);
    shapes.rect(x + 10f, top - 63f, 2f, 12f);
    shapes.end();
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(BORDER);
    shapes.line(x + r, y, x + w - r, y);
    shapes.line(x + r, top, x + w - r, top);
    shapes.line(x, y + r, x, top - r);
    shapes.line(x + w, y + r, x + w, top - r);
    for (int corner = 0; corner < 4; corner++) {
      float cx = corner == 0 || corner == 3 ? x + r : x + w - r;
      float cy = corner < 2 ? y + r : top - r;
      for (int i = 0; i < 10; i++) {
        float a = 180 + corner * 90 + i * 9;
        shapes.line(cx + r * MathUtils.cosDeg(a), cy + r * MathUtils.sinDeg(a),
            cx + r * MathUtils.cosDeg(a + 9), cy + r * MathUtils.sinDeg(a + 9));
      }
    }
    shapes.end();
    Gdx.gl.glDisable(GL20.GL_BLEND);
    float sx = font.getData().scaleX, sy = font.getData().scaleY;
    savedColor.set(font.getColor());
    LapTimeFormat.append(current, timer.currentSeconds());
    batch.begin();
    text(batch, font, "CURRENT", x + 19, top - 11, 0.65f, Color.WHITE);
    text(batch, font, current, x + 73, top - 11, 0.88f, Color.WHITE);
    boolean hasValidLap = completed > 0;
    if (hasValidLap && !invalid) {
      LapTimeFormat.append(last, timer.lastSeconds());
      LapTimeFormat.append(best, timer.bestSeconds());
      appendDifference(difference, timer.lastSeconds() - timer.bestSeconds());
    } else {
      last.setLength(0);
      last.append(invalid ? "ERROR" : "--");
      if (hasValidLap) {
        LapTimeFormat.append(best, timer.bestSeconds());
      } else {
        best.setLength(0);
        best.append("--");
      }
      difference.setLength(0);
    }
    text(batch, font, "LAST", x + 19, top - 32, 0.65f, Color.WHITE);
    text(batch, font, last, x + 73, top - 32, 0.77f, blinkColor(lastPulse));
    if (hasValidLap && !invalid) {
      text(batch, font, difference, x + 123, top - 32, 0.62f, blinkColor(lastPulse));
    }
    text(batch, font, "BEST", x + 19, top - 52, 0.65f, Color.WHITE);
    text(batch, font, best, x + 73, top - 52, 0.77f, blinkColor(bestPulse));
    batch.end();
    font.getData().setScale(sx, sy);
    font.setColor(savedColor);
  }

  /** A short series of brightness dips, then a steady white value. */
  private Color blinkColor(float remaining) {
    return remaining > 0f && ((int) ((BLINK_SECONDS - remaining) / 0.15f) % 2 == 1)
        ? BLINK_DIM : Color.WHITE;
  }

  private void appendDifference(StringBuilder target, double seconds) {
    long millis = Math.round(Math.abs(seconds) * 1000d);
    target.setLength(0);
    target.append('(').append(seconds > 0 ? '+' : seconds < 0 ? '\u2212' : '\u00b1');
    if (millis >= 60_000) target.append(millis / 60_000).append(':');
    long remainder = millis % 60_000;
    if (remainder / 1000 < 10) target.append('0');
    target.append(remainder / 1000).append('.');
    long ms = remainder % 1000;
    if (ms < 100) target.append('0');
    if (ms < 10) target.append('0');
    target.append(ms).append(')');
  }

  private void text(SpriteBatch batch, BitmapFont font, CharSequence value, float x, float y, float scale, Color color) {
    font.getData().setScale(scale);
    font.setColor(color);
    layout.setText(font, value);
    font.draw(batch, layout, x, y);
    font.draw(batch, layout, x + 0.30f, y);
  }
}
