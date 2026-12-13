package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.List;
import java.util.Optional;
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
  void injectedCircuitCatalogIsUsedOnlyWhenExplicitlyProvided() {
    CircuitCatalog injected = new CircuitCatalog(List.of(
        new CircuitDescriptor("alpha", "ALPHA", "test-track-alpha"),
        new CircuitDescriptor("beta", "BETA", "test-track-beta")));
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    ScreenFactory factory = new ScreenFactory(input, request -> {}, new CameraDistanceState(),
        new EmptyRepository(), injected);
    assertSame(injected, factory.circuitCatalog());
    assertSame(injected, factory.hallOfFameQuery().catalog());
    assertSame(injected.circuits().get(0), factory.hallOfFameQuery().selected());
  }

  @Test
  void startupRestoreResultIsConsumedOnceForTheFirstSettingsScreen() {
    ScreenFactory factory = factory();

    factory.restoreVideoSettings();

    assertNotNull(factory.consumeStartupRestore());
    assertNull(factory.consumeStartupRestore(), "reopening Settings cannot replay stale startup feedback");
  }

  @Test
  void cameraDefaultLoadsPersistsAndIsReappliedToNewSessionsOnly() {
    MemoryCameraStore store = new MemoryCameraStore(CameraDistance.MEDIA);
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    CameraDistanceState session = new CameraDistanceState();
    ScreenFactory factory = new ScreenFactory(input, request -> {}, session, store);

    assertSame(CameraDistance.MEDIA, factory.restoreCameraDistance());
    factory.prepareStage1CameraDistance();
    assertSame(CameraDistance.MEDIA, session.current());

    session.zoomOut(); // raw state mutation (not the Stage 1 screen path) persists nothing by itself.
    assertSame(CameraDistance.LEJANA, session.current());
    assertSame(CameraDistance.MEDIA, store.load().orElseThrow(),
        "only saveCameraDistanceDefault persists; Stage 1 calls it on every effective change (OVE-148)");

    factory.saveCameraDistanceDefault(CameraDistance.LEJANA);
    assertSame(CameraDistance.LEJANA, store.load().orElseThrow());
    session.zoomIn();
    factory.prepareStage1CameraDistance();
    assertSame(CameraDistance.LEJANA, session.current(), "new entry uses saved default");
  }

  @Test
  void extremaLejanaPersistsThroughStoreAndSurvivesRestartIntoNewSessions() {
    // OVE-148: the farthest level round-trips by enum name through the same store boundary
    // Settings and in-game Page Up/Page Down share, and a fresh factory (restart) restores it.
    MemoryCameraStore store = new MemoryCameraStore(null);
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    CameraDistanceState session = new CameraDistanceState();
    ScreenFactory factory = new ScreenFactory(input, request -> {}, session, store);

    assertSame(CameraDistance.CERCANA, factory.restoreCameraDistance(), "empty store defaults to Cercana");
    assertEquals("EXTREMA_LEJANA", CameraDistance.EXTREMA_LEJANA.name(),
        "persisted key is the enum name the LibGDX store writes");

    // This is the exact call Stage1Screen makes on an effective in-game change.
    session.resetTo(CameraDistance.ULTRA_LEJANA);
    session.zoomOut();
    assertSame(CameraDistance.EXTREMA_LEJANA, session.current());
    factory.saveCameraDistanceDefault(session.current());
    assertSame(CameraDistance.EXTREMA_LEJANA, store.load().orElseThrow(), "in-game change persisted");
    assertSame(CameraDistance.EXTREMA_LEJANA, factory.defaultCameraDistance(),
        "Settings default stays synchronized with gameplay");

    // Restart: a new factory over the same store restores Extrema and applies it to the entry.
    CameraDistanceState restarted = new CameraDistanceState();
    ScreenFactory afterRestart = new ScreenFactory(input, request -> {}, restarted, store);
    assertSame(CameraDistance.EXTREMA_LEJANA, afterRestart.restoreCameraDistance());
    afterRestart.prepareStage1CameraDistance();
    assertSame(CameraDistance.EXTREMA_LEJANA, restarted.current(), "new session starts at the farthest level");
  }

  @Test
  void failedCameraDefaultSaveDoesNotChangeTheInMemoryDefault() {
    GameInput input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    CameraDistanceSettingsStore unavailableStore = new CameraDistanceSettingsStore() {
      @Override public Optional<CameraDistance> load() { return Optional.of(CameraDistance.MEDIA); }
      @Override public void save(CameraDistance distance) { throw new IllegalStateException("unavailable"); }
    };
    ScreenFactory factory = new ScreenFactory(input, request -> {}, new CameraDistanceState(), unavailableStore);

    factory.restoreCameraDistance();
    org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
        () -> factory.saveCameraDistanceDefault(CameraDistance.LEJANA));
    assertSame(CameraDistance.MEDIA, factory.defaultCameraDistance());
  }

  private static final class EmptyRepository implements TrainingHallOfFameRepository {
    @Override public LoadResult load(String trackId) {
      return LoadResult.loaded(TrainingHallOfFame.empty(trackId));
    }
    @Override public void save(TrainingHallOfFame ranking) {}
  }

  private static final class MemoryCameraStore implements CameraDistanceSettingsStore {
    private CameraDistance value;
    MemoryCameraStore(CameraDistance value) { this.value = value; }
    @Override public Optional<CameraDistance> load() { return Optional.ofNullable(value); }
    @Override public void save(CameraDistance distance) { value = distance; }
  }
}
