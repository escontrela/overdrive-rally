package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;

/**
 * Shared plumbing for simple OVE-6 screens: an 800x600 {@link FitViewport}, one {@link SpriteBatch}
 * and two owned {@link BitmapFont}s. {@link #dispose()} releases exactly what the base created and
 * is final and idempotent; subclasses release any extra resource they created in
 * {@link #disposeExtra()}.
 */
abstract class ScreenBase extends ScreenAdapter {

  /** Logical world size; a 4:3 window maps exactly, other sizes letterbox. */
  protected static final float WORLD_WIDTH = VirtualScreenSize.WIDTH;
  protected static final float WORLD_HEIGHT = VirtualScreenSize.HEIGHT;

  private static final float TITLE_SCALE = 2.4f;
  private static final float HINT_SCALE = 1.5f;
  private static final float SHADOW_OFFSET = 1.5f;

  protected final OrthographicCamera camera = new OrthographicCamera();
  protected final FitViewport viewport =
      new FitViewport(VirtualScreenSize.WIDTH, VirtualScreenSize.HEIGHT, camera);
  protected final SpriteBatch batch = new SpriteBatch();
  protected final BitmapFont titleFont = createFont(TITLE_SCALE);
  protected final BitmapFont hintFont = createFont(HINT_SCALE);
  protected final GlyphLayout layout = new GlyphLayout();

  protected ScreenBase() {
    camera.position.set(WORLD_WIDTH / 2f, WORLD_HEIGHT / 2f, 0f);
    camera.update();
  }

  /** Clears the frame, applies the projection and opens the batch. */
  protected final void beginFrame(Color clearColor) {
    ScreenUtils.clear(clearColor);
    viewport.apply();
    camera.update();
    batch.setProjectionMatrix(camera.combined);
    batch.begin();
  }

  protected final void endFrame() {
    batch.end();
  }

  /** Centered text with a one-pixel dark shadow so it stays readable over any background. */
  protected final void drawCentered(BitmapFont font, CharSequence text, float centerX, float baselineY,
      Color color) {
    layout.setText(font, text);
    float x = centerX - layout.width / 2f;
    drawShadowed(font, x, baselineY, color);
  }

  /** Left-aligned text starting at {@code x}; the same shadow keeps it readable over any surface. */
  protected final void drawLeft(BitmapFont font, CharSequence text, float x, float baselineY,
      Color color) {
    layout.setText(font, text);
    drawShadowed(font, x, baselineY, color);
  }

  /** Right-aligned text ending at {@code rightX}; the same shadow keeps it readable. */
  protected final void drawRight(BitmapFont font, CharSequence text, float rightX, float baselineY,
      Color color) {
    layout.setText(font, text);
    drawShadowed(font, rightX - layout.width, baselineY, color);
  }

  /** Draws the already-measured {@link #layout} once as a dark shadow and once in {@code color}. */
  private void drawShadowed(BitmapFont font, float x, float baselineY, Color color) {
    font.setColor(Color.BLACK);
    font.draw(batch, layout, x + SHADOW_OFFSET, baselineY - SHADOW_OFFSET);
    font.setColor(color);
    font.draw(batch, layout, x, baselineY);
  }

  @Override
  public void resize(int width, int height) {
    viewport.update(width, height, true);
  }

  private boolean disposed;

  /**
   * Releases every LibGDX resource this screen created, exactly once, even if called repeatedly.
   * Subclasses release their own resources in {@link #disposeExtra()}.
   */
  @Override
  public final void dispose() {
    if (disposed) {
      return;
    }
    disposed = true;
    batch.dispose();
    titleFont.dispose();
    hintFont.dispose();
    disposeExtra();
  }

  /** Releases resources created by the subclass; called at most once. */
  protected void disposeExtra() {}

  private static BitmapFont createFont(float scale) {
    BitmapFont font = new BitmapFont();
    font.getData().setScale(scale);
    font.setUseIntegerPositions(false);
    font.setColor(Color.WHITE);
    return font;
  }
}
