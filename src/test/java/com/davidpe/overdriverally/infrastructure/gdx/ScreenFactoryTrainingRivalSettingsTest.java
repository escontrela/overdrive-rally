package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ScreenFactoryTrainingRivalSettingsTest {
  private Application previousApp;
  private final Map<String, Object> values = new HashMap<>();

  @BeforeEach
  void installPreferences() {
    previousApp = Gdx.app;
    Preferences prefs = (Preferences) Proxy.newProxyInstance(Preferences.class.getClassLoader(),
        new Class<?>[] {Preferences.class}, (proxy, method, args) -> {
          String key = args != null && args.length > 0 && args[0] instanceof String s ? s : "";
          return switch (method.getName()) {
            case "contains" -> values.containsKey(key);
            case "getBoolean" -> values.getOrDefault(key, args.length > 1 ? args[1] : false);
            case "putBoolean" -> { values.put(key, args[1]); yield proxy; }
            case "flush" -> null;
            default -> method.getReturnType() == boolean.class ? false : null;
          };
        });
    Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
        new Class<?>[] {Application.class}, (proxy, method, args) ->
            method.getName().equals("getPreferences") ? prefs : null);
  }

  @AfterEach
  void restoreApp() { Gdx.app = previousApp; }

  @Test
  void savedSettingsValueIsAppliedWhenTrainingStartsAndMissingValueStaysOff() {
    var input = new GameInput(new GameInput.KeyState() {
      @Override public boolean pressed(int key) { return false; }
      @Override public boolean justPressed(int key) { return false; }
    });
    var factory = new ScreenFactory(input, request -> {});
    var store = new LibGdxTrainingRivalSettingsStore();
    TrackSession disabled = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    factory.prepareTrainingRival(disabled);
    assertFalse(disabled.trainingRivalEnabled());

    store.saveEnabled(true);
    TrackSession enabled = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    factory.prepareTrainingRival(enabled);
    assertTrue(enabled.trainingRivalEnabled());
  }

  @Test
  void infiniteModeIsRestoredAtEntryAndAppliesToBothVehicles() {
    var factory = new ScreenFactory(new GameInput(), request -> {});
    factory.saveTrainingRivalEnabled(true);
    TrackSession finite = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    factory.prepareTrainingRival(finite);
    factory.prepareTrainingFuel(finite);
    assertFalse(finite.playerFuel().infinite());
    assertFalse(finite.trainingRivalFuel().infinite());

    factory.saveInfiniteFuel(true);
    var restored = new ScreenFactory(new GameInput(), request -> {});
    TrackSession both = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    restored.prepareTrainingRival(both);
    restored.prepareTrainingFuel(both);
    assertTrue(both.playerFuel().infinite());
    assertTrue(both.trainingRivalFuel().infinite());
    assertFalse(finite.playerFuel().infinite(), "prior session is unchanged");
  }
}
