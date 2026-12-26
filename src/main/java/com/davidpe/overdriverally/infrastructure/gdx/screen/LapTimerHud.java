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
import com.davidpe.overdriverally.domain.race.LapProgress;
import com.davidpe.overdriverally.domain.race.SectorTiming;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.application.race.RaceLeaderboard;
import java.util.List;

/** Reusable, resource-free timing panel. Borrows renderer/font and restores the font state. */
final class LapTimerHud {
  private static final Color PANEL = new Color(0.025f, 0.035f, 0.05f, 0.48f);
  private static final Color BORDER = new Color(0.96f, 0.98f, 1f, 0.72f);
  private static final Color LAPS_ACCENT = new Color(0.35f, 0.88f, 1f, 1f);
  private static final Color CURRENT_ACCENT = new Color(0.94f, 0.97f, 1f, 0.95f);
  private static final Color LAST_ACCENT = new Color(0.22f, 0.72f, 1f, 0.95f);
  private static final Color BEST_ACCENT = new Color(1f, 0.68f, 0.18f, 0.95f);
  private static final Color BLINK_DIM = new Color(1f, 1f, 1f, 0.30f);
  static final Color SECTOR_IMPROVEMENT = new Color(0.35f, 1f, 0.50f, 0.98f);
  private static final float BLINK_SECONDS = 1.5f;
  private static final float PANEL_WIDTH = 170f;
  private static final float PANEL_HEIGHT = 148f;
  private static final float PANEL_RADIUS = 7f;
  private static final float SECTOR_FIRST_ROW_OFFSET = 94f;
  private static final float SECTOR_ROW_SPACING = 19f;
  private static final float COMPETITION_ROW_OFFSET = 151f;
  private static final float RACE_PHASE_OFFSET = SECTOR_FIRST_ROW_OFFSET;
  private static final int LEADERBOARD_COLUMNS = 2;
  private static final float LEADERBOARD_ROW_HEIGHT = 20f;
  private static final float LEADERBOARD_COLUMN_WIDTH = 75f;
  private static final float RACE_BOTTOM_PADDING = 17f;

  private final GlyphLayout layout = new GlyphLayout();
  private final StringBuilder gapText = new StringBuilder(20);
  private final StringBuilder positionText = new StringBuilder(12);
  private final StringBuilder leaderboardText = new StringBuilder(12);
  private static final Color BEHIND = Color.valueOf("ff8875");
  private final StringBuilder lapProgress = new StringBuilder(24);
  private final StringBuilder current = new StringBuilder(20);
  private final StringBuilder last = new StringBuilder(20);
  private final StringBuilder best = new StringBuilder(20);
  private final StringBuilder difference = new StringBuilder(16);
  private final StringBuilder sector1 = new StringBuilder(20);
  private final StringBuilder sector2 = new StringBuilder(20);
  private final StringBuilder sector3 = new StringBuilder(20);
  private final Color savedColor = new Color();
  private int completed;
  private double previousBest = Double.NaN;
  private boolean previousInvalid;
  private float lastPulse;
  private float bestPulse;

  void draw(LapProgress progress, LapTimer timer, SectorTiming sectors, float delta, SpriteBatch batch,
      ShapeRenderer shapes, BitmapFont font, float x, float top) {
    draw(progress, timer, sectors, delta, batch, shapes, font, x, top, false, Double.NaN);
  }

  void draw(LapProgress progress, LapTimer timer, SectorTiming sectors, float delta, SpriteBatch batch,
      ShapeRenderer shapes, BitmapFont font, float x, float top, boolean showGap, double gap) {
    draw(progress, timer, sectors, delta, batch, shapes, font, x, top, showGap, gap, null, List.of());
  }

