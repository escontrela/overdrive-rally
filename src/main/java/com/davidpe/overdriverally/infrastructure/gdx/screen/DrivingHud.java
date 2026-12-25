package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.player.FuelTank;
import com.davidpe.overdriverally.domain.player.Slipstream;

/**
 * Presentation-only circular driving HUD. TrackScreen owns the supplied resources and supplies
 * sampled vehicle state and flags; this component has no session, input, audio, or physics access.
 */
final class DrivingHud {
  private static final Color PANEL = new Color(0.025f, 0.035f, 0.05f, 0.48f);
  private static final Color TEXT = new Color(1f, 1f, 1f, 0.98f);
  private static final Color SUBTEXT = new Color(1f, 1f, 1f, 0.98f);
  private static final Color OUTLINE = new Color(0.96f, 0.98f, 1f, 0.72f);
  private static final Color RPM_LOW = new Color(0f, 0.95f, 0.97f, 1f);
  private static final Color RPM_AMBER = new Color(1f, 0.68f, 0.18f, 0.98f);
  private static final Color RPM_RED = new Color(1f, 0.19f, 0.12f, 1f);
  private static final Color RPM_RED_IDLE = new Color(0.55f, 0.27f, 0.25f, 0.55f);
  private static final Color BRAKE = new Color(1f, 0.12f, 0.10f, 1f);
  private static final Color STABILITY_OFF = new Color(0.52f, 0.56f, 0.60f, 1f);

  private final Color meterColor = new Color();
  private final GlyphLayout layout = new GlyphLayout();
  private final StringBuilder speedText = new StringBuilder(16);
  private final StringBuilder gearText = new StringBuilder(8);
  private final StringBuilder rpmText = new StringBuilder(16);
  private final StringBuilder fuelText = new StringBuilder(16);
  private final StringBuilder draftText = new StringBuilder(16);
  private int displayedSpeed = Integer.MIN_VALUE;
  private int displayedGear = Integer.MIN_VALUE;
  private int displayedRpm = Integer.MIN_VALUE;

  void draw(ShapeRenderer shapes, SpriteBatch batch, Matrix4 projection, BitmapFont font,
      float worldSpeed, EngineTransmission.Snapshot engineSnapshot, FuelTank.Snapshot fuel,
      boolean stabilityEnabled, boolean slipWarningLit, boolean ghostVisible,
      boolean handbrakeHeld, Slipstream.Snapshot draft) {
    float rpm = fuel.empty() ? 0f : engineSnapshot.rpm();
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.setProjectionMatrix(projection);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(PANEL);
    shapes.circle(Stage1HudLayout.CENTER_X, Stage1HudLayout.CENTER_Y,
        Stage1HudLayout.DIAMETER / 2f, 64);
    drawEngineMeter(shapes, rpm);
    drawFuelMeter(shapes, fuel);
    if(draft.charge() > .001f) drawDraftMeter(shapes,draft);
    shapes.end();
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(OUTLINE);
    shapes.circle(Stage1HudLayout.CENTER_X, Stage1HudLayout.CENTER_Y,
        Stage1HudLayout.DIAMETER / 2f, 96);
    shapes.end();
    Gdx.gl.glDisable(GL20.GL_BLEND);

    CharSequence speed = speedLabel(worldSpeed);
    CharSequence gear = gearLabel(engineSnapshot);
    CharSequence rpmText = rpmLabel(rpm);
    batch.begin();
    font.getData().setScale(0.42f);
    centered(batch, font, speed, Stage1HudLayout.CENTER_X, Stage1HudLayout.SPEED_BASELINE, TEXT);
    font.getData().setScale(0.15f);
    centered(batch, font, "km/h", Stage1HudLayout.CENTER_X, Stage1HudLayout.UNIT_BASELINE, SUBTEXT);
    font.getData().setScale(0.12f);
    centered(batch, font, "(T)", Stage1HudLayout.STABILITY_X, Stage1HudLayout.STABILITY_BASELINE,
        stabilityEnabled ? TEXT : (slipWarningLit ? RPM_AMBER : STABILITY_OFF));
    centered(batch, font, "(G)", Stage1HudLayout.GHOST_X, Stage1HudLayout.STABILITY_BASELINE,
        ghostVisible ? TEXT : STABILITY_OFF);
    font.getData().setScale(0.20f);
    centered(batch, font, gear, Stage1HudLayout.GEAR_X, Stage1HudLayout.GEAR_BASELINE,
        handbrakeHeld ? BRAKE : TEXT);
    font.getData().setScale(0.12f);
    centered(batch, font, "A", Stage1HudLayout.GEAR_X, Stage1HudLayout.MODE_BASELINE, SUBTEXT);
    centered(batch, font, "(P)", Stage1HudLayout.HANDBRAKE_X,
        Stage1HudLayout.HANDBRAKE_BASELINE, handbrakeHeld ? BRAKE : STABILITY_OFF);
    font.getData().setScale(0.12f);
    centered(batch, font, rpmText, Stage1HudLayout.CENTER_X, Stage1HudLayout.RPM_BASELINE,
        rpm >= EngineTransmission.REDLINE_RPM ? RPM_RED : TEXT);
    font.getData().setScale(0.12f);
    centered(batch, font, fuelLabel(fuel), Stage1HudLayout.CENTER_X - 2f,
        Stage1HudLayout.FUEL_BASELINE, fuelColor(fuel));
    if(draft.charge() > .001f) {
      draftText.setLength(0);
      draftText.append("DRAFT +").append(Math.round(draft.bonusKmh())).append(" km/h");
      font.getData().setScale(.15f);
      centered(batch,font,draftText,Stage1HudLayout.CENTER_X,
          Stage1HudLayout.BOTTOM+Stage1HudLayout.DIAMETER+26f,
          draft.inWake()?RPM_LOW:RPM_AMBER);
    }
    batch.end();
  }

