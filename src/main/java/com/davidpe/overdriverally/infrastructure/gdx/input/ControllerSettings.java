package com.davidpe.overdriverally.infrastructure.gdx.input;

import java.util.Objects;

/**
 * Persisted, device-independent configuration of the single Joy-Con (adapted from Cosmic Aces for
 * OVE-184/186).
 *
 * <p>The profile stores logical left/right and the reported device name instead of a backend
 * connection id, so it survives restarts without adopting a different or ambiguous Joy-Con.
 * Bindings are only applied when
 * {@code bindingsCustomised} is true; otherwise the adapter keeps deriving recoverable defaults
 * from the selected device's semantic mapping. Stick orientation and dead zone are always applied.
 */
public record ControllerSettings(
    ControllerSide profile,
    ActionBindings bindings,
    StickSettings stickSettings,
    boolean bindingsCustomised,
    String deviceName) {

  public static final ControllerSettings DEFAULTS =
      new ControllerSettings(ControllerSide.UNKNOWN, ActionBindings.genericDefaults(),
          StickSettings.DEFAULTS, false, "");

  /** Backward-friendly convenience constructor for profiles without a remembered device name. */
  public ControllerSettings(ControllerSide profile, ActionBindings bindings,
      StickSettings stickSettings, boolean bindingsCustomised) {
    this(profile, bindings, stickSettings, bindingsCustomised, "");
  }

  public ControllerSettings {
    profile = profile == null ? ControllerSide.UNKNOWN : profile;
    bindings = bindings == null ? ActionBindings.genericDefaults() : bindings;
    stickSettings = stickSettings == null ? StickSettings.DEFAULTS : stickSettings;
    deviceName = deviceName == null ? "" : deviceName.strip();
  }

  public ControllerSettings withProfile(ControllerSide newProfile) {
    return new ControllerSettings(Objects.requireNonNull(newProfile, "profile"), bindings,
        stickSettings, bindingsCustomised, deviceName);
  }

  public ControllerSettings withBindings(ActionBindings newBindings, boolean customised) {
    return new ControllerSettings(profile, Objects.requireNonNull(newBindings, "bindings"),
        stickSettings, customised, deviceName);
  }

  public ControllerSettings withStickSettings(StickSettings newStickSettings) {
    return new ControllerSettings(profile, bindings,
        Objects.requireNonNull(newStickSettings, "stickSettings"), bindingsCustomised, deviceName);
  }

  public ControllerSettings withDeviceName(String newDeviceName) {
    return new ControllerSettings(profile, bindings, stickSettings, bindingsCustomised,
        newDeviceName);
  }
}
