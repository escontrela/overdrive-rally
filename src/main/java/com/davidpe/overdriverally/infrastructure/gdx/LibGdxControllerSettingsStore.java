package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.davidpe.overdriverally.infrastructure.gdx.input.ActionBindings;
import com.davidpe.overdriverally.infrastructure.gdx.input.ControllerSettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.ControllerSide;
import com.davidpe.overdriverally.infrastructure.gdx.input.InputAction;
import com.davidpe.overdriverally.infrastructure.gdx.input.StickSettings;

/** LibGDX Preferences adapter using a Joy-Con-only Overdrive Rally namespace. */
public final class LibGdxControllerSettingsStore implements ControllerSettingsStore {
  private static final String NAMESPACE = "overdrive-rally.controller";
  private static final String PROFILE = "profile";
  private static final String DEVICE_NAME = "device.name";
  private static final String DEAD_ZONE = "stick.dead-zone";
  private static final String INVERT_X = "stick.invert-x";
  private static final String INVERT_Y = "stick.invert-y";
  private static final String SWAP_AXES = "stick.swap-axes";
  private static final String CUSTOM = "bindings.custom";
  private static final String BINDING_PREFIX = "binding.";

  @Override
  public ControllerSettings load() {
    if (Gdx.app == null) return ControllerSettings.DEFAULTS;
    Preferences prefs = Gdx.app.getPreferences(NAMESPACE);
    try {
      ControllerSide profile = ControllerSide.valueOf(prefs.getString(PROFILE,
          ControllerSide.UNKNOWN.name()));
      StickSettings stick = new StickSettings(prefs.getBoolean(SWAP_AXES),
          prefs.getBoolean(INVERT_X), prefs.getBoolean(INVERT_Y), prefs.getFloat(DEAD_ZONE,
              StickSettings.DEFAULTS.deadZone()));
      boolean custom = prefs.getBoolean(CUSTOM);
      ActionBindings bindings = ActionBindings.genericDefaults();
      if (custom) {
        for (InputAction action : InputAction.values()) {
          String key = BINDING_PREFIX + action.name();
          if (!prefs.contains(key)) return ControllerSettings.DEFAULTS;
          int button = prefs.getInteger(key);
          if (button < 0 || bindings.conflictingAction(action, button) != null) {
            return ControllerSettings.DEFAULTS;
          }
          bindings = bindings.withBinding(action, button);
        }
      }
      return new ControllerSettings(profile, bindings, stick, custom, prefs.getString(DEVICE_NAME, ""));
    } catch (RuntimeException corrupt) {
      return ControllerSettings.DEFAULTS;
    }
  }

  @Override
  public void save(ControllerSettings settings) {
    if (settings == null) throw new IllegalArgumentException("settings");
    if (Gdx.app == null) throw new IllegalStateException("LibGDX preferences are unavailable");
    Preferences prefs = Gdx.app.getPreferences(NAMESPACE);
    prefs.putString(PROFILE, settings.profile().name());
    prefs.putString(DEVICE_NAME, settings.deviceName());
    prefs.putFloat(DEAD_ZONE, settings.stickSettings().deadZone());
    prefs.putBoolean(INVERT_X, settings.stickSettings().invertX());
    prefs.putBoolean(INVERT_Y, settings.stickSettings().invertY());
    prefs.putBoolean(SWAP_AXES, settings.stickSettings().swapAxes());
    prefs.putBoolean(CUSTOM, settings.bindingsCustomised());
    for (InputAction action : InputAction.values()) {
      prefs.putInteger(BINDING_PREFIX + action.name(), settings.bindings().buttonFor(action));
    }
    prefs.flush();
  }
}
