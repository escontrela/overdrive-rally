package com.davidpe.overdriverally.infrastructure.gdx.scenery;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UrbanKerbSectionsTest {
    @Test void raceLaneAtPonteUsesOnlyThinWhiteEdgesAndOtherCornersKeepPianos(){
        var c=PlayableCircuit.production().stream().filter(x->x.descriptor().id().equals("arteixo")).findFirst().orElseThrow().definition();
        var t=c.track();var sections=c.sceneryConfiguration().landscape().plainKerbSections();
        var strips=PracticeTrackGeometry.kerbStrips(t,TrackSurface.KERB_WIDTH,3,32,sections);
        for(var strip:strips){
            float step=t.centerlineLength()/strip.blocks();int inside=0,red=0;
            for(int k=0;k<strip.blocks();k++){
                float s=(k+.5f)*step;boolean plain=sections.stream().anyMatch(x->x.contains(s));
                float packed=strip.mesh().packedColor(k*4);
                if(plain){
                    inside++;
                    assertEquals(Float.floatToIntBits(PracticeTrackGeometry.KERB_WHITE_PACKED),Float.floatToIntBits(packed));
                    // Distance between the inner and outer vertices is the thin edge line,
                    // allowing a tapered transition at either interval boundary.
                    float width=(float)Math.hypot(strip.mesh().vertexX(k*4)-strip.mesh().vertexX(k*4+1),
                            strip.mesh().vertexY(k*4)-strip.mesh().vertexY(k*4+1));
                    if(sections.stream().anyMatch(x->x.contains(s-step)))
                        assertEquals(3,width,.05);
                }else if(Float.floatToIntBits(packed)==Float.floatToIntBits(PracticeTrackGeometry.KERB_RED_PACKED))red++;
            }
            assertTrue(inside>30);assertTrue(red>0);
        }
    }
}
