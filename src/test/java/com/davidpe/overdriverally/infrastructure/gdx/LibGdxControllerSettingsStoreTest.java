package com.davidpe.overdriverally.infrastructure.gdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.davidpe.overdriverally.infrastructure.gdx.input.ActionBindings;
import com.davidpe.overdriverally.infrastructure.gdx.input.ControllerSettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.ControllerSide;
import com.davidpe.overdriverally.infrastructure.gdx.input.InputAction;
import com.davidpe.overdriverally.infrastructure.gdx.input.StickSettings;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LibGdxControllerSettingsStoreTest {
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
            case "getString" -> values.getOrDefault(key, args.length > 1 ? args[1] : "");
            case "getInteger" -> values.getOrDefault(key, args.length > 1 ? args[1] : 0);
            case "getFloat" -> values.getOrDefault(key, args.length > 1 ? args[1] : 0f);
            case "getBoolean" -> values.getOrDefault(key, args.length > 1 ? args[1] : false);
            case "putString", "putInteger", "putFloat", "putBoolean" -> {
              values.put(key, args[1]);
              yield proxy;
            }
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
  void roundTripsRallyJoyConProfileAndCustomSettings() {
    ActionBindings bindings = ActionBindings.genericDefaults()
        .withBinding(InputAction.HANDBRAKE, 7);
    ControllerSettings expected = new ControllerSettings(ControllerSide.RIGHT, bindings,
        new StickSettings(true, true, false, 0.4f), true, "Joy-Con (R)");

    LibGdxControllerSettingsStore store = new LibGdxControllerSettingsStore();
    store.save(expected);

    assertTrue(flushed);
    ControllerSettings restored = store.load();
    assertEquals(expected.profile(), restored.profile());
    assertEquals(expected.deviceName(), restored.deviceName());
    assertEquals(expected.stickSettings(), restored.stickSettings());
    assertEquals(expected.bindings().asMap(), restored.bindings().asMap());
    assertTrue(restored.bindingsCustomised());
    assertTrue(values.containsKey("profile"));
    assertFalse(values.containsKey("selected.controller.id"), "ephemeral native ids are not persisted");
  }

  @Test
  void corruptProfileFallsBackToDefaults() {
    values.put("profile", "not-a-side");
    assertEquals(ControllerSettings.DEFAULTS, new LibGdxControllerSettingsStore().load());
  }

  @Test
  void conflictingPersistedBindingsFallBackToDefaults() {
    LibGdxControllerSettingsStore store = new LibGdxControllerSettingsStore();
    ControllerSettings settings = ControllerSettings.DEFAULTS.withBindings(
        ActionBindings.genericDefaults(), true);
    store.save(settings);
    values.put("binding.BRAKE", values.get("binding.ACCELERATE"));
    assertEquals(ControllerSettings.DEFAULTS, store.load());
  }
}
