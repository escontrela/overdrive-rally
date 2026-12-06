package com.davidpe.overdriverally.domain.track;

import java.util.List;

/**
 * Braking approaches of the single active Practice Track, expressed on the existing sector
 * contract ({@code docs/tracks/practice-track-geometry.json}). Entry progress values are the
 * documented generic arc-length starts of the curve sections, not new duplicated geometry:
 *
 * <ul>
 *   <li>S01 first chicane — long bottom-straight approach, all three distances fit.</li>
 *   <li>S02 lower-left sweep — approach is the exit of S01, so the straightness rule omits it.</li>
 *   <li>S03 left-arm chicane — approach is the S02 sweep, also omitted.</li>
 *   <li>S04 first upper-left curve — long left-arm approach, all three distances fit.</li>
 *   <li>S05 linked second upper curve — approach is still inside S04, omitted.</li>
 *   <li>S07 link chicane — long diagonal approach, all three distances fit.</li>
 *   <li>S09 right-hand U turn — long top-straight approach, all three distances fit.</li>
 * </ul>
 *
 * <p>S06 is a diagonal straight, S08 is the top straight and S10 is the closing straight, so they
 * are not braking zones. The list is ordered by driving direction.
 */
public final class PracticeTrackBrakingZones {

    public static final List<BrakingZone> ZONES = List.of(
            new BrakingZone("S01-chicane", 4514.0f, TurnDirection.RIGHT,
                    null, BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("S02-lower-sweep", 6591.7f, TurnDirection.RIGHT,
                    null, BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("S03-arm-chicane", 9307.1f, TurnDirection.RIGHT,
                    null, BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("S04-upper-left", 14179.7f, TurnDirection.LEFT,
                    null, BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("S05-linked-upper", 17545.2f, TurnDirection.RIGHT,
                    null, BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("S07-link-chicane", 25630.8f, TurnDirection.LEFT,
                    null, BrakingZone.DEFAULT_DISTANCES_METRES),
            // The outside (left/north) placement of this U-turn approach enters the upper HUD
            // bands (lap timer and minimap) while the camera anticipates the car at speed. The
            // inside/right side is clear grass and keeps every 150/100/50 plate readable at all
            // four zoom levels, so the HUD-safe side takes precedence over the usual outside side.
            new BrakingZone("S09-u-turn", 33625.6f, TurnDirection.RIGHT,
                    TrackSide.RIGHT_OF_TRAVEL, BrakingZone.DEFAULT_DISTANCES_METRES));

    private PracticeTrackBrakingZones() {
    }
}
