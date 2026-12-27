package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.ImpactCue;
import com.davidpe.overdriverally.domain.effect.TireRubberTrail;
import com.davidpe.overdriverally.domain.effect.TireSlipFeedback;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.TerrainMaterial;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Presentation per physical rival; existing bounded trail adapters, no copy of tyre physics.
 * Slip and wheel surfaces come exclusively from the authoritative participant snapshot.
 * Rubber and smoke never imply damage, create an impulse or alter the HUD. */
final class RivalSlideEffects {
  private static final class Effects {
    final AstraSmokeEffect smoke;
    final AstraTireRubberEffect rubber = new AstraTireRubberEffect();
    final AstraSandDustEffect sand;
    final AstraGrassEffect grass = new AstraGrassEffect();

    Effects(AstraSpriteLayout layout, TerrainMaterial.DustColor dustColor) {
      smoke = new AstraSmokeEffect(layout);
      sand = new AstraSandDustEffect(dustColor);
    }

    void update(float dt, TrackSession.RivalEffectView view) {
      var pose = view.pose();
      boolean slipping = TireSlipFeedback.isSlipping(pose.rearSlipRatio(), pose.slipAngle(), pose.speed());
      boolean drifting = TireRubberTrail.isDrifting(pose.speed(), pose.lateralSpeed(), pose.slipAngle());
      smoke.update(dt, slipping, pose);
      rubber.update(dt, slipping || drifting, view.grassMask(), pose);
      sand.update(dt, view.sandMask(), pose);
      grass.update(dt, view.grassMask() & ~view.sandMask(), pose);
    }

    void draw(GL20 gl, ShapeRenderer shapes, OrthographicCamera camera) {
      grass.drawWorldPass(gl, shapes, camera);
      sand.drawWorldPass(gl, shapes, camera);
      rubber.drawWorldPass(gl, shapes, camera);
      smoke.drawWorldPass(gl, shapes, camera);
    }
  }

  private final Map<String, Effects> active = new LinkedHashMap<>();
  private final TerrainMaterial.DustColor dustColor;

  RivalSlideEffects() {
    this(TerrainMaterial.SAND_DUST);
  }

  RivalSlideEffects(TerrainMaterial.DustColor dustColor) {
    this.dustColor = java.util.Objects.requireNonNull(dustColor);
  }

  void update(float dt, List<TrackSession.RivalEffectView> views,
      Function<String, AstraSpriteLayout> layout) {
    active.keySet().removeIf(id -> views.stream().noneMatch(view -> view.id().equals(id)));
    for (var view : views) {
      active.computeIfAbsent(view.id(), id -> new Effects(layout.apply(id), dustColor)).update(dt, view);
    }
  }

  void draw(GL20 gl, ShapeRenderer shapes, OrthographicCamera camera) {
    for (Effects effects : active.values()) effects.draw(gl, shapes, camera);
  }

  void emitImpactFragments(ImpactCue cue,ImpactCue.Source source,int rgb) {
    Effects effects=active.get(source.driverId());
    if(effects!=null)effects.rubber.emitImpactFragments(cue,source,rgb);
  }
  int groundMarkCount(String id) { return active.containsKey(id)?active.get(id).rubber.particleCount():0; }
  com.davidpe.overdriverally.domain.effect.GroundMarkPool.Particle groundMark(String id,int index) {
    return active.get(id).rubber.particle(index);
  }

  void reset() { active.clear(); }
  boolean emitting(String id) { return active.containsKey(id) && active.get(id).smoke.isEmitting(); }
  int smokeSamples(String id) { return active.containsKey(id) ? active.get(id).smoke.sampleCount() : 0; }
  TerrainMaterial.DustColor sandDustColor(String id) { return active.get(id).sand.dustColor(); }
  int sandPuffs(String id) { return active.containsKey(id) ? active.get(id).sand.puffCount() : 0; }
}
