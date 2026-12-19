package com.davidpe.overdriverally.infrastructure.gdx.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reusable floating notification card with a square portrait on the left and wrapped text on the
 * right (OVE-171).
 *
 * <p><b>Generic control.</b> The card receives arbitrary text (with an optional
 * {@link NotificationCardState.Config}) through {@link #show(String)} / {@link #replace(String)}
 * and an optional {@link NotificationCardState} that can outlive this widget — for example while a
 * modal screen replaces the driving screen, the pure state simply stops being updated and resumes
 * afterwards. The card knows nothing about laps, best/worst laps, track records, rankings or
 * circuits; a Training coordinator translates lap events into plain messages for it.
 *
 * <p><b>Presentation.</b> Dark translucent rounded panel with a thin light border, matching the
 * existing HUD panels. Line wrapping is computed once from the full message at the current font
 * scale and text width, so the typewriter reveal (driven by the state, in Unicode code points)
 * never reflows lines as characters appear. The card height adapts to the wrapped line count and
 * the bottom-left anchor supplied by the caller (the driving HUD), with margins respected on the
 * 800x600 virtual viewport. Nothing is drawn while the state is hidden — no empty box.
 *
 * <p><b>Resources.</b> The portrait texture is loaded once (nearest filtering, so the supplied
 * pixel art keeps its pixels) and released by {@link #dispose()}. The batch, shape renderer and
 * font are borrowed for one draw and their color/alpha (and the font scale) are restored.
 * Messages are expected to be short (the trainer's); the card grows upward from its anchor.
 */
public final class NotificationCard implements Disposable {

  /** Pixel-art trainer portrait supplied for OVE-171 (cap and headset, on the classpath). */
  public static final String DEFAULT_PORTRAIT_PATH = "assets/images/ui/trainer_portrait.png";

  public static final float EDGE_MARGIN = 20f;
  public static final float PREFERRED_WIDTH = 264f;
  public static final float PADDING = 6f;
  public static final float PORTRAIT_SIZE = 36f;
  public static final float PORTRAIT_GAP = 7f;
  public static final float CORNER_RADIUS = 6f;
  public static final float TEXT_SCALE = 0.72f;

  private static final Color PANEL_RGB = new Color(0.025f, 0.035f, 0.05f, 1f);
  private static final float PANEL_ALPHA = 0.86f;
  private static final Color BORDER_RGB = new Color(0.96f, 0.98f, 1f, 1f);
  private static final float BORDER_ALPHA = 0.72f;

  /** Bottom-left anchor plus width, in virtual HUD coordinates. */
  public record Layout(float x, float y, float width, float height) {}

  /**
   * Computes a card layout to the right of an anchor's right edge, anchored at its bottom, inside
   * the virtual viewport with {@link #EDGE_MARGIN} kept on the right. The width shrinks on narrow
   * viewports instead of crossing the right margin.
   */
  public static Layout layout(float viewportWidth, float viewportHeight, float hudWidth,
      float hudHeight, float anchorBottom) {
    if (!Float.isFinite(viewportWidth) || viewportWidth <= 0f
        || !Float.isFinite(viewportHeight) || viewportHeight <= 0f
        || !Float.isFinite(hudWidth) || hudWidth <= 0f || !Float.isFinite(hudHeight)
        || hudHeight <= 0f || !Float.isFinite(anchorBottom)) {
      throw new IllegalArgumentException("viewport and anchor must be finite and positive");
    }
    float width = Math.min(hudWidth, Math.max(0f, viewportWidth - 2f * EDGE_MARGIN));
    float x = viewportWidth - EDGE_MARGIN - width;
    float y = Math.max(EDGE_MARGIN, Math.min(anchorBottom, viewportHeight - EDGE_MARGIN));
    return new Layout(x, y, width, hudHeight);
  }

  private final NotificationCardState state;
  private final Texture portrait;
  private final GlyphLayout measure = new GlyphLayout();
  private final List<String> wrappedLines = new ArrayList<>();
  private final Color savedBatchColor = new Color();
  private final Color savedFontColor = new Color();
  private final Color savedShapeColor = new Color();
  private final Color panelColor = new Color();
  private final Color borderColor = new Color();
  private final Color textColor = new Color();
  private String cachedText = "";
  private float cachedWrapWidth = Float.NaN;
  private float cachedScaleX = Float.NaN;
  private float cachedScaleY = Float.NaN;
  private boolean disposed;

  /** Card with the default trainer portrait and its own fresh animation state. */
  public NotificationCard() {
    this(new NotificationCardState(), loadDefaultPortrait());
  }

  /** Card with the default trainer portrait but a caller-owned state (survives widget disposal). */
  public NotificationCard(NotificationCardState state) {
    this(state, loadDefaultPortrait());
  }

  /** Card with its own fresh state and the given portrait texture (ownership transferred; may be null). */
  public NotificationCard(Texture portrait) {
    this(new NotificationCardState(), portrait);
  }

  /** Card with a caller-owned state and the given portrait texture (ownership transferred; may be null). */
  public NotificationCard(NotificationCardState state, Texture portrait) {
    this.state = Objects.requireNonNull(state, "state");
    this.portrait = portrait;
    if (portrait != null) {
      portrait.setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
    }
  }

  /** The animation state drawn by this card. */
  public NotificationCardState state() {
    return state;
  }

  /** Shows any message with default timing, replacing whatever is currently visible. */
  public void show(String text) {
    ensureActive();
    state.show(text);
  }

  /** Shows any message with the given timing, replacing whatever is currently visible. */
  public void show(String text, NotificationCardState.Config config) {
    ensureActive();
    state.show(text, config);
  }

  /** Replaces the visible message and restarts its animation, even mid-typing. */
  public void replace(String text) {
    ensureActive();
    state.replace(text);
  }

  /** Replaces the visible message and restarts its animation, even mid-typing. */
  public void replace(String text, NotificationCardState.Config config) {
    ensureActive();
    state.replace(text, config);
  }

  /** Advances the animation; pass {@code active=false} while paused/suspended/modal. */
  public void update(float deltaSeconds, boolean active) {
    state.update(deltaSeconds, active);
  }

  public boolean isVisible() {
    return state.isVisible();
  }

  public void clear() {
    state.clear();
  }

  /**
   * Draws the card at {@code layout} when the state is visible. The batch and shape renderer must
   * not already be drawing; both are begun and ended here, and their prior color/alpha state (and
   * the font's) is restored afterwards.
   */
  public void render(com.badlogic.gdx.graphics.g2d.SpriteBatch batch, ShapeRenderer shapes,
      BitmapFont font, Layout layout) {
    ensureActive();
    Objects.requireNonNull(batch, "batch");
    Objects.requireNonNull(shapes, "shapes");
    Objects.requireNonNull(font, "font");
    Objects.requireNonNull(layout, "layout");
    if (!state.isVisible() || state.alpha() <= 0f || layout.width() <= 0f) {
      return;
    }
    float alpha = state.alpha();
    float portraitSize = portrait != null ? PORTRAIT_SIZE : 0f;
    float portraitGap = portrait != null ? PORTRAIT_GAP : 0f;
    float wrapWidth = layout.width() - PADDING * 2f - portraitSize - portraitGap;
    if (wrapWidth <= 1f) {
      return;
    }
    float scaleX = font.getData().scaleX;
    float scaleY = font.getData().scaleY;
    savedBatchColor.set(batch.getColor());
    savedFontColor.set(font.getColor());
    savedShapeColor.set(shapes.getColor());
    boolean blendWasEnabled = Gdx.gl != null && Gdx.gl.glIsEnabled(GL20.GL_BLEND);
    try {
      font.getData().setScale(TEXT_SCALE);
      ensureWrapped(font, state.message(), wrapWidth);
      float lineStep = font.getData().lineHeight + 1f;
      float textHeight = wrappedLines.size() * lineStep;
      float cardHeight = layout.height();
      float x = layout.x();
      float y = layout.y();
      drawPanel(shapes, batch.getProjectionMatrix(), x, y, layout.width(), cardHeight, alpha);
      float textX = x + PADDING + portraitSize + portraitGap;
      float textWidth = layout.width() - PADDING * 2f - portraitSize - portraitGap;
      float firstBaseline = y + (cardHeight + textHeight) / 2f
          - font.getData().capHeight - font.getData().ascent;
      batch.begin();
      try {
        batch.setColor(1f, 1f, 1f, alpha);
        if (portrait != null) {
          float portraitY = y + (cardHeight - portraitSize) / 2f;
          batch.draw(portrait, x + PADDING, portraitY, portraitSize, portraitSize);
        }
        textColor.set(1f, 1f, 1f, alpha);
        font.setColor(textColor);
        drawRevealedLines(batch, font, textX, firstBaseline, lineStep, textWidth);
      } finally {
        batch.end();
      }
    } finally {
      font.getData().setScale(scaleX, scaleY);
      font.setColor(savedFontColor);
      batch.setColor(savedBatchColor);
      shapes.setColor(savedShapeColor);
      if (Gdx.gl != null) {
        if (blendWasEnabled) {
          Gdx.gl.glEnable(GL20.GL_BLEND);
        } else {
          Gdx.gl.glDisable(GL20.GL_BLEND);
        }
      }
    }
  }

  @Override
  public void dispose() {
    if (disposed) {
      return;
    }
    disposed = true;
    if (portrait != null) {
      portrait.dispose();
    }
  }

  private void drawPanel(ShapeRenderer shapes, Matrix4 projection,
      float x, float y, float width, float height, float alpha) {
    Gdx.gl.glEnable(GL20.GL_BLEND);
    Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    shapes.setProjectionMatrix(projection);
    panelColor.set(PANEL_RGB);
    panelColor.a = PANEL_ALPHA * alpha;
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(panelColor);
    roundedRect(shapes, x, y, width, height, true);
    shapes.end();
    borderColor.set(BORDER_RGB);
    borderColor.a = BORDER_ALPHA * alpha;
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(borderColor);
    roundedRect(shapes, x, y, width, height, false);
    shapes.end();
  }

  private void roundedRect(ShapeRenderer shapes, float x, float y, float width, float height,
      boolean filled) {
    float r = Math.min(CORNER_RADIUS, Math.min(width, height) / 2f);
    if (filled) {
      shapes.rect(x + r, y, width - 2f * r, height);
      shapes.rect(x, y + r, r, height - 2f * r);
      shapes.rect(x + width - r, y + r, r, height - 2f * r);
    } else {
      shapes.line(x + r, y, x + width - r, y);
      shapes.line(x + r, y + height, x + width - r, y + height);
      shapes.line(x, y + r, x, y + height - r);
      shapes.line(x + width, y + r, x, y + height - r);
    }
    corner(shapes, x + r, y + r, r, 180f, filled);
    corner(shapes, x + width - r, y + r, r, 270f, filled);
    corner(shapes, x + width - r, y + height - r, r, 0f, filled);
    corner(shapes, x + r, y + height - r, r, 90f, filled);
  }

  private void corner(ShapeRenderer shapes, float cx, float cy, float radius, float start,
      boolean filled) {
    if (filled) {
      shapes.arc(cx, cy, radius, start, 90f, 10);
      return;
    }
    for (int i = 0; i < 10; i++) {
      float a = start + i * 9f;
      float b = a + 9f;
      shapes.line(cx + radius * MathUtils.cosDeg(a), cy + radius * MathUtils.sinDeg(a),
          cx + radius * MathUtils.cosDeg(b), cy + radius * MathUtils.sinDeg(b));
    }
  }

  private void drawRevealedLines(com.badlogic.gdx.graphics.g2d.SpriteBatch batch, BitmapFont font,
      float textX, float firstBaseline, float lineHeight, float textWidth) {
    int remaining = state.visibleCodePoints();
    for (int i = 0; i < wrappedLines.size() && remaining > 0; i++) {
      String line = wrappedLines.get(i);
      int lineCodePoints = line.codePointCount(0, line.length());
      int take = Math.min(remaining, lineCodePoints);
      if (take > 0) {
        int end = line.offsetByCodePoints(0, take);
        String slice = take == lineCodePoints ? line : line.substring(0, end);
        measure.setText(font, slice);
        float centeredX = textX + Math.max(0f, (textWidth - measure.width) / 2f);
        font.draw(batch, measure, centeredX, firstBaseline - i * lineHeight);
        font.draw(batch, measure, centeredX + 0.30f, firstBaseline - i * lineHeight); // HUD text weight
      }
      remaining -= take;
      if (remaining > 0 && i < wrappedLines.size() - 1) {
        remaining--; // the single separator consumed by the wrap (space or explicit break)
      }
    }
  }

  /** Wraps the full message once per (text, width, scale); the reveal never reflows these lines. */
  private void ensureWrapped(BitmapFont font, String text, float wrapWidth) {
    float scaleX = font.getData().scaleX;
    float scaleY = font.getData().scaleY;
    if (text.equals(cachedText) && wrapWidth == cachedWrapWidth
        && scaleX == cachedScaleX && scaleY == cachedScaleY) {
      return;
    }
    cachedText = text;
    cachedWrapWidth = wrapWidth;
    cachedScaleX = scaleX;
    cachedScaleY = scaleY;
    wrappedLines.clear();
    for (String paragraph : text.split("\n", -1)) {
      String trimmed = paragraph.strip();
      if (trimmed.isEmpty()) {
        wrappedLines.add("");
        continue;
      }
      wrapParagraph(font, trimmed, wrapWidth);
    }
    if (wrappedLines.isEmpty()) {
      wrappedLines.add("");
    }
  }

  private void wrapParagraph(BitmapFont font, String paragraph, float wrapWidth) {
    String current = "";
    for (String word : paragraph.split("\\s+")) {
      if (word.isEmpty()) {
        continue;
      }
      String candidate = current.isEmpty() ? word : current + " " + word;
      if (widthOf(font, candidate) <= wrapWidth) {
        current = candidate;
        continue;
      }
      if (!current.isEmpty()) {
        wrappedLines.add(current);
        current = "";
      }
      // Word alone longer than the line: break it on code-point boundaries, at least one per line.
      String rest = word;
      while (!rest.isEmpty() && widthOf(font, rest) > wrapWidth) {
        int fit = fittingCodePoints(font, rest, wrapWidth);
        int end = rest.offsetByCodePoints(0, fit);
        wrappedLines.add(rest.substring(0, end));
        rest = rest.substring(end);
      }
      current = rest;
    }
    if (!current.isEmpty()) {
      wrappedLines.add(current);
    }
  }

  private float widthOf(BitmapFont font, CharSequence text) {
    // The caller set the font scale; measuring with this layout does not touch the font color.
    measure.setText(font, text);
    return measure.width;
  }

  private int fittingCodePoints(BitmapFont font, String word, float wrapWidth) {
    int total = word.codePointCount(0, word.length());
    int low = 1;
    int high = total;
    int best = 1;
    while (low <= high) {
      int mid = (low + high) >>> 1;
      int end = word.offsetByCodePoints(0, mid);
      if (widthOf(font, word.substring(0, end)) <= wrapWidth) {
        best = mid;
        low = mid + 1;
      } else {
        high = mid - 1;
      }
    }
    return best;
  }

  private void ensureActive() {
    if (disposed) {
      throw new IllegalStateException("NotificationCard already disposed");
    }
  }

  private static Texture loadDefaultPortrait() {
    try {
      Texture texture = new Texture(Gdx.files.internal(DEFAULT_PORTRAIT_PATH));
      texture.setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
      return texture;
    } catch (RuntimeException failure) {
      if (Gdx.app != null) {
        Gdx.app.error("NotificationCard", "Could not load " + DEFAULT_PORTRAIT_PATH, failure);
      }
      return null;
    }
  }
}
