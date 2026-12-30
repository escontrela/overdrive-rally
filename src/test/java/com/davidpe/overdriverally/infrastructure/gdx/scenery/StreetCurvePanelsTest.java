package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.ArteixoCircuit;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackDistanceScale;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StreetCurvePanelsTest {
    private static TrackDefinition arteixo;
    @BeforeAll static void install() {HeadlessGdx.install();arteixo=ArteixoCircuit.create();}
    @AfterAll static void restore() {HeadlessGdx.restore();}

    @Test void eachCurvedRunUsesSeparatedForwardPointingPanelsButRetainsStraightRails() {
        var policy=StreetCurvePanels.forCircuit(arteixo);
        var barrier=arteixo.runoff().barrier();
        int curved=0, straight=0, signs=0;
        var centers=new ArrayList<StreetCurvePanels.Panel>();
        for(var run:barrier.runs()) {
            var points=run.points();
            var mask=policy.curvedSegments(run);
            for(int i=0;i<run.segmentCount();i++){
                if(!mask[i]){straight++;continue;}
                int first=i;
                while(i+1<run.segmentCount()&&mask[i+1])i++;
                curved+=i-first+1;
                List<StreetCurvePanels.Panel> panels=policy.panels(points,first,i+1);
                assertEquals(panels,policy.panels(points,first,i+1));
                signs+=panels.size();
                for(int j=0;j<panels.size();j++){
                    var p=panels.get(j);
                    var t=arteixo.track().tangentAt(arteixo.track().progressAt(p.x(),p.y()));
                    assertTrue(t.x()*p.towardX()+t.y()*p.towardY()>0, "arrows follow racing direction");
                    if(j>0){
                        var prev=panels.get(j-1);
                        assertTrue(Math.hypot(p.x()-prev.x(),p.y()-prev.y())>p.halfLength()+prev.halfLength()-.5f,
                                "visible separation");
                    }
                    centers.add(p);
                }
            }
        }
        assertTrue(curved>200);
        assertTrue(straight>200);
        assertTrue(signs>50);
        // The major junctions on the supplied urban reference are all delineated.
        float scale=TrackDistanceScale.WORLD_UNITS_PER_METRE;
        for(var location:new float[][]{{-110,548},{250,274},{-7,-403},{-210,-292}}) {
            assertTrue(centers.stream().anyMatch(p->Math.hypot(p.x()-location[0]*scale,p.y()+location[1]*scale)<40*scale),
                    "panels at junction "+location[0]+","+location[1]);
        }
        var original=List.copyOf(barrier.obstacles());
        var renderer=new GuardBarrierRenderer(arteixo);
        try{
            assertTrue(renderer.cachedVertexCount()>0);
            assertTrue(renderer.cachedMeshes().stream().allMatch(m->m.vertexCount()<=GuardBarrierRenderer.MAX_CHUNK_VERTICES));
            assertEquals(original,arteixo.runoff().barrier().obstacles());
        } finally {renderer.dispose();}
    }

    @Test void permanentCircuitMeshIsUnchanged() {
        var monza=TrackDefinition.FIRST_CIRCUIT;
        assertNull(StreetCurvePanels.forCircuit(monza));
        var old=new GuardBarrierRenderer(monza.runoff().barrier());
        var current=new GuardBarrierRenderer(monza);
        try{
            assertEquals(old.cachedChunkCount(),current.cachedChunkCount());
            for(int i=0;i<old.cachedChunkCount();i++){
                assertArrayEquals(old.cachedMeshes().get(i).rawVertices(),current.cachedMeshes().get(i).rawVertices());
                assertArrayEquals(old.cachedMeshes().get(i).rawTriangles(),current.cachedMeshes().get(i).rawTriangles());
            }
        }finally{old.dispose();current.dispose();}
    }
}
