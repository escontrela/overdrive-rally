package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import org.junit.jupiter.api.Test;

/**
 * OVE-12 wiring contract: {@link ScreenFactory} owns exactly one in-memory
 * {@link CameraDistanceState}, shares that single instance across every Stage 1 entry, default
 * Cercana, no static global, no disk. (Screen construction needs a GL backend; the shared state
 * contract is verified here without LibGDX.)
 */
class ScreenFactoryTest {

  private static ScreenFactory factory() {
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    return new ScreenFactory(input, request -> {});
  }

  @Test
  void ownsSingleSharedCameraDistanceState() {
    ScreenFactory factory = factory();
    CameraDistanceState shared = factory.cameraDistanceState();

    // same single instance handed out repeatedly; not recreated per call/screen
    assertSame(shared, factory.cameraDistanceState());
    assertSame(CameraDistance.CERCANA, shared.current(), "default Cercana");

    // a change is visible through the same shared instance (no copy per entry, no disk)
    shared.zoomOut();
    assertSame(CameraDistance.MEDIA, factory.cameraDistanceState().current());
  }

  @Test
  void explicitSharedInstanceInjected() {
    CameraDistanceState shared = new CameraDistanceState(CameraDistance.LEJANA);
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    ScreenFactory factory = new ScreenFactory(input, request -> {}, shared);
    assertSame(shared, factory.cameraDistanceState());
    assertSame(CameraDistance.LEJANA, factory.cameraDistanceState().current());
  }

  @Test
  void startupRestoreResultIsConsumedOnceForTheFirstSettingsScreen() {
    ScreenFactory factory = factory();

    factory.restoreVideoSettings();

    assertNotNull(factory.consumeStartupRestore());
    assertNull(factory.consumeStartupRestore(), "reopening Settings cannot replay stale startup feedback");
  }
}