  /** Small transient badge above the dial; no rival telemetry and no change at zero charge. */
  private void drawDraftMeter(ShapeRenderer shapes, Slipstream.Snapshot draft) {
    float x=Stage1HudLayout.LEFT,y=Stage1HudLayout.BOTTOM+Stage1HudLayout.DIAMETER+6f;
    shapes.setColor(PANEL);
    shapes.rect(x,y,Stage1HudLayout.DIAMETER,25f);
    shapes.setColor(STABILITY_OFF);
    shapes.rect(x+9,y+3,Stage1HudLayout.DIAMETER-18,3);
    shapes.setColor(draft.inWake()?RPM_LOW:RPM_AMBER);
    shapes.rect(x+9,y+3,(Stage1HudLayout.DIAMETER-18)*draft.charge(),3);
  }

  /** A separate right-hand arc in the existing dial, leaving the RPM arc and main readout intact. */
  private void drawFuelMeter(ShapeRenderer shapes, FuelTank.Snapshot fuel) {
    double fraction = fuel.fraction();
    for (int i = 0; i < 10; i++) {
      float a = -62f + i * 8.5f;
      float b = a + 5.5f;
      shapes.setColor(fraction >= (i + 1) / 10.0 ? fuelColor(fuel) : STABILITY_OFF);
      float radius = Stage1HudLayout.ARC_RADIUS;
      shapes.rectLine(Stage1HudLayout.CENTER_X + radius * MathUtils.cosDeg(a),
          Stage1HudLayout.CENTER_Y + radius * MathUtils.sinDeg(a),
          Stage1HudLayout.CENTER_X + radius * MathUtils.cosDeg(b),
          Stage1HudLayout.CENTER_Y + radius * MathUtils.sinDeg(b), 3.4f);
    }
  }

  private Color fuelColor(FuelTank.Snapshot fuel) {
    if (fuel.empty()) return RPM_RED;
    if (fuel.inReserve()) return RPM_AMBER;
    return RPM_LOW;
  }

  private CharSequence fuelLabel(FuelTank.Snapshot fuel) {
    fuelText.setLength(0);
    if (fuel.infinite()) return fuelText.append("FUEL INF");
    if (fuel.empty()) return fuelText.append("FUEL EMPTY");
    if (fuel.inReserve()) return fuelText.append("RES ").append((int) Math.ceil(fuel.fraction() * 100)).append('%');
    return fuelText.append("FUEL ").append((int) Math.ceil(fuel.fraction() * 100)).append('%');
  }

