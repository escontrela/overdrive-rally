package com.davidpe.overdriverally.domain.player;

import java.util.Objects;

/**
 * Driving intent for one stable participant at one session fixed tick.
 * No pose, velocity, device or transport data: the simulation owns the resulting state.
 */
public record DrivingCommand(String participantId, long tick, DrivingActions actions) {
  public DrivingCommand {
    if (participantId == null || participantId.isBlank()) {
      throw new IllegalArgumentException("participantId must not be blank");
    }
    if (tick < 0) throw new IllegalArgumentException("tick must be non-negative");
    Objects.requireNonNull(actions, "actions");
  }

  public static DrivingCommand neutral(String participantId, long tick) {
    return new DrivingCommand(participantId, tick, DrivingActions.neutral());
  }

  /** A misaddressed, stale or future command must not drive this participant. */
  public DrivingActions actionsFor(String expectedParticipant, long expectedTick) {
    return participantId.equals(expectedParticipant) && tick == expectedTick
        ? actions : DrivingActions.neutral();
  }
}
