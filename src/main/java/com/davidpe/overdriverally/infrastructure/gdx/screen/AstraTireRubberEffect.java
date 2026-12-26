package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.effect.TireRubberTrail;
import com.davidpe.overdriverally.domain.effect.GroundMarkPool;
import com.davidpe.overdriverally.application.ImpactCue;
import com.davidpe.overdriverally.domain.player.Astra;

/** World-space LibGDX adapter for the shared rubber/bodywork mark pool. */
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
        for (int index = 0; index < trail.capacity(); index++) {
          GroundMarkPool.Particle particle = trail.slot(index);
          if(!particle.active())continue;
          if(particle.kind()==GroundMarkPool.Kind.RUBBER) {
            shapes.setColor(particle.shade(), particle.shade(), particle.shade(), particle.alpha());
            shapes.circle(particle.x(), particle.y(), particle.radius(), 6);
          } else drawFragment(shapes,particle);
        }
      } finally {
        shapes.setColor(oldR, oldG, oldB, oldA);
      }
    } finally {
      shapes.end();
      if (!blendWasEnabled) gl.glDisable(GL20.GL_BLEND);
    }
  }

  private static void drawFragment(ShapeRenderer shapes, GroundMarkPool.Particle p) {
    float x=p.x(),y=p.y(),r=p.radius();
    float ux=(float)Math.cos(p.angle()),uy=(float)Math.sin(p.angle());
    float ax=x+ux*r,ay=y+uy*r;
    float bx=x-ux*r*.75f-uy*r*.62f,by=y-uy*r*.75f+ux*r*.62f;
    float cx=x-ux*r*.25f+uy*r*.75f,cy=y-uy*r*.25f-ux*r*.75f;
    float rgbR=((p.rgb()>>16)&255)/255f,rgbG=((p.rgb()>>8)&255)/255f,rgbB=(p.rgb()&255)/255f;
    // Ground shadow and a narrow exposed edge keep dark liveries visible on asphalt.
    shapes.setColor(.08f,.08f,.08f,p.alpha()*.65f);
    shapes.triangle(ax+.8f,ay-.8f,bx+.8f,by-.8f,cx+.8f,cy-.8f);
    shapes.setColor(rgbR*p.shade(),rgbG*p.shade(),rgbB*p.shade(),p.alpha());
    shapes.triangle(ax,ay,bx,by,cx,cy);
    shapes.setColor(rgbR*.55f+.45f,rgbG*.55f+.45f,rgbB*.55f+.45f,p.alpha()*.85f);
    shapes.triangle(ax,ay,bx,by,x,y);
  }

  void emitImpactFragments(ImpactCue cue,ImpactCue.Source source,int rgb) {
    trail.emitFragments(cue.x(),cue.y(),source.velocityX(),source.velocityY(),
        source.deltaVelocityX(),source.deltaVelocityY(),cue.strength(),rgb);
  }

  void reset() { trail.clear(); }
  int particleCount() { return trail.particleCount(); }
  GroundMarkPool.Particle particle(int index) { return trail.particle(index); }
}
