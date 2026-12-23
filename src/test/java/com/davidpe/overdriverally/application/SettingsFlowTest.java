package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.domain.race.LapCoverageRequirement;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettingsFlowTest {
  private Graphics previousGraphics;

  @BeforeEach
  void installHeadlessGraphics() {
    previousGraphics = Gdx.graphics;
    Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
        new Class<?>[] {Graphics.class}, (proxy, method, args) -> defaultValue(method.getReturnType()));
  }

  @AfterEach
  void restoreGraphics() { Gdx.graphics = previousGraphics; }

  @Test
  void settingsPausesAttractAndEscReturnsWithFreshInterval() {
    GameInput input = new GameInput(new GameInput.KeyState() {
      public boolean pressed(int key) { return false; }
      public boolean justPressed(int key) { return false; }
    });
    FakeFactory factory = new FakeFactory(input);
    OverdriveRallyGame game = new OverdriveRallyGame(input, factory);
    game.create();

    game.requestTransition(ScreenTransitionRequest.OPEN_SETTINGS);
    game.endFrame((float) AttractCycle.INTERVAL_SECONDS * 5);
    assertEquals("Settings", factory.current().name);
    game.endFrame((float) AttractCycle.INTERVAL_SECONDS * 5);
    assertEquals("Settings", factory.current().name, "attract is suspended in Settings");

    game.requestTransition(ScreenTransitionRequest.EXIT_SETTINGS);
    game.endFrame(0f);
    assertEquals("Welcome", factory.current().name);
    game.endFrame((float) AttractCycle.INTERVAL_SECONDS - 0.01f);
    assertEquals("Welcome", factory.current().name);
    game.endFrame(0.01f);
    assertEquals("HallOfFame", factory.current().name);
    factory.coverage = new LapCoverageRequirement(95);
    game.requestTransition(ScreenTransitionRequest.START_STAGE_ONE);
    game.endFrame(0f);
    assertEquals("Stage1", factory.current().name, "return flow can enter Stage 1 only after Settings closes");
    assertEquals(95, factory.entrySession.lapCoverageRequirement().minimumPercent());
    factory.coverage = new LapCoverageRequirement(70);
    assertEquals(95, factory.entrySession.lapCoverageRequirement().minimumPercent(),
        "new settings do not mutate a running session");
    assertTrue(factory.created.size() >= 4);
    game.dispose();
  }

  private static Object defaultValue(Class<?> type) {
    if (!type.isPrimitive()) return null;
    if (type == boolean.class) return false;
    if (type == byte.class) return (byte) 0;
    if (type == short.class) return (short) 0;
    if (type == int.class) return 0;
    if (type == long.class) return 0L;
    if (type == float.class) return 0f;
    if (type == double.class) return 0d;
    if (type == char.class) return '\0';
    return null;
  }

  private static final class FakeFactory extends ScreenFactory {
    final List<FakeScreen> created = new ArrayList<>();
    LapCoverageRequirement coverage = LapCoverageRequirement.TRAINING_DEFAULT;
    TrackSession entrySession;
    FakeFactory(GameInput input) { super(input, request -> {}); }
    FakeScreen current() { return created.get(created.size() - 1); }
    private FakeScreen add(String name) { FakeScreen screen = new FakeScreen(name); created.add(screen); return screen; }
    public Screen createWelcomeScreen() { return add("Welcome"); }
    public Screen createHallOfFameScreen() { return add("HallOfFame"); }
    public LapCoverageRequirement restoreLapCoverageRequirement() { return coverage; }
    public Screen createTrackScreen(TrackSession session) { entrySession = session; return add("Stage1"); }
    public Screen createVideoSettingsScreen() { return add("Settings"); }
  }

  private static final class FakeScreen implements Screen {
    final String name;
    FakeScreen(String name) { this.name = name; }
    public void show() {}
    public void render(float delta) {}
    public void resize(int width, int height) {}
    public void pause() {}
    public void resume() {}
    public void hide() {}
    public void dispose() {}
  }
}
