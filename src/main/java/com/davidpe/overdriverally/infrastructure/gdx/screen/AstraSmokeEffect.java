package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.effect.SmokeTrail;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.DrivingTuning;

/**
 * Graphical adapter for {@link SmokeTrail}: draws the world-space puffs the rally car left behind
 * while the engine was really moving it, in a bounded alpha-blended pass under the car.
 *
 * <p>It owns no native resource (no texture, shader or framebuffer), so it neither implements {@code
 * Disposable} nor adds fictitious cleanup: the owning screen passes its own {@link ShapeRenderer} and
 * the world camera of the frame. Emission is read from the held {@link DrivingActions} and the car's
 * real speed: only engine thrust with actual displacement emits, which excludes releasing the
 * throttle, braking, the handbrake, a paused/focus-lost session (input neutralized) and a stopped
 * car. The signal is a presentation trigger, never a physics rule: an existing trail keeps fading
 * when the trigger stops.
 *
 * <p>The emission point is the car's visible centre displaced aft along the current heading by half
 * the visible car length, so it works for every steering pose and both camera modes. Puffs are
 * stored in world coordinates by the model and therefore never follow the car or rotate with the
 * camera after they are emitted.
 */
final class AstraSmokeEffect {

  /** Soft light-grey smoke; the model supplies the per-puff alpha. */
  static final Color SMOKE_COLOR = new Color(0.90f, 0.92f, 0.94f, 1f);

  private final SmokeTrail trail = new SmokeTrail();
  /** Distance from the car's visible centre to the rear emission point, world units. */
  private final float tailAftWorld;
  /** Reused emission point, so updating allocates nothing per frame. */
  private final Tail tail = new Tail();

  AstraSmokeEffect(AstraSpriteLayout layout) {
    if (layout == null) {
      throw new IllegalArgumentException("Astra sprite layout is required");
    }
    this.tailAftWorld = 0.5f * layout.visibleLengthWorld(Astra.SteeringPose.STRAIGHT);
  }

  /**
   * True only while the engine is applying thrust and the car is really moving. Releasing the
   * throttle, braking, the handbrake or a neutralized (paused/focus-lost) input sample stop the
   * emission; a stopped car also stops it even if throttle is still held.
   */
  static boolean isEmitting(DrivingActions actions, float speed) {
    return actions != null
        && actions.throttle() > 0f
        && actions.brake() == 0f
        && !actions.handbrake()
        && speed > DrivingTuning.REST_EPSILON;
  }

  /**
   * Ages the trail with this frame's slice and extends it while {@code emitting}. The emission point
   * is recomputed from the current snapshot so the trail follows the drawn car.
   */
  void update(float deltaSeconds, boolean emitting, Astra.Snapshot snapshot) {
    if (snapshot == null) {
      trail.clear();
      return;
    }
    tailPoint(snapshot, tailAftWorld, tail);
    trail.update(deltaSeconds, emitting, tail.x, tail.y);
  }

  /**
   * World position from which smoke leaves the car: the visible centre displaced aft along the
   * heading by {@code aftWorld}. The heading uses {@code forward=(sin, cos)}, the same convention as
   * the car's movement, so the point follows the car in either camera mode.
   */
  static void tailPoint(Astra.Snapshot snapshot, float aftWorld, Tail out) {
    if (snapshot == null || out == null) {
      throw new IllegalArgumentException("Snapshot and destination tail are required");
    }
    double radians = Math.toRadians(snapshot.headingDegrees());
    float forwardX = (float) Math.sin(radians);
    float forwardY = (float) Math.cos(radians);
    out.x = snapshot.x() - forwardX * aftWorld;
    out.y = snapshot.y() - forwardY * aftWorld;
  }

  /**
   * Draws every live puff into its own isolated alpha-blended {@code Filled} session, with the world
   * projection of the camera that draws this frame. The session is opened and flushed inside the
   * blend scope, so alpha is composited and the previous GL blend flag is restored only after the
   * vertices reached the GPU. Callers must not have another {@link ShapeRenderer} batch open;
   * {@code Stage1Screen} calls it after the terrain and before the car batch.
   */
  void drawWorldPass(GL20 gl, ShapeRenderer shapes, OrthographicCamera camera) {
    if (shapes == null || camera == null) {
      throw new IllegalArgumentException("Shape renderer and camera are required");
    }
    if (!trail.hasSamples()) {
      return;
    }
    shapes.setProjectionMatrix(camera.combined);
    boolean blendWasEnabled = gl.glIsEnabled(GL20.GL_BLEND);
    gl.glEnable(GL20.GL_BLEND);
    gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      draw(shapes);
    } finally {
      // Flush queued vertices while blending is still enabled.
      shapes.end();
      if (!blendWasEnabled) {
        gl.glDisable(GL20.GL_BLEND);
      }
    }
  }

  /** Emits the puffs into an already open {@code Filled} session and restores the renderer colour. */
  private void draw(ShapeRenderer shapes) {
    Color previous = shapes.getColor();
    float red = previous.r;
    float green = previous.g;
    float blue = previous.b;
    float alpha = previous.a;
    try {
      for (int index = 0; index < trail.sampleCount(); index++) {
        SmokeTrail.Sample sample = trail.sample(index);
        float sampleAlpha = sample.alpha();
        if (sampleAlpha <= 0f) {
          continue;
        }
        shapes.setColor(SMOKE_COLOR.r, SMOKE_COLOR.g, SMOKE_COLOR.b, sampleAlpha);
        shapes.circle(sample.x(), sample.y(), sample.radius());
      }
    } finally {
      shapes.setColor(red, green, blue, alpha);
    }
  }

  /** Drops every puff immediately; used when leaving Stage 1 or starting a new session. */
  void reset() {
    trail.clear();
  }

  /** True while the trail holds drawable, not yet expired puffs. */
  boolean hasSamples() {
    return trail.hasSamples();
  }

  /** Number of drawable puffs; zero once the trail has fully faded. */
  int sampleCount() {
    return trail.sampleCount();
  }

  /** One live puff, oldest first; exposed for diagnostics without opening a GL pass. */
  SmokeTrail.Sample sample(int index) {
    return trail.sample(index);
  }

  /** True while the caller is still emitting inside one continuous acceleration. */
  boolean isEmitting() {
    return trail.isEmitting();
  }

  /** Mutable world-space emission point; reused by the update path so it allocates nothing. */
  static final class Tail {
    private float x;
    private float y;

    float x() {
      return x;
    }

    float y() {
      return y;
    }
  }
}
