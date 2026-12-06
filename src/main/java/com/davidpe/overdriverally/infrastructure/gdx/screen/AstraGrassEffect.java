package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.effect.GrassTrail;
import com.davidpe.overdriverally.domain.player.Astra;

/**
 * LibGDX adapter for {@link GrassTrail}. It owns no native resource: Stage1Screen supplies its
 * already-owned ShapeRenderer. Persistent motes and transient particles are drawn in world space
 * after terrain and before Astra, so both stay fixed to the track while the camera follows.
 */
final class AstraGrassEffect {

  private static final Color MOTE_COLOR = new Color(0.22f, 0.16f, 0.08f, 1f);
  private static final Color PARTICLE_COLOR = new Color(0.56f, 0.72f, 0.25f, 1f);

  private final GrassTrail trail = new GrassTrail();

  void update(float deltaSeconds, int grassMask, Astra.Snapshot snapshot) {
    if (snapshot == null) {
      trail.clear();
      return;
    }
    trail.update(deltaSeconds, grassMask, snapshot.x(), snapshot.y(), snapshot.headingDegrees(),
        snapshot.speed());
  }

  void drawWorldPass(GL20 gl, ShapeRenderer shapes, OrthographicCamera camera) {
    if (trail.moteCount() == 0 && trail.particleCount() == 0) return;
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
        for (int index = 0; index < trail.moteCount(); index++) {
          GrassTrail.Mote mote = trail.mote(index);
          shapes.setColor(MOTE_COLOR.r, MOTE_COLOR.g, MOTE_COLOR.b, mote.alpha());
          shapes.circle(mote.x(), mote.y(), mote.radius(), 8);
        }
        for (int index = 0; index < trail.particleCount(); index++) {
          GrassTrail.Particle particle = trail.particle(index);
          shapes.setColor(PARTICLE_COLOR.r, PARTICLE_COLOR.g, PARTICLE_COLOR.b, particle.alpha());
          shapes.circle(particle.x(), particle.y(), particle.radius(), 7);
        }
      } finally {
        shapes.setColor(red, green, blue, alpha);
      }
    } finally {
      shapes.end();
      if (!blendWasEnabled) gl.glDisable(GL20.GL_BLEND);
    }
  }

  void reset() { trail.clear(); }
  int moteCount() { return trail.moteCount(); }
  int particleCount() { return trail.particleCount(); }
  GrassTrail.Mote mote(int index) { return trail.mote(index); }
}