  void draw(LapProgress progress, LapTimer timer, SectorTiming sectors, float delta, SpriteBatch batch,
      ShapeRenderer shapes, BitmapFont font, float x, float top, boolean showGap, double gap,
      RaceScore.Phase racePhase, List<RaceLeaderboard.Entry> leaderboard) {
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
    boolean showRacePosition = !showsSectors(racePhase);
    float height = showRacePosition ? racePanelHeight(leaderboard.size()) : panelHeight(showGap);
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.setProjectionMatrix(batch.getProjectionMatrix());
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    float y = top - height, w = PANEL_WIDTH, r = PANEL_RADIUS;
    shapes.rect(x + r, y, w - 2 * r, height);
    shapes.rect(x, y + r, r, height - 2 * r);
    shapes.rect(x + w - r, y + r, r, height - 2 * r);
    shapes.arc(x + r, y + r, r, 180, 90, 10);
    shapes.arc(x + w - r, y + r, r, 270, 90, 10);
    shapes.arc(x + w - r, top - r, r, 0, 90, 10);
    shapes.arc(x + r, top - r, r, 90, 90, 10);
    shapes.setColor(LAPS_ACCENT);
    shapes.rect(x + 10f, top - 23f, 2f, 12f);
    shapes.setColor(CURRENT_ACCENT);
    shapes.rect(x + 10f, top - 43f, 2f, 12f);
    shapes.setColor(LAST_ACCENT);
    shapes.rect(x + 10f, top - 63f, 2f, 12f);
    shapes.setColor(BEST_ACCENT);
    shapes.rect(x + 10f, top - 83f, 2f, 12f);
    if (showRacePosition || showGap) {
      shapes.setColor(showRacePosition ? BEST_ACCENT : gapColor(gap));
      float baseline = showRacePosition ? racePhaseBaseline(top) : competitionBaseline(top);
      shapes.rect(x + 10f, baseline - 8f, 2f, 12f);
    }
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
    appendLapProgress(lapProgress, progress);
    text(batch, font, "LAPS", x + 19, top - 11, 0.65f, Color.WHITE);
    text(batch, font, lapProgress, x + 73, top - 11, 0.88f, LAPS_ACCENT);
    text(batch, font, "CURRENT", x + 19, top - 31, 0.65f, Color.WHITE);
    text(batch, font, current, x + 73, top - 31, 0.88f, Color.WHITE);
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
    text(batch, font, "LAST", x + 19, top - 52, 0.65f, Color.WHITE);
    text(batch, font, last, x + 73, top - 52, 0.77f, blinkColor(lastPulse));
    if (hasValidLap && !invalid) {
      text(batch, font, difference, x + 123, top - 52, 0.62f, blinkColor(lastPulse));
    }
    text(batch, font, "BEST", x + 19, top - 72, 0.65f, Color.WHITE);
    text(batch, font, best, x + 73, top - 72, 0.77f, blinkColor(bestPulse));

    if (showsSectors(racePhase)) {
      appendSectorValue(sector1, sectors, 0);
      appendSectorValue(sector2, sectors, 1);
      appendSectorValue(sector3, sectors, 2);
      text(batch, font, "S1", x + 19, sectorBaseline(top, 0), 0.65f, Color.WHITE);
      text(batch, font, sector1, x + 73, sectorBaseline(top, 0), 0.77f, sectorColor(sectors, 0));
      text(batch, font, "S2", x + 19, sectorBaseline(top, 1), 0.65f, Color.WHITE);
      text(batch, font, sector2, x + 73, sectorBaseline(top, 1), 0.77f, sectorColor(sectors, 1));
      text(batch, font, "S3", x + 19, sectorBaseline(top, 2), 0.65f, Color.WHITE);
      text(batch, font, sector3, x + 73, sectorBaseline(top, 2), 0.77f, sectorColor(sectors, 2));
    }
    if (showRacePosition) {
      int racePosition = leaderboard.stream().filter(RaceLeaderboard.Entry::player)
          .mapToInt(RaceLeaderboard.Entry::position).findFirst().orElse(0);
      appendRacePosition(positionText, racePosition, leaderboard.size());
      text(batch, font, racePhase.name(), x + 19, racePhaseBaseline(top), 0.65f, Color.WHITE);
      text(batch, font, positionText, x + 100, racePhaseBaseline(top), 0.88f, LAPS_ACCENT);
      for (int i = 0; i < leaderboard.size(); i++) {
        var entry = leaderboard.get(i);
        appendLeaderboardEntry(leaderboardText, entry);
        text(batch, font, leaderboardText, leaderboardX(x, i), leaderboardBaseline(top, i),
            0.77f, entry.player() ? LAPS_ACCENT : Color.WHITE);
      }
    } else if (showGap) {
      appendGap(gapText, gap);
      text(batch, font, "GAP", x + 19, competitionBaseline(top), 0.65f, Color.WHITE);
      text(batch, font, gapText, x + 73, competitionBaseline(top), 0.88f, gapColor(gap));
    }
    batch.end();
    font.getData().setScale(sx, sy);
    font.setColor(savedColor);
  }