  /** Speed value only; the smaller unit is drawn beneath it. */
  private CharSequence speedLabel(float worldSpeed) {
    int kmh = Stage1HudReadout.speedKmh(worldSpeed);
    if (kmh != displayedSpeed) {
      displayedSpeed = kmh;
      speedText.setLength(0);
      speedText.append(kmh);
    }
    return speedText;
  }

  /**
   * Gear and RPM are taken from the same interpolated snapshot sent to audio. The reusable text
   * buffer changes only when the integer values shown to the player change.
   */
  private CharSequence gearLabel(EngineTransmission.Snapshot snapshot) {
    if (snapshot.reverse()) {
      if (displayedGear != -1) {
        displayedGear = -1;
        gearText.setLength(0);
        gearText.append('R');
      }
      return gearText;
    }
    int gear = snapshot.shifting() ? snapshot.shiftToGear() : snapshot.gear();
    if (gear != displayedGear) {
      displayedGear = gear;
      gearText.setLength(0);
      gearText.append(gear);
    }
    return gearText;
  }

  private CharSequence rpmLabel(float currentRpm) {
    int rpm = Math.round(currentRpm);
    if (rpm != displayedRpm) {
      displayedRpm = rpm;
      rpmText.setLength(0);
      if (rpm >= 1_000 && rpm < 10_000) {
        rpmText.append(rpm / 1_000).append('.');
        int remainder = rpm % 1_000;
        if (remainder < 100) rpmText.append('0');
        if (remainder < 10) rpmText.append('0');
        rpmText.append(remainder);
      } else {
        rpmText.append(rpm);
      }
      rpmText.append(" RPM");
    }
    return rpmText;
  }

  private void drawEngineMeter(ShapeRenderer shapes, float rpm) {
    float progress = EngineHudMeter.progress(rpm);
    float redline = EngineHudMeter.redlineStart();
    drawMeterArc(shapes, 0f, redline, STABILITY_OFF);
    drawMeterArc(shapes, redline, 1f, RPM_RED_IDLE);
    for (int i = 0; i < 96; i++) {
      float from = i / 96f;
      if (from >= progress) break;
      float to = Math.min(progress, (i + 1f) / 96f);
      if (from >= redline) meterColor.set(RPM_RED);
      else if (from < 0.45f) meterColor.set(RPM_LOW);
      else meterColor.set(RPM_LOW).lerp(RPM_AMBER,
          (from - 0.45f) / Math.max(0.01f, redline - 0.45f));
      drawMeterArc(shapes, from, to, meterColor);
    }
  }

  private void drawMeterArc(ShapeRenderer shapes, float from, float to, Color color) {
    shapes.setColor(color);
    int count = Math.max(1, (int) Math.ceil((to - from) * 96));
    for (int i = 0; i < count; i++) {
      float a = Stage1HudLayout.ARC_START_DEGREES + Stage1HudLayout.ARC_SWEEP_DEGREES
          * (from + (to - from) * i / count);
      float b = Stage1HudLayout.ARC_START_DEGREES + Stage1HudLayout.ARC_SWEEP_DEGREES
          * (from + (to - from) * (i + 1) / count);
      float ax = Stage1HudLayout.CENTER_X + Stage1HudLayout.ARC_RADIUS * MathUtils.cosDeg(a);
      float ay = Stage1HudLayout.CENTER_Y + Stage1HudLayout.ARC_RADIUS * MathUtils.sinDeg(a);
      float bx = Stage1HudLayout.CENTER_X + Stage1HudLayout.ARC_RADIUS * MathUtils.cosDeg(b);
      float by = Stage1HudLayout.CENTER_Y + Stage1HudLayout.ARC_RADIUS * MathUtils.sinDeg(b);
      shapes.rectLine(ax, ay, bx, by, 3.4f);
      shapes.circle(ax, ay, 1.7f, 8);
      if (i == count - 1) shapes.circle(bx, by, 1.7f, 8);
    }
  }

  private void centered(SpriteBatch batch, BitmapFont font, CharSequence text,
      float centerX, float centerY, Color color) {
    font.setColor(color);
    layout.setText(font, text);
    float x = centerX - layout.width / 2f;
    float y = centerY + layout.height / 2f;
    font.draw(batch, layout, x, y);
    font.draw(batch, layout, x + 0.30f, y);
  }
}
