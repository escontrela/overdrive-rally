package com.davidpe.overdriverally.infrastructure.gdx.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.minimap.ClosedTrackPath;
import com.davidpe.overdriverally.domain.minimap.MinimapProjection;
import java.nio.IntBuffer;
import java.util.Objects;

/**
 * Screen-space minimap widget for any closed circuit path.
 *
 * <p><b>Generic UI.</b> This class knows only the {@link ClosedTrackPath} contract and primitive
 * vehicle pose values. It does not import or name Practice Track, Stage 1, the world camera or any
 * concrete circuit. The same instance accepts another geometry through {@link #setPath} without
 * being replaced.
 *
 * <p><b>Placement and projection.</b> The minimap region is anchored to the upper-right corner of the
 * HUD viewport. Path and marker share one {@link MinimapProjection}: uniform scale, centered, with
 * padding, so a 4:3 or 16:9 HUD keeps the whole closed loop visible and undeformed. Only the circuit
 * silhouette and the directional marker are drawn: the background is fully transparent and there is
 * no frame or border, so the gameplay view stays visible behind the minimap.
 *
 * <p><b>Stroke.</b> The white silhouette is built from filled segment quads with round joins, so its
 * thickness is visible on every GL profile. It does not depend on {@code glLineWidth}, which core
 * profiles commonly clamp to one pixel, and therefore never mutates that GL state.
 *
 * <p><b>Optional spur (OVE-146).</b> A circuit with a parallel route (pit lane) can attach a
 * secondary open polyline via {@link #setSpurPath}: it is drawn thinner and dimmer with the same
 * uniform projection, so the main loop keeps its scale and the vehicle marker stays unique. Spur
 * points are expected inside the main path bounds; the projection itself never changes.
 *
 * <p><b>Lifecycle and per-frame cost.</b> The widget owns exactly one {@link ShapeRenderer}; it is
 * sized for the current path, including the filled stroke and joins, and disposed once in {@link
 * #dispose()}. Rendering reads primitive coordinates and reuses static colors, an {@link IntBuffer}
 * for GL blend state and the projection fields; it creates no objects or arrays per frame. The
 * previous blend enable state and blend factors are restored after drawing.
 */
public final class TrackMinimap implements Disposable {
  public static final float PANEL_WIDTH = 184f;
  public static final float PANEL_HEIGHT = 136f;
  public static final float EDGE_MARGIN = 18f;
  public static final float PATH_PADDING = 11f;

  private static final float MARKER_TIP = 7f;
  private static final float MARKER_BASE = 5f;
  private static final float MARKER_HALF_WIDTH = 4f;
  private static final float TRACK_STROKE_WIDTH = 2.5f;
  private static final float TRACK_STROKE_RADIUS = TRACK_STROKE_WIDTH * 0.5f;
  private static final int TRACK_JOIN_SEGMENTS = 8;
  // ShapeRenderer.rectLine reserves eight vertices even though it emits six.
  private static final int VERTICES_PER_SEGMENT = 8;
  private static final int VERTICES_PER_JOIN = TRACK_JOIN_SEGMENTS * 3 + 3;
  private static final int VERTICES_PER_MARKER = 3;
  private static final int VERTEX_HEADROOM = 32;
  private static final float MIN_SEGMENT_LENGTH_SQUARED = 1e-8f;
  private static final int MINIMUM_SHAPE_VERTICES = 128;

  private static final float SPUR_STROKE_WIDTH = 1.4f;
  private static final float SPUR_STROKE_RADIUS = SPUR_STROKE_WIDTH * 0.5f;
  private static final int SPUR_JOIN_SEGMENTS = 6;
  private static final int VERTICES_PER_SPUR_JOIN = SPUR_JOIN_SEGMENTS * 3 + 3;

  private static final Color TRACK_COLOR = new Color(1f, 1f, 1f, 0.96f);
  private static final Color SPUR_COLOR = new Color(1f, 1f, 1f, 0.55f);
  private static final Color MARKER_COLOR = new Color(1f, 0.66f, 0.2f, 1f);
  private static final Color RIVAL_MARKER_COLOR = new Color(0.12f, 0.92f, 1f, 1f);

