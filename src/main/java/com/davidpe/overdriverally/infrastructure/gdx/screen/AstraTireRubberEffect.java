package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.effect.TireRubberTrail;
import com.davidpe.overdriverally.domain.player.Astra;

/** World-space LibGDX adapter for the bounded tire-rubber particle pool. */
final class AstraTireRubberEffect {

  private final TireRubberTrail trail = new TireRubberTrail();

  void update(float deltaSeconds, boolean brakingActive, int grassMask, Astra.Snapshot snapshot) {
    if (snapshot == null) {
      trail.clear();
      return;
    }
    trail.update(deltaSeconds, brakingActive, grassMask, snapshot.x(), snapshot.y(),
        snapshot.headingDegrees(), snapshot.speed());
  }

  void drawWorldPass(GL20 gl, ShapeRenderer shapes, OrthographicCamera camera) {
    if (trail.particleCount() == 0) return;
    shapes.setProjectionMatrix(camera.combined);
    boolean blendWasEnabled = gl.glIsEnabled(GL20.GL_BLEND);
    gl.glEnable(GL20.GL_BLEND);
    gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      float oldR = shapes.getColor().r;
      float oldG = shapes.getColor().g;
      float oldB = shapes.getColor().b;
      float oldA = shapes.getColor().a;
      try {
        for (int index = 0; index < trail.particleCount(); index++) {
          TireRubberTrail.Particle particle = trail.particle(index);
          shapes.setColor(particle.shade(), particle.shade(), particle.shade(), particle.alpha());
          shapes.circle(particle.x(), particle.y(), particle.radius(), 6);
        }
      } finally {
        shapes.setColor(oldR, oldG, oldB, oldA);
      }
    } finally {
      shapes.end();
      if (!blendWasEnabled) gl.glDisable(GL20.GL_BLEND);
    }
  }

  void reset() { trail.clear(); }
  int particleCount() { return trail.particleCount(); }
  TireRubberTrail.Particle particle(int index) { return trail.particle(index); }
}
