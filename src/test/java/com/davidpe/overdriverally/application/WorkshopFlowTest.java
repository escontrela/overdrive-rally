package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarSelectionStore;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * OVE-172 root flow: Welcome -> Workshop suspends the attract cycle (like Settings), Esc
 * returns to Welcome with a fresh interval, and Stage 1 entries receive the confirmed car
 * held by the factory.
 */
class WorkshopFlowTest {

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
  void workshopPausesAttractAndEscReturnsWithFreshInterval() {
    GameInput input = new GameInput(new GameInput.KeyState() {
      public boolean pressed(int key) { return false; }
      public boolean justPressed(int key) { return false; }
    });
    MemoryCarStore store = new MemoryCarStore(CarCatalog.PORSCHE_ID);
    FakeFactory factory = new FakeFactory(input, store);
    OverdriveRallyGame game = new OverdriveRallyGame(input, factory);
    game.create();

    assertEquals(CarCatalog.PORSCHE_ID, factory.selectedCar().id(),
        "startup restores the persisted Porsche selection");

    game.requestTransition(ScreenTransitionRequest.OPEN_WORKSHOP);
    game.endFrame(0f);
    assertEquals("Workshop", factory.current().name);

    game.endFrame((float) AttractCycle.INTERVAL_SECONDS * 5);
    assertEquals("Workshop", factory.current().name, "attract is suspended in the Workshop");

    game.requestTransition(ScreenTransitionRequest.EXIT_WORKSHOP);
    game.endFrame(0f);
    assertEquals("Welcome", factory.current().name);
    game.endFrame((float) AttractCycle.INTERVAL_SECONDS - 0.01f);
    assertEquals("Welcome", factory.current().name);
    game.endFrame(0.01f);
    assertEquals("HallOfFame", factory.current().name, "fresh attract interval after returning");

    game.requestTransition(ScreenTransitionRequest.START_STAGE_ONE);
    game.endFrame(0f);
    assertEquals("Stage1", factory.current().name);
    assertEquals(CarCatalog.PORSCHE_ID, factory.carSeenByStage1,
        "Stage 1 entries receive the confirmed car from the factory");
    assertTrue(factory.created.size() >= 5);
    game.dispose();
  }

  private static Object defaultValue(Class<?> type) {
    if (!type.isPrimitive()) return null;
    if (type == boolean.class) return false;
    if (type == char.class) return '\0';
    return 0;
  }

  private static final class MemoryCarStore implements CarSelectionStore {
    private String value;

    MemoryCarStore(String value) { this.value = value; }

    @Override public Optional<String> loadSelectedCarId() { return Optional.ofNullable(value); }

    @Override public void saveSelectedCarId(String carId) { value = carId; }
  }

  private static final class FakeFactory extends ScreenFactory {
    final List<FakeScreen> created = new ArrayList<>();
    String carSeenByStage1;

    FakeFactory(GameInput input, CarSelectionStore store) {
      super(input, request -> {}, new CameraDistanceState(), store);
    }

    FakeScreen current() { return created.get(created.size() - 1); }

    private FakeScreen add(String name) {
      FakeScreen screen = new FakeScreen(name);
      created.add(screen);
      return screen;
    }

    @Override public Screen createWelcomeScreen() { return add("Welcome"); }

    @Override public Screen createWorkshopScreen() { return add("Workshop"); }

    @Override public Screen createHallOfFameScreen() { return add("HallOfFame"); }

    @Override public Screen createStage1Screen(Stage1Session session) {
      carSeenByStage1 = selectedCar().id();
      return add("Stage1");
    }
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