  private final IntBuffer blendFunctions = BufferUtils.newIntBuffer(4);
  private ShapeRenderer shapes;
  private int shapeCapacity;
  private MinimapProjection projection;
  private ClosedTrackPath path;
  /** Optional open spur polyline (parallel route), or null when the circuit has none. */
  private ClosedTrackPath spurPath;
  private float viewportWidth;
  private float viewportHeight;
  private float panelX;
  private float panelY;
  private float vehicleX;
  private float vehicleY;
  private float headingDegrees;
  private float rivalX;
  private float rivalY;
  private boolean rivalVisible;
  private boolean disposed;

  public TrackMinimap(ClosedTrackPath path, float viewportWidth, float viewportHeight) {
    this.path = Objects.requireNonNull(path, "path");
    validateViewport(viewportWidth, viewportHeight);
    this.viewportWidth = viewportWidth;
    this.viewportHeight = viewportHeight;
    this.panelX = viewportWidth - EDGE_MARGIN - PANEL_WIDTH;
    this.panelY = viewportHeight - EDGE_MARGIN - PANEL_HEIGHT;
    this.projection = new MinimapProjection(path.bounds());
    layoutProjection();
    this.shapeCapacity = capacityVertices(path.pointCount());
    this.shapes = new ShapeRenderer(shapeCapacity);
  }

  /** Replaces geometry without replacing the widget; capacity grows only when a layout needs it. */
  public void setPath(ClosedTrackPath path) {
    ensureActive();
    ClosedTrackPath replacement = Objects.requireNonNull(path, "path");
    ensureShapeCapacity(capacityVertices(replacement.pointCount()) + spurCapacity(spurPath));
    this.path = replacement;
    this.projection = new MinimapProjection(replacement.bounds());
    layoutProjection();
  }

  /**
   * Attaches (or, with {@code null}, detaches) an open secondary polyline — e.g. a pit-lane
   * centreline — drawn under the marker with the unchanged main projection. Points are drawn in
   * order without a closing segment and are expected inside the main path bounds.
   */
  public void setSpurPath(ClosedTrackPath spur) {
    ensureActive();
    this.spurPath = spur;
    ensureShapeCapacity(capacityVertices(path.pointCount()) + spurCapacity(spur));
  }

  /** True while a secondary spur polyline is attached. */
  public boolean hasSpurPath() {
    return spurPath != null;
  }

  private java.util.List<com.davidpe.overdriverally.domain.track.TrackPoint> raceMarkers = java.util.List.of();
  public void setRaceMarkers(java.util.List<com.davidpe.overdriverally.domain.track.TrackPoint> markers) {
    raceMarkers=java.util.List.copyOf(markers);
  }

