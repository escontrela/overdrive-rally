package com.davidpe.overdriverally.infrastructure.gdx;

/**
 * OVE-12 in-memory world-camera zoom levels for Stage 1; OVE-148 adds {@link #EXTREMA_LEJANA}.
 *
 * <p>Six bounded levels ordered from closest to farthest: {@link #CERCANA} (1.0),
 * {@link #MEDIA} (1.125), {@link #LEJANA} (1.25), {@link #ULTRA_LEJANA} (1.375) and
 * {@link #EXTREMA_LEJANA} (1.5), plus {@link #ULTRA_EXTREMA} (2.5) for a wider overview. The
 * {@link #zoomFactor()} multiplies the world camera's view; it never modifies the world, the car
 * position or any model.
 *
 * <p>This is a small presentation enum. It is <b>not</b> a race-domain concept and <b>not</b> a HUD
 * zoom. There is no static global instance; session selection lives in a single
 * {@link CameraDistanceState} owned by the composition root ({@code ScreenFactory}). The default
 * level is {@link #CERCANA}. The selected level is persisted as a Settings preference (by enum
 * name, through {@code CameraDistanceSettingsStore}) and kept in sync between Settings and
 * gameplay: a Page Up/Page Down change in Stage 1 saves through that same boundary (OVE-148).
 *
 * <p>{@link #zoomOut()} (Page Up) moves one level towards {@link #ULTRA_EXTREMA};
 * {@link #zoomIn()} (Page Down) moves one level towards {@link #CERCANA}. Neither wraps around at
 * the bounds.
 */
public enum CameraDistance {

  /** Cercana (nivel 1): zoom factor exactly {@code 1.0}; default. */
  CERCANA(1.0f),

  /** Media (nivel 1.125): zoom factor exactly {@code 1.125}. */
  MEDIA(1.125f),

  /** Lejana (nivel 1.25): zoom factor exactly {@code 1.25}. */
  LEJANA(1.25f),

  /** Ultra lejana (nivel 1.375): zoom factor exactly {@code 1.375}. */
  ULTRA_LEJANA(1.375f),

  /** Extrema lejana (nivel 1.5, OVE-148): zoom factor exactly {@code 1.5}. */
  EXTREMA_LEJANA(1.5f),

  /** Ultra extrema: panoramic driving view, 67% wider than Extrema lejana. */
  ULTRA_EXTREMA(2.5f);

  /** Default level when nothing has been selected this session. */
  public static final CameraDistance DEFAULT = CERCANA;

  private final float zoomFactor;

  CameraDistance(float zoomFactor) {
    this.zoomFactor = zoomFactor;
  }

  /** Human-readable uppercase label for HUD and Settings. */
  public String displayName() {
    return name().replace('_', ' ');
  }

  /** World-camera zoom factor; {@code 1.0} is closest, larger sees more world. Never mutates. */
  public float zoomFactor() {
    return zoomFactor;
  }

  /** Page Up: aleja un nivel (hacia {@link #ULTRA_EXTREMA}); sin wrap; returns {@code this} at the bound. */
  public CameraDistance zoomOut() {
    int next = Math.min(ordinal() + 1, values().length - 1);
    return values()[next];
  }

  /** Page Down: acerca un nivel (hacia {@link #CERCANA}); sin wrap; returns {@code this} at the bound. */
  public CameraDistance zoomIn() {
    int next = Math.max(ordinal() - 1, 0);
    return values()[next];
  }
}