  /** Formatting only; the session supplies the numerator and denominator. */
  static void appendLapProgress(StringBuilder target, LapProgress progress) {
    target.setLength(0);
    target.append(progress.completed()).append('/').append(progress.total());
  }

  /** Fills the reusable buffer with the completed, current or unavailable sector value. */
  static void appendSectorValue(StringBuilder target, SectorTiming sectors, int sector) {
    target.setLength(0);
    if (!sectors.lapActive()) {
      target.append("--");
      return;
    }
    double completed = sectors.completedSeconds(sector);
    if (Double.isFinite(completed)) {
      LapTimeFormat.append(target, completed);
    } else if (sectors.activeSector() == sector) {
      LapTimeFormat.append(target, sectors.currentSeconds());
    } else {
      target.append("--");
    }
  }

  /** Green only for a completed sector strictly faster than that sector's session best. */
  static Color sectorColor(SectorTiming sectors, int sector) {
    return sectors.improved(sector) ? SECTOR_IMPROVEMENT : Color.WHITE;
  }

  static float panelWidth() { return PANEL_WIDTH; }
  static float panelHeight() { return PANEL_HEIGHT; }
  static float panelHeight(boolean competitionRow) { return PANEL_HEIGHT + (competitionRow ? 20f : 0f); }

  static float competitionBaseline(float top) { return top - COMPETITION_ROW_OFFSET; }

  /** Race and qualifying use the live standings in place of sector rows. Timing is still recorded. */
  static boolean showsSectors(RaceScore.Phase racePhase) { return racePhase == null; }

  static float racePhaseBaseline(float top) { return top - RACE_PHASE_OFFSET; }

  static float racePanelHeight(int participants) {
    return RACE_PHASE_OFFSET + ((participants + LEADERBOARD_COLUMNS - 1) / LEADERBOARD_COLUMNS)
        * LEADERBOARD_ROW_HEIGHT + RACE_BOTTOM_PADDING;
  }

  static float leaderboardBaseline(float top, int index) {
    return racePhaseBaseline(top) - (1 + index / LEADERBOARD_COLUMNS) * LEADERBOARD_ROW_HEIGHT;
  }

  static float leaderboardX(float x, int index) {
    return x + 19f + (index % LEADERBOARD_COLUMNS) * LEADERBOARD_COLUMN_WIDTH;
  }

  static void appendLeaderboardEntry(StringBuilder target, RaceLeaderboard.Entry entry) {
    target.setLength(0);
    target.append(entry.position()).append(' ').append(entry.code());
  }

  static void appendRacePosition(StringBuilder target, int position, int fieldSize) {
    target.setLength(0);
    target.append('P').append(position).append('/').append(fieldSize);
  }

  static Color gapColor(double gap) {
    if (!Double.isFinite(gap) || Math.abs(gap) < 0.0005) return LAPS_ACCENT;
    return gap < 0 ? SECTOR_IMPROVEMENT : BEHIND;
  }

  static void appendGap(StringBuilder target, double seconds) {
    target.setLength(0);
    if (!Double.isFinite(seconds)) { target.append("--"); return; }
    long millis = Math.round(Math.abs(seconds) * 1000);
    if (millis != 0) target.append(seconds < 0 ? '-' : '+');
    if (millis >= 60_000) {
      target.append(millis / 60_000).append(':');
      if (millis / 1000 % 60 < 10) target.append('0');
      target.append(millis / 1000 % 60);
    } else target.append(millis / 1000);
    target.append('.');
    long fraction = millis % 1000;
    if (fraction < 100) target.append('0');
    if (fraction < 10) target.append('0');
    target.append(fraction).append('s');
  }
  static int sectorRowCount() { return SectorTiming.SECTOR_COUNT; }

  static float sectorBaseline(float top, int sector) {
    if (sector < 0 || sector >= SectorTiming.SECTOR_COUNT) {
      throw new IndexOutOfBoundsException("Sector row: " + sector);
    }
    return top - SECTOR_FIRST_ROW_OFFSET - sector * SECTOR_ROW_SPACING;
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