  /** Updates pose primitives directly; callers pass the shared visual snapshot without allocation. */
  public void updateVehicle(float x, float y, float headingDegrees) {
    ensureActive();
    if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(headingDegrees)) {
      throw new IllegalArgumentException("Minimap vehicle state must be finite");
    }
    this.vehicleX = x;
    this.vehicleY = y;
    this.headingDegrees = headingDegrees;
  }

  /** Resizes the HUD coordinate area and keeps the minimap anchored to its upper-right corner. */
  public void resize(float viewportWidth, float viewportHeight) {
    ensureActive();
    validateViewport(viewportWidth, viewportHeight);
    this.viewportWidth = viewportWidth;
    this.viewportHeight = viewportHeight;
    this.panelX = viewportWidth - EDGE_MARGIN - PANEL_WIDTH;
    this.panelY = viewportHeight - EDGE_MARGIN - PANEL_HEIGHT;
    layoutProjection();
  }

  /** Renders in HUD/world-up coordinates; no window, camera, or track-specific globals are read. */
  public void render(OrthographicCamera hudCamera) {
    ensureActive();
    Objects.requireNonNull(hudCamera, "hudCamera");
    boolean blendWasEnabled = Gdx.gl.glIsEnabled(GL20.GL_BLEND);
    Gdx.gl.glGetIntegerv(GL20.GL_BLEND_SRC_RGB, blendFunctions);
    Gdx.gl.glGetIntegerv(GL20.GL_BLEND_DST_RGB, blendFunctions.position(1));
    Gdx.gl.glGetIntegerv(GL20.GL_BLEND_SRC_ALPHA, blendFunctions.position(2));
    Gdx.gl.glGetIntegerv(GL20.GL_BLEND_DST_ALPHA, blendFunctions.position(3));
    blendFunctions.position(0);
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    try {
      shapes.setProjectionMatrix(hudCamera.combined);
      shapes.begin(ShapeRenderer.ShapeType.Filled);
      shapes.setColor(TRACK_COLOR);
      int points = path.pointCount();
      for (int i = 0; i < points; i++) {
        int next = i + 1 == points ? 0 : i + 1;
        float x1 = projection.projectX(path.pointX(i));
        float y1 = projection.projectY(path.pointY(i));
        float x2 = projection.projectX(path.pointX(next));
        float y2 = projection.projectY(path.pointY(next));
        shapes.circle(x1, y1, TRACK_STROKE_RADIUS, TRACK_JOIN_SEGMENTS);
        float dx = x2 - x1;
        float dy = y2 - y1;
        if (dx * dx + dy * dy > MIN_SEGMENT_LENGTH_SQUARED) {
          shapes.rectLine(x1, y1, x2, y2, TRACK_STROKE_WIDTH);
        }
      }
      if (spurPath != null) {
        shapes.setColor(SPUR_COLOR);
        drawSpur();
      }
      shapes.setColor(MARKER_COLOR);
      drawVehicleMarker();
      if (rivalVisible) {
        shapes.setColor(RIVAL_MARKER_COLOR);
        drawRivalMarker();
      }
      shapes.setColor(RIVAL_MARKER_COLOR);
      for (var marker : raceMarkers) drawRivalMarker(marker.x(), marker.y(), 3.8f);
      shapes.end();
    } finally {
      if (shapes.isDrawing()) {
        shapes.end();
      }
      Gdx.gl.glBlendFuncSeparate(blendFunctions.get(0), blendFunctions.get(1),
          blendFunctions.get(2), blendFunctions.get(3));
      if (!blendWasEnabled) {
        Gdx.gl.glDisable(GL20.GL_BLEND);
      }
    }
  }

  public float panelX() { return panelX; }
  public float panelY() { return panelY; }
  public float viewportWidth() { return viewportWidth; }
  public float viewportHeight() { return viewportHeight; }
  public float vehicleX() { return vehicleX; }
  public float vehicleY() { return vehicleY; }
  public float headingDegrees() { return headingDegrees; }
  /** Updates the always-visible rival marker independently of camera visibility. */
  public void updateRival(float x, float y) {
    ensureActive();
    if (!Float.isFinite(x) || !Float.isFinite(y)) {
      throw new IllegalArgumentException("Minimap rival state must be finite");
    }
    rivalX = x;
    rivalY = y;
    rivalVisible = true;
  }

  public void clearRival() { ensureActive(); rivalVisible = false; }
  public boolean rivalVisible() { return rivalVisible; }
  public float rivalX() { return rivalX; }
  public float rivalY() { return rivalY; }
  public float projectedRivalX() { return projection.projectX(rivalX); }
  public float projectedRivalY() { return projection.projectY(rivalY); }
  public float projectedVehicleX() { return projection.projectX(vehicleX); }
  public float projectedVehicleY() { return projection.projectY(vehicleY); }
  public float projectedX(float worldX) { return projection.projectX(worldX); }
  public float projectedY(float worldY) { return projection.projectY(worldY); }

  @Override
  public void dispose() {
    if (!disposed) {
      disposed = true;
      shapes.dispose();
    }
  }

  /** Open spur polyline (no closing segment) just under the vehicle marker. */
  private void drawSpur() {
    int points = spurPath.pointCount();
    for (int i = 0; i + 1 < points; i++) {
      float x1 = projection.projectX(spurPath.pointX(i));
      float y1 = projection.projectY(spurPath.pointY(i));
      float x2 = projection.projectX(spurPath.pointX(i + 1));
      float y2 = projection.projectY(spurPath.pointY(i + 1));
      shapes.circle(x1, y1, SPUR_STROKE_RADIUS, SPUR_JOIN_SEGMENTS);
      float dx = x2 - x1;
      float dy = y2 - y1;
      if (dx * dx + dy * dy > MIN_SEGMENT_LENGTH_SQUARED) {
        shapes.rectLine(x1, y1, x2, y2, SPUR_STROKE_WIDTH);
      }
    }
    if (points > 0) {
      shapes.circle(projection.projectX(spurPath.pointX(points - 1)),
          projection.projectY(spurPath.pointY(points - 1)), SPUR_STROKE_RADIUS,
          SPUR_JOIN_SEGMENTS);
    }
  }

  private void drawVehicleMarker() {
    float x = projection.projectX(vehicleX);
    float y = projection.projectY(vehicleY);
    float forwardX = MinimapProjection.headingForwardX(headingDegrees);
    float forwardY = MinimapProjection.headingForwardY(headingDegrees);
    float rightX = forwardY;
    float rightY = -forwardX;
    float tipX = x + forwardX * MARKER_TIP;
    float tipY = y + forwardY * MARKER_TIP;
    float baseX = x - forwardX * MARKER_BASE;
    float baseY = y - forwardY * MARKER_BASE;
    shapes.triangle(tipX, tipY,
        baseX + rightX * MARKER_HALF_WIDTH, baseY + rightY * MARKER_HALF_WIDTH,
        baseX - rightX * MARKER_HALF_WIDTH, baseY - rightY * MARKER_HALF_WIDTH);
  }

  /** Cyan diamond distinguishes the rival from the player's heading triangle. */
  private void drawRivalMarker() {
    drawRivalMarker(rivalX,rivalY,5.5f);
  }
  private void drawRivalMarker(float worldX,float worldY,float radius) {
    float x = projection.projectX(worldX);
    float y = projection.projectY(worldY);
    shapes.triangle(x, y + radius, x + radius, y, x, y - radius);
    shapes.triangle(x, y + radius, x - radius, y, x, y - radius);
    shapes.circle(x, y, 1.15f, 8);
  }

  private void layoutProjection() {
    projection.layout(panelX, panelY, PANEL_WIDTH, PANEL_HEIGHT, PATH_PADDING);
  }

  private void ensureShapeCapacity(int requiredVertices) {
    if (requiredVertices <= shapeCapacity) {
      return;
    }
    ShapeRenderer replacement = new ShapeRenderer(requiredVertices);
    shapes.dispose();
    shapes = replacement;
    shapeCapacity = requiredVertices;
  }

  private void ensureActive() {
    if (disposed) {
      throw new IllegalStateException("Minimap has been disposed");
    }
  }

  private static int capacityVertices(int pointCount) {
    long verticesPerPoint = VERTICES_PER_SEGMENT + VERTICES_PER_JOIN;
    long required = (long) pointCount * verticesPerPoint + VERTICES_PER_MARKER + VERTEX_HEADROOM;
    if (required > Integer.MAX_VALUE) {
      throw new IllegalArgumentException("Minimap path has too many points");
    }
    return (int) Math.max(MINIMUM_SHAPE_VERTICES, required);
  }

  private static int spurCapacity(ClosedTrackPath spur) {
    if (spur == null) {
      return 0;
    }
    long required = (long) spur.pointCount() * (VERTICES_PER_SEGMENT + VERTICES_PER_SPUR_JOIN)
        + VERTEX_HEADROOM;
    if (required > Integer.MAX_VALUE) {
      throw new IllegalArgumentException("Minimap spur has too many points");
    }
    return (int) required;
  }

  private static void validateViewport(float viewportWidth, float viewportHeight) {
    if (!Float.isFinite(viewportWidth) || !Float.isFinite(viewportHeight)
        || viewportWidth < PANEL_WIDTH + EDGE_MARGIN * 2f
        || viewportHeight < PANEL_HEIGHT + EDGE_MARGIN * 2f) {
      throw new IllegalArgumentException("Minimap viewport is too small or non-finite");
    }
  }
}
