package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ScreenAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.davidpe.overdriverally.infrastructure.gdx.VirtualScreenSize;

/** Minimal screen proving the LibGDX viewport and lifecycle are wired. */
public final class InitialScreen extends ScreenAdapter {
  private final OrthographicCamera camera = new OrthographicCamera();
  private final Viewport viewport = new FitViewport(VirtualScreenSize.WIDTH, VirtualScreenSize.HEIGHT, camera);

  @Override
  public void render(float delta) {
    Gdx.gl.glClearColor(0.12f, 0.14f, 0.13f, 1f);
    Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
  }

  @Override
  public void resize(int width, int height) {
    viewport.update(width, height, true);
  }
}
