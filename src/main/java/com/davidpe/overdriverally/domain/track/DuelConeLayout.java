package com.davidpe.overdriverally.domain.track;

import java.util.List;
import com.davidpe.overdriverally.domain.collision.Aabb;

/** Session-mode layout: move the practice slalom row to one clear roadside edge for a duel. */
public final class DuelConeLayout {
  private DuelConeLayout() {}

  public static List<ConePlacement> placements(TrackDefinition definition) {
    var original = definition.cones();
    if (original.stream().noneMatch(DuelConeLayout::centreRow)) return original;
    for (float side : new float[] {1f, -1f}) {
      var candidate = original.stream()
          .map(cone -> centreRow(cone) ? roadside(definition.track(), cone, side) : cone)
          .toList();
      if (clear(definition, candidate)) return candidate;
    }
    throw new IllegalStateException("No clear roadside for duel cone row");
  }

  private static boolean centreRow(ConePlacement cone) {
    return PracticeTrackCenterlineCones.GROUP_ID.equals(cone.groupId());
  }

  private static ConePlacement roadside(PracticeTrack track, ConePlacement cone, float side) {
    var centre = track.pointAt(cone.progress());
    var tangent = track.tangentAt(cone.progress());
    float lateral = side * (track.halfWidth() + ConePlacement.HALF_EXTENT + 2f);
    return new ConePlacement(cone.id(), cone.groupId(), cone.progress(), lateral,
        centre.x() - tangent.y() * lateral, centre.y() + tangent.x() * lateral,
        cone.headingDegrees());
  }

  private static Aabb panelBounds(BrakingPanel panel) {
    float x = panel.position().x(), y = panel.position().y();
    float half = Math.max(BrakingPanelPlanner.PANEL_WIDTH_ACROSS,
        BrakingPanelPlanner.PANEL_LENGTH_ALONG) / 2f + ConeTrackPlanner.PANEL_MARGIN;
    return new Aabb(x - half, y - half, x + half, y + half);
  }

  private static boolean clear(TrackDefinition definition, List<ConePlacement> placements) {
    var track = definition.track();
    var panels = definition.planBrakingPanels().panels();
    for (var cone : placements) {
      if (!centreRow(cone)) continue;
      var bounds = cone.bounds();
      if (definition.obstacles().stream().filter(o -> bounds.intersects(o.bounds()))
          .flatMap(o -> o.pieces().stream()).anyMatch(piece -> bounds.intersects(piece.bounds()))
          || panels.stream().anyMatch(panel -> bounds.intersects(panelBounds(panel)))) return false;
      for (var other : placements) {
        if (!cone.id().equals(other.id()) && bounds.intersects(other.bounds())) return false;
      }
      float half = ConePlacement.HALF_EXTENT;
      for (float along : new float[]{-half, half}) {
        for (float across : new float[]{-half, half}) {
          float x = cone.centerX() + cone.forwardX() * along - cone.forwardY() * across;
          float y = cone.centerY() + cone.forwardY() * along + cone.forwardX() * across;
          if (track.isAsphalt(x, y)) return false;
        }
      }
    }
    return true;
  }
}
