package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** World-space layout of the start gantry and staggered painted grid behind the existing finish.
 * Presentation only: it does not add checkpoints, obstacles or change vehicle spawn.
 */
public record StartGridLayout(Frame gantry, float supportHalfSpan, List<Slot> slots) {
  public static final float SLOT_LENGTH = 84f;
  public static final float SLOT_WIDTH = 52f;
  private static final float GANTRY_BEHIND_FINISH = 48f;
  private static final float POLE_BEHIND_FINISH = 128f;
  private static final float GRID_SPACING = 90f;
  private static final int GRID_SIZE = 6;
  private static final float SUPPORT_CLEARANCE = TrackSurface.KERB_WIDTH + 12f;

  public StartGridLayout {
    Objects.requireNonNull(gantry, "gantry");
    slots = List.copyOf(slots);
    if (!Float.isFinite(supportHalfSpan) || supportHalfSpan <= 0) {
      throw new IllegalArgumentException("Invalid gantry span");
    }
  }

  /** Positive local along is the driving direction; positive across is track-left. */
  public record Frame(TrackPoint centre, TrackPoint forward) {
    public Frame {
      Objects.requireNonNull(centre, "centre");
      Objects.requireNonNull(forward, "forward");
    }
    public TrackPoint point(float along, float across) {
      return new TrackPoint(centre.x() + forward.x() * along - forward.y() * across,
          centre.y() + forward.y() * along + forward.x() * across);
    }
  }

  /** Grid position identity is independent from any particular car. */
  public record Slot(int position, Frame frame) { }

  /** Return absent for a circuit/finish without room for the planned straight grid. */
  public static java.util.Optional<StartGridLayout> plan(PracticeTrack track, FinishLine finish) {
    Objects.requireNonNull(track, "track");
    Objects.requireNonNull(finish, "finish");
    float halfWidth = track.halfWidth();
    float lateral = halfWidth * 0.50f;
    if (lateral + SLOT_WIDTH / 2f >= halfWidth || lateral <= SLOT_WIDTH / 2f) {
      return java.util.Optional.empty();
    }
    float finishProgress = track.progressAt(finish.center().x(), finish.center().y());
    Frame gantry = frameAt(track, finishProgress - GANTRY_BEHIND_FINISH, 0);
    List<Slot> slots = new ArrayList<>();
    for (int i = 0; i < GRID_SIZE; i++) {
      float progress = finishProgress - POLE_BEHIND_FINISH - i * GRID_SPACING;
      Frame slot = frameAt(track, progress, (i % 2 == 0 ? 1f : -1f) * lateral);
      // The reference is a straight, not a row of floating boxes spanning a turn.
      float alignment = slot.forward().x() * gantry.forward().x()
          + slot.forward().y() * gantry.forward().y();
      if (alignment < 0.995f || !insideAsphalt(track, slot)) {
        return java.util.Optional.empty();
      }
      slots.add(new Slot(i + 1, slot));
    }
    return java.util.Optional.of(new StartGridLayout(gantry, halfWidth + SUPPORT_CLEARANCE, slots));
  }

  private static Frame frameAt(PracticeTrack track, float progress, float across) {
    Frame centre = new Frame(track.pointAt(progress), track.tangentAt(progress));
    return new Frame(centre.point(0, across), centre.forward());
  }

  private static boolean insideAsphalt(PracticeTrack track, Frame frame) {
    for (float a : new float[]{-SLOT_LENGTH / 2f, SLOT_LENGTH / 2f}) {
      for (float d : new float[]{-SLOT_WIDTH / 2f, SLOT_WIDTH / 2f}) {
        TrackPoint corner = frame.point(a, d);
        if (!track.isAsphalt(corner.x(), corner.y())) return false;
      }
    }
    return true;
  }
}
