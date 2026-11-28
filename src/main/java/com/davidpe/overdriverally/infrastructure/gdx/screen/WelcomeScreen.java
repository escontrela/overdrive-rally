package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/**
 * OVE-6 startup screen (OVE-7 attract loop reuses it): the existing 4:3 artwork, a readable title and the start prompt.
 *
 * <p>Pressing {@link GameInput#KEY_START} (Y) once asks the composition root to open Stage 1. The
 * screen owns every LibGDX resource it creates and releases each exactly once in {@link #dispose()}.
 * The OVE-7 attract loop is owned by the composition root; this screen has no timer.
 */
public final class WelcomeScreen extends ScreenBase {

  /** Existing 4:3 background artwork shipped with the project. */
  public static final String BACKGROUND_PATH = "assets/images/screens/welcome-background-v1.png";
  public static final String TITLE = "Overdrive Rally";
  public static final String PROMPT = "PRESS Y TO START";
  public static final String SETTINGS_PROMPT = "F1 SETTINGS";

  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final Texture background;

  public WelcomeScreen(GameInput input, ScreenTransitionHandler transitions) {
    this.input = input;
    this.transitions = transitions;
    this.background = loadBackground(BACKGROUND_PATH);
  }

  @Override
  public void render(float delta) {
    if (input.justPressed(GameInput.KEY_SETTINGS)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.OPEN_SETTINGS);
    } else if (input.justPressed(GameInput.KEY_START)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.START_STAGE_ONE);
    }

    beginFrame(Color.BLACK);
    batch.setColor(Color.WHITE);
    if (background != null) {
      batch.draw(background, 0f, 0f, WORLD_WIDTH, WORLD_HEIGHT);
    }
    drawCentered(titleFont, TITLE, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.72f, Color.WHITE);
    drawCentered(hintFont, PROMPT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.18f, Color.WHITE);
    drawCentered(hintFont, SETTINGS_PROMPT, WORLD_WIDTH / 2f, WORLD_HEIGHT * 0.11f, Color.CYAN);
    endFrame();
  }

  @Override
  protected void disposeExtra() {
    if (background != null) {
      background.dispose();
    }
  }

  private static Texture loadBackground(String path) {
    try {
      Texture texture = new Texture(Gdx.files.internal(path));
      texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
      return texture;
    } catch (RuntimeException failure) {
      if (Gdx.app != null) {
        Gdx.app.error("WelcomeScreen", "Could not load " + path, failure);
      }
      return null;
    }
  }
}
