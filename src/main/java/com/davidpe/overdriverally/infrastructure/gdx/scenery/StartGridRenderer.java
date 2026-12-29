package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.BufferUtils;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import com.davidpe.overdriverally.domain.track.StartGridLayout;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Cached world scenery: paint/shadow below vehicles, elevated start panel above them.
 * Uses the screen's existing shape renderer and only reads the session's immutable signal.
 */
public final class StartGridRenderer {
  private static final Color WHITE_PAINT = new Color(.90f, .92f, .90f, 1f);
  private static final Color YELLOW_PAINT = new Color(1f, .80f, .13f, 1f);
  private static final Color SHADOW = new Color(.04f, .06f, .09f, .29f);
  private static final Color FOOTING = new Color(.28f, .31f, .34f, 1f);
  private static final Color STEEL = new Color(.13f, .19f, .28f, 1f);
  private static final Color EDGE = new Color(.34f, .40f, .47f, 1f);
  private static final Color TRIM = new Color(.10f, .52f, .68f, 1f);
  private static final Color HOUSING = new Color(.035f, .05f, .075f, 1f);


  private final List<Quad> ground;
  private final List<Quad> overhead;
  private final List<TrackPoint> lamps;
  private final Aabb bounds;
  private final IntBuffer blendState = BufferUtils.newIntBuffer(4);

  public StartGridRenderer(Optional<StartGridLayout> layout) {
    List<Quad> paint = new ArrayList<>();
    List<Quad> beam = new ArrayList<>();
    List<TrackPoint> lenses = new ArrayList<>();
    if (layout.isPresent()) {
      StartGridLayout grid = layout.get();
      for (StartGridLayout.Slot slot : grid.slots()) appendSlot(paint, slot);
      appendGantry(paint, beam, lenses, grid);
    }
    ground = List.copyOf(paint);
    overhead = List.copyOf(beam);
    lamps = List.copyOf(lenses);
    Aabb combined = null;
    for (Quad quad : ground) combined = combined == null ? quad.bounds() : combined.union(quad.bounds());
    for (Quad quad : overhead) combined = combined == null ? quad.bounds() : combined.union(quad.bounds());
    bounds = combined;
  }

  private static void appendSlot(List<Quad> out, StartGridLayout.Slot slot) {
    var frame = slot.frame();
    float a = StartGridLayout.SLOT_LENGTH / 2f, d = StartGridLayout.SLOT_WIDTH / 2f;
    float w = 3.5f;
    // Open forward, rectangular U outline, with a separate front-wheel alignment stripe.
    rect(out, frame, -a, -d, -a + w, d, WHITE_PAINT);
    rect(out, frame, -a, -d, a - 13f, -d + w, WHITE_PAINT);
    rect(out, frame, -a, d - w, a - 13f, d, WHITE_PAINT);
    float stripe = slot.position() == 1 ? d : 13f;
    rect(out, frame, a - 10f, -stripe, a - 6f, stripe, YELLOW_PAINT);
  }

  private static void appendGantry(List<Quad> ground, List<Quad> top,
      List<TrackPoint> lamps, StartGridLayout grid) {
    var frame = grid.gantry();
    float span = grid.supportHalfSpan();
    // Offset shadow falls behind the beam, never on top of a vehicle. Footings are well outside
    // the asphalt and its kerbs, and this artwork does not create physical track obstacles.
    rect(ground, frame, -43f, -span - 12f, -20f, span + 17f, SHADOW);
    for (int sign : new int[]{-1, 1}) {
      float d = sign * span;
      rect(ground, frame, -18f, d - 9f, 18f, d + 9f, FOOTING);
      rect(ground, frame, -15f, d - 6f, 15f, d + 6f, STEEL);
    }
    rect(top, frame, -10f, -span - 9f, 10f, span + 9f, STEEL);
    rect(top, frame, 7f, -span - 9f, 10f, span + 9f, EDGE);
    rect(top, frame, -7f, -span - 5f, -3f, span + 5f, TRIM);
    // Five large recessed lenses, distinct from the beam so both on and off states read at zoom.
    rect(top, frame, -14f, -57f, 14f, 57f, HOUSING);
    rect(top, frame, 11f, -55f, 14f, 55f, EDGE);
    for (int index = 0; index < StartLightSignal.LAMP_COUNT; index++) {
      lamps.add(frame.point(0f, (index - 2) * 21f));
    }
  }

  /** Paint and the transparent projected shadow are beneath the moving cars. */
  public void drawGround(ShapeRenderer shapes, OrthographicCamera camera) {
    if (!visible(camera)) return;
    GL20 gl = Gdx.gl;
    boolean enabled = gl.glIsEnabled(GL20.GL_BLEND);
    int srcRgb = read(gl, GL20.GL_BLEND_SRC_RGB), dstRgb = read(gl, GL20.GL_BLEND_DST_RGB);
    int srcAlpha = read(gl, GL20.GL_BLEND_SRC_ALPHA), dstAlpha = read(gl, GL20.GL_BLEND_DST_ALPHA);
    gl.glEnable(GL20.GL_BLEND);
    gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    try {
      draw(shapes, camera, ground, null);
    } finally {
      gl.glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
      if (!enabled) gl.glDisable(GL20.GL_BLEND);
    }
  }

