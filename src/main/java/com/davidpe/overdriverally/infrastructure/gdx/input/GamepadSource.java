package com.davidpe.overdriverally.infrastructure.gdx.input;

import java.util.List;

/**
 * Source of the currently connected gamepads (OVE-184/185, adapted from Cosmic Aces).
 *
 * <p>It is polled once per frame instead of installing global listeners, which keeps ownership in
 * one place and avoids listener accumulation when screens are replaced. A source may return an
 * empty list at any time; that is a normal state, not an error. The composition root polls the
 * shared {@link GameInput} once per frame and this source is only read from there.
 */
public interface GamepadSource {

  List<GamepadDevice> devices();
}
