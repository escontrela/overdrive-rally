package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.CircuitLandscape;
import com.davidpe.overdriverally.domain.track.CircuitLighting;
import com.davidpe.overdriverally.domain.track.CircuitScenery;
import com.davidpe.overdriverally.domain.track.SceneryPlacement;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TreePlacement;
import java.util.List;
import java.util.stream.Stream;

/** Immutable CPU-only scenery/audience/light preparation. No native graphics resources. */
public record TrackScenePlan(TrackDefinition circuit,CircuitScenery.Mode mode,TimeOfDay time,
    CircuitLandscape landscape,List<TreePlacement> trees,List<SceneryPlacement> placements,
    List<CircuitLighting.Light> lights) {
    public TrackScenePlan {
        trees=List.copyOf(trees);placements=List.copyOf(placements);lights=List.copyOf(lights);
    }
    public static TrackScenePlan prepare(TrackSession session){
        var circuit=session.definition();
        var mode=session.sceneryMode();var time=session.timeOfDay();
        var scenery=circuit.scenery();
        var land=CircuitLandscape.plan(circuit,scenery.zones());
        var trees=Stream.concat(circuit.trees().stream(),land.trees().stream()).toList();
        return new TrackScenePlan(circuit,mode,time,land,trees,scenery.scene(circuit,land,mode),
            time==TimeOfDay.NIGHT?CircuitLighting.plan(circuit,scenery.zones(),land.furniture()):List.of());
    }
    public void requireMatches(TrackSession session){
        if(circuit!=session.definition()||mode!=session.sceneryMode()||time!=session.timeOfDay())
            throw new IllegalArgumentException("Presentation plan does not match the session");
    }
}
