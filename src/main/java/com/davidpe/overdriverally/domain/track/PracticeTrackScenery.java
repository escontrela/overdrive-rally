package com.davidpe.overdriverally.domain.track;

import java.util.List;
import static com.davidpe.overdriverally.domain.track.CircuitScenery.ZoneKind.*;
import static com.davidpe.overdriverally.domain.track.TrackSide.*;

/** Monza's authored distribution; the generic planner handles placement and mode occupancy. */
final class PracticeTrackScenery {
    private PracticeTrackScenery() {}
    static final CircuitScenery.Configuration CONFIGURATION = new CircuitScenery.Configuration(
            List.of(
                    new CircuitScenery.ZoneRequest(CAMP, .13f, RIGHT_OF_TRAVEL, 0),
                    new CircuitScenery.ZoneRequest(PARKING, .24f, LEFT_OF_TRAVEL, 1),
                    new CircuitScenery.ZoneRequest(CAMP, .40f, LEFT_OF_TRAVEL, 2),
                    new CircuitScenery.ZoneRequest(CAMP, .57f, LEFT_OF_TRAVEL, 1),
                    new CircuitScenery.ZoneRequest(PARKING, .72f, LEFT_OF_TRAVEL, 3),
                    new CircuitScenery.ZoneRequest(CAMP, .87f, LEFT_OF_TRAVEL, 3),
                    new CircuitScenery.ZoneRequest(BAR, .32f, RIGHT_OF_TRAVEL, 0),
                    new CircuitScenery.ZoneRequest(BAR, .64f, LEFT_OF_TRAVEL, 2)),
            CircuitScenery.Density.TRAINING, CircuitScenery.Density.TRAINING,
            new CircuitScenery.Density(16, 5));
}
