package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.CircuitLandscape;
import com.davidpe.overdriverally.domain.track.TrackDefinition;

/** Presentation choice shared by the main-road and pit-road renderers. Street circuits use
 * their mapped lane dividers and painted crosswalks, not racing perimeter lines or pianos.
 * The authoritative TrackSurface, pit layout and physical barriers remain untouched. */
public enum RoadEdgePaint {
    CIRCUIT, STREET;
    public static RoadEdgePaint forCircuit(TrackDefinition circuit){
        return circuit.sceneryConfiguration().landscape().theme()==CircuitLandscape.GroundTheme.URBAN
                ? STREET : CIRCUIT;
    }
    boolean drawsBoundaries(){return this==CIRCUIT;}
}
