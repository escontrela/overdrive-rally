package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.SpaCircuit;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AsphaltWearMeshTest {
    @Test void wearFitsTheRealTrackAndClosesAllChunksWithoutGaps() {
        for(var definition:java.util.List.of(TrackDefinition.FIRST_CIRCUIT,SpaCircuit.create())) {
            var track=definition.track();
            int segments=Math.max(1024,(int)Math.ceil(track.centerlineLength()/40f));
            var chunks=AsphaltWearMesh.build(track,segments);
            int steps=0;
            final int rails=7;
            for(int c=0;c<chunks.size();c++){
                TrackMesh mesh=chunks.get(c),next=chunks.get((c+1)%chunks.size());
                assertTrue(mesh.vertexCount()<PracticeTrackTerrainRenderer.BATCH_VERTICES);
                for(short i:mesh.triangles())assertTrue(i>=0&&i<mesh.vertexCount());
                for(int r=0;r<rails;r++){
                    int last=mesh.vertexCount()-rails+r;
                    assertEquals(mesh.vertexX(last),next.vertexX(r),0f);
                    assertEquals(mesh.vertexY(last),next.vertexY(r),0f);
                    assertEquals(mesh.packedColor(last),next.packedColor(r),0f);
                }
                for(int v=0;v<mesh.vertexCount();v++){
                    int rail=v%rails;
                    int alpha=(Float.floatToRawIntBits(mesh.packedColor(v))>>>24)&255;
                    assertTrue(alpha<=32);
                    if(rail==0||rail==rails-1)assertEquals(0,alpha);
                    var p=track.pointAt(track.centerlineLength()*((steps+v/rails)%segments)/segments);
                    float dx=mesh.vertexX(v)-p.x(),dy=mesh.vertexY(v)-p.y();
                    assertTrue(Math.hypot(dx,dy)<=track.halfWidth()+.02);
                }
                steps+=mesh.vertexCount()/rails-1;
            }
            assertEquals(segments,steps);
        }
    }
}
