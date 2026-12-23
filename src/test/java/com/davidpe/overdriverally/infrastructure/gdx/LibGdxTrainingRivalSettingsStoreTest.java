package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LibGdxTrainingRivalSettingsStoreTest {
  private Application previousApp;
  private final Map<String, Object> values = new HashMap<>();
  private boolean flushed;

  @BeforeEach
  void installPreferences() {
    previousApp = Gdx.app;
    Preferences prefs = (Preferences) Proxy.newProxyInstance(Preferences.class.getClassLoader(),
        new Class<?>[] {Preferences.class}, (proxy, method, args) -> {
          String key = args != null && args.length > 0 && args[0] instanceof String s ? s : "";
          return switch (method.getName()) {
            case "contains" -> values.containsKey(key);
            case "getBoolean" -> values.getOrDefault(key, args.length > 1 ? args[1] : false);
            case "getInteger" -> values.getOrDefault(key, args.length > 1 ? args[1] : 0);
            case "putBoolean", "putInteger" -> { values.put(key, args[1]); yield proxy; }
            case "flush" -> { flushed = true; yield null; }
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
  void missingPreferenceDefaultsOffAndChoicePersists() {
    var store = new LibGdxTrainingRivalSettingsStore();
    assertTrue(store.loadEnabled().isEmpty());
    store.saveEnabled(true);
    assertTrue(flushed);
    assertEquals(Boolean.TRUE, store.loadEnabled().orElseThrow());
    store.saveEnabled(false);
    assertEquals(Boolean.FALSE, store.loadEnabled().orElseThrow());
  }

  @Test
  void infiniteFuelUsesSeparatePersistentKey() {
    var store = new LibGdxFuelSettingsStore();
    assertTrue(store.loadInfinite().isEmpty());
    store.saveInfinite(true);
    assertTrue(flushed);
    assertEquals(Boolean.TRUE, store.loadInfinite().orElseThrow());
    assertTrue(new LibGdxTrainingRivalSettingsStore().loadEnabled().isEmpty());
    store.saveInfinite(false);
    assertEquals(Boolean.FALSE, store.loadInfinite().orElseThrow());
  }
  @Test
  void lapCoveragePersistsAndFallsBackForCorruptValues() {
    var store = new LapCoverageSettingsStore();
    assertEquals(85, store.load().minimumPercent());
    store.save(new com.davidpe.overdriverally.domain.race.LapCoverageRequirement(95));
    assertTrue(flushed);
    assertEquals(95, new LapCoverageSettingsStore().load().minimumPercent());
    assertTrue(new LibGdxFuelSettingsStore().loadInfinite().isEmpty());
    values.put(LapCoverageSettingsStore.KEY, 101);
    assertEquals(85, store.load().minimumPercent());
    values.put(LapCoverageSettingsStore.KEY, "invalid");
    assertEquals(85, store.load().minimumPercent());
  }
}
