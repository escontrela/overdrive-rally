package com.davidpe.overdriverally.domain.player;

import java.util.Objects;
import java.util.Optional;

/** Supplies a participant's intent on the authoritative fixed-step clock, independent of devices. */
@FunctionalInterface
public interface DrivingCommandSource {
  /** An empty result means neutral input for the requested tick, not reuse of an old command. */
  Optional<DrivingCommand> commandFor(String participantId, long tick);

  /** Adapts the held input sampled once per render frame (keyboard, Joy-Con or another device). */
  static DrivingCommandSource held(DrivingActions actions) {
    Objects.requireNonNull(actions, "actions");
    return (id, tick) -> Optional.of(new DrivingCommand(id, tick, actions));
  }
}
