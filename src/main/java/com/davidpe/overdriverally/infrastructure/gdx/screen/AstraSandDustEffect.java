package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.effect.SandDustTrail;
import com.davidpe.overdriverally.domain.player.Astra;

/**
 * LibGDX adapter for {@link SandDustTrail} (OVE-141). It owns no native resource: Stage1Screen
 * supplies its already-owned {@link ShapeRenderer}. Puffs are drawn in world space after the
 * terrain and before the car (above the grass marks, below the engine smoke), so the yellow
 * cloud stays fixed to the sand while the camera follows.
 *
 * <p>Emission needs only real sand-wheel contact plus real motion: unlike the engine smoke it
 * does not require throttle, so coasting, braking and reversing on sand all raise dust, while a
 * stopped car raises nothing. Existing puffs keep fading after the car leaves the sand.
 */
final class AstraSandDustEffect {

  /**
   * Warm tan dust, deliberately a shade darker than the light sand texture so the cloud stays
   * legible against the band it was kicked from (checked in the OVE-139 GL evidence).
   */
  static final Color DUST_COLOR = new Color(0.74f, 0.56f, 0.30f, 1f);

  private final SandDustTrail trail = new SandDustTrail();

  void update(float deltaSeconds, int sandMask, Astra.Snapshot snapshot) {
    if (snapshot == null) {
      trail.clear();
      return;
    }
    trail.update(deltaSeconds, sandMask, snapshot.x(), snapshot.y(), snapshot.headingDegrees(),
        snapshot.speed());
  }

  void drawWorldPass(GL20 gl, ShapeRenderer shapes, OrthographicCamera camera) {
    if (shapes == null || camera == null) {
      throw new IllegalArgumentException("Shape renderer and camera are required");
    }
    if (!trail.hasPuffs()) {
      return;
    }
    shapes.setProjectionMatrix(camera.combined);
    boolean blendWasEnabled = gl.glIsEnabled(GL20.GL_BLEND);
    gl.glEnable(GL20.GL_BLEND);
    gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      Color previous = shapes.getColor();
      float red = previous.r;
      float green = previous.g;
      float blue = previous.b;
      float alpha = previous.a;
      try {
        for (int index = 0; index < trail.puffCount(); index++) {
          SandDustTrail.Puff puff = trail.puff(index);
          float puffAlpha = puff.alpha();
          if (puffAlpha <= 0f) {
            continue;
          }
          shapes.setColor(DUST_COLOR.r, DUST_COLOR.g, DUST_COLOR.b, puffAlpha);
          shapes.circle(puff.x(), puff.y(), puff.radius(), 10);
        }
      } finally {
        shapes.setColor(red, green, blue, alpha);
      }
    } finally {
      // Flush queued vertices while blending is still enabled.
      shapes.end();
      if (!blendWasEnabled) {
        gl.glDisable(GL20.GL_BLEND);
      }
    }
  }

  /** Drops every puff immediately; used when leaving Stage 1 or starting a new session. */
  void reset() {
    trail.clear();
  }

  /** True while the trail holds drawable, not yet dissipated puffs. */
  boolean hasPuffs() {
    return trail.hasPuffs();
  }

  /** Number of drawable puffs; zero once the cloud has fully dissipated. */
  int puffCount() {
    return trail.puffCount();
  }

  /** One live puff, oldest first; exposed for diagnostics without opening a GL pass. */
  SandDustTrail.Puff puff(int index) {
    return trail.puff(index);
  }
}
