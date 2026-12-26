package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Align;
import com.davidpe.overdriverally.domain.race.TimeOfDay;

/** Consistent high-resolution arcade typography and panel resources for duel menus. */
abstract class DuelPanelScreen extends ScreenBase {
  protected static final Color BG = Color.valueOf("10161f");
  protected static final Color PANEL = Color.valueOf("1a2330");
  protected static final Color SELECTED = Color.valueOf("254052");
  private static final Color MOON = Color.valueOf("d6e5f8");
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
    drawDuelText(title ? 0.46f : 0.25f, value, x, y, color, Align.left);
  }
  protected final void duelRight(boolean title, String value, float x, float y, Color color) {
    drawDuelText(title ? 0.46f : 0.25f, value, x, y, color, Align.right);
  }
  protected final void duelCentered(boolean title, String value, float x, float y, Color color) {
    drawDuelText(title ? 0.46f : 0.25f, value, x, y, color, Align.center);
  }
  protected final void duelSmallLeft(String value, float x, float y, Color color) {
    drawDuelText(0.18f, value, x, y, color, Align.left);
  }
  protected final void duelSmallRight(String value, float x, float y, Color color) {
    drawDuelText(0.18f, value, x, y, color, Align.right);
  }
  protected final void duelSmallCentered(String value, float x, float y, Color color) {
    drawDuelText(0.18f, value, x, y, color, Align.center);
  }
  private void drawDuelText(float scale, String value, float x, float y, Color color, int alignment) {
    duelFont.getData().setScale(scale);
    duelFont.setColor(color);
    layout.setText(duelFont, value);
    float left = alignment == Align.right ? x - layout.width
        : alignment == Align.center ? x - layout.width / 2f : x;
    duelFont.draw(batch, layout, left, y);
  }

  /** Same sun and crescent for any race/duel menu, cut out using that row's background. */
  protected final void drawTimeIcon(TimeOfDay time, float x, float y, boolean selected) {
    if (time == TimeOfDay.DAY) {
      shapes.setColor(AMBER); shapes.circle(x,y,10,24);
      for (int i=0;i<8;i++) {
        float a=(float)(i*Math.PI/4), c=(float)Math.cos(a), s=(float)Math.sin(a);
        shapes.rectLine(x+c*14,y+s*14,x+c*20,y+s*20,2);
      }
    } else {
      shapes.setColor(MOON); shapes.circle(x,y,15,32);
      shapes.setColor(selected ? SELECTED : PANEL);
      shapes.circle(x+7,y+6,13,32);
      shapes.setColor(CYAN); shapes.circle(x+19,y+8,2,12);
    }
  }

  protected void disposePanelExtra() {}

  @Override protected final void disposeExtra() {
    disposePanelExtra();
    duelFont.dispose();
    shapes.dispose();
  }
}
