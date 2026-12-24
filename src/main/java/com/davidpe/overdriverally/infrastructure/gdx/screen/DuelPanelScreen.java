package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Align;

/** Consistent high-resolution arcade typography and panel resources for duel menus. */
abstract class DuelPanelScreen extends ScreenBase {
  protected static final Color BG = Color.valueOf("10161f");
  protected static final Color PANEL = Color.valueOf("1a2330");
  protected static final Color CYAN = Color.valueOf("63d7ed");
  protected static final Color AMBER = Color.valueOf("f4bb63");
  protected static final Color MUTED = Color.valueOf("9fb0c2");
  protected final ShapeRenderer shapes = new ShapeRenderer();
  private final BitmapFont duelFont = new BitmapFont(Gdx.files.internal("assets/ui/hud-sans.fnt"));

  protected DuelPanelScreen() {
    duelFont.setUseIntegerPositions(false);
    duelFont.getRegion().getTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
  }

  protected final void duelLeft(boolean title, String value, float x, float y, Color color) {
    drawDuelText(title, value, x, y, color, Align.left);
  }
  protected final void duelRight(boolean title, String value, float x, float y, Color color) {
    drawDuelText(title, value, x, y, color, Align.right);
  }
  protected final void duelCentered(boolean title, String value, float x, float y, Color color) {
    drawDuelText(title, value, x, y, color, Align.center);
  }
  private void drawDuelText(boolean title, String value, float x, float y, Color color, int alignment) {
    duelFont.getData().setScale(title ? 0.46f : 0.25f);
    duelFont.setColor(color);
    layout.setText(duelFont, value);
    float left = alignment == Align.right ? x - layout.width
        : alignment == Align.center ? x - layout.width / 2f : x;
    duelFont.draw(batch, layout, left, y);
  }

  @Override protected final void disposeExtra() {
    duelFont.dispose();
    shapes.dispose();
  }
}
