package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UrbanKerbSectionsTest {
    @BeforeAll static void install(){HeadlessGdx.install();}
    @AfterAll static void restore(){HeadlessGdx.restore();}

    @Test void urbanCircuitAndPitRoadHaveNoRacingPerimeterPaint(){
        var circuits=PlayableCircuit.production();
        var c=circuits.stream().filter(x->x.descriptor().id().equals("arteixo")).findFirst().orElseThrow().definition();
        assertSame(RoadEdgePaint.STREET,RoadEdgePaint.forCircuit(c));
        var terrain=new PracticeTrackTerrainRenderer(c);
        var street=new PitLaneRenderer(c.pitLane(),TerrainMaterial.RALLY_FINE,RoadEdgePaint.forCircuit(c));
        var race=new PitLaneRenderer(c.pitLane(),TerrainMaterial.RALLY_FINE,RoadEdgePaint.CIRCUIT);
        try{
            assertTrue(terrain.kerbStrips().isEmpty(),"no white or red track perimeter mesh");
            assertEquals(race.laneBandVertexCount(),street.laneBandVertexCount());
            assertEquals(race.buildingCount(),street.buildingCount());
            // Only the two continuous edge strips are gone: two quads of four vertices each.
            assertEquals(8*(c.pitLane().sampleCount()-1),race.cachedVertexCount()-street.cachedVertexCount());
            assertTrue(street.cachedMarkingMeshes().stream().mapToInt(TrackMesh::vertexCount).sum()>100,"stalls, apron and signs remain");
            assertTrue(c.runoff().barrier().segmentCount()>2800);
            assertEquals(6,c.startGrid().orElseThrow().slots().size());
        }finally{terrain.dispose();street.dispose();race.dispose();}
        for(var playable:circuits)if(!playable.descriptor().id().equals("arteixo")){
            var circuit=playable.definition();assertSame(RoadEdgePaint.CIRCUIT,RoadEdgePaint.forCircuit(circuit));
            var standard=new PracticeTrackTerrainRenderer(circuit);
            try{assertFalse(standard.kerbStrips().isEmpty());}finally{standard.dispose();}
        }
    }
}