  /** Only the thin overhead beam can briefly occlude a passing car; the start stripe stays clear. */
  public void drawOverhead(ShapeRenderer shapes, OrthographicCamera camera, StartLightSignal signal) {
    if (!visible(camera)) return;
    draw(shapes, camera, overhead, signal);
  }

  /** True only when all five lenses (not just some grid paint) fit the world viewport. */
  public boolean signalFullyVisible(OrthographicCamera camera) {
    return signalFullyVisible(camera.position.x, camera.position.y,
        camera.viewportWidth * camera.zoom / 2f, camera.viewportHeight * camera.zoom / 2f);
  }

  public boolean signalFullyVisible(float x, float y, float halfWidth, float halfHeight) {
    return !lamps.isEmpty() && lamps.stream().allMatch(lens ->
        Math.abs(lens.x() - x) + StartSignalRenderer.RIM_RADIUS <= halfWidth
            && Math.abs(lens.y() - y) + StartSignalRenderer.RIM_RADIUS <= halfHeight);
  }

  /** Lit lenses are emitters, not surfaces lit by the night compositor. */
  public void drawNightEmitters(ShapeRenderer shapes, OrthographicCamera camera, StartLightSignal signal) {
    if (!visible(camera) || signal.litCount() == 0) return;
    shapes.setProjectionMatrix(camera.combined);
    Color old = shapes.getColor();
    float r = old.r, g = old.g, b = old.b, a = old.a;
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      for (int i = 0; i < signal.litCount() && i < lamps.size(); i++) {
        TrackPoint lens = lamps.get(i);
        StartSignalRenderer.drawLitLens(shapes, lens.x(), lens.y(), signal);
      }
    } finally {
      shapes.end();
      shapes.setColor(r, g, b, a);
    }
  }

  /** Same authoritative lens count and palette as the physical signal; no HUD repeat. */
  public void emitBloom(SelectiveBloom bloom,StartLightSignal signal) {
    for(int i=0;i<signal.litCount() && i<lamps.size();i++) {
      TrackPoint lens=lamps.get(i);
      bloom.emitter(lens.x(),lens.y(),16f,StartSignalRenderer.litColor(signal),.9f);
    }
  }

  private int read(GL20 gl, int pname) {
    blendState.clear();
    gl.glGetIntegerv(pname, blendState);
    return blendState.get(0);
  }

  private boolean visible(OrthographicCamera camera) {
    if (bounds == null) return false;
    float w = camera.viewportWidth * camera.zoom / 2f;
    float h = camera.viewportHeight * camera.zoom / 2f;
    return bounds.maxX() >= camera.position.x - w && bounds.minX() <= camera.position.x + w
        && bounds.maxY() >= camera.position.y - h && bounds.minY() <= camera.position.y + h;
  }

  private void draw(ShapeRenderer shapes, OrthographicCamera camera, List<Quad> quads,
      StartLightSignal signal) {
    shapes.setProjectionMatrix(camera.combined);
    Color old = shapes.getColor();
    float r = old.r, g = old.g, b = old.b, a = old.a;
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    try {
      for (int i = 0; i < quads.size(); i++) quads.get(i).draw(shapes);
      if (signal != null) {
        for (int i = 0; i < lamps.size(); i++) {
          TrackPoint lens = lamps.get(i);
          StartSignalRenderer.drawLens(shapes, lens.x(), lens.y(), signal, i);
        }
      }
    } finally {
      shapes.end();
      shapes.setColor(r, g, b, a);
    }
  }

  private static void rect(List<Quad> out, StartGridLayout.Frame frame, float a0, float d0,
      float a1, float d1, Color color) {
    out.add(new Quad(frame.point(a0, d0), frame.point(a1, d0),
        frame.point(a1, d1), frame.point(a0, d1), color));
  }

  private record Quad(TrackPoint p0, TrackPoint p1, TrackPoint p2, TrackPoint p3, Color color) {
    void draw(ShapeRenderer shapes) {
      shapes.setColor(color);
      shapes.triangle(p0.x(), p0.y(), p1.x(), p1.y(), p2.x(), p2.y());
      shapes.triangle(p0.x(), p0.y(), p2.x(), p2.y(), p3.x(), p3.y());
    }
    Aabb bounds() {
      return new Aabb(Math.min(Math.min(p0.x(), p1.x()), Math.min(p2.x(), p3.x())),
          Math.min(Math.min(p0.y(), p1.y()), Math.min(p2.y(), p3.y())),
          Math.max(Math.max(p0.x(), p1.x()), Math.max(p2.x(), p3.x())),
          Math.max(Math.max(p0.y(), p1.y()), Math.max(p2.y(), p3.y())));
    }
  }
}
