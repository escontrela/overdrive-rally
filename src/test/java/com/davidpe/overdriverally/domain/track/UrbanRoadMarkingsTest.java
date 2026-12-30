package com.davidpe.overdriverally.domain.track;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UrbanRoadMarkingsTest {
    @Test void laneDashesFollowEachStraightSegmentAndRespectNarrowPaths(){
        float s=TrackDistanceScale.WORLD_UNITS_PER_METRE;
        var line=List.of(new TrackPoint(0,0),new TrackPoint(13*s,0),new TrackPoint(13*s,18*s));
        var dashes=UrbanRoadMarkings.secondaryDashes(line,6*s);
        assertTrue(dashes.size()>=5);
        for(var d:dashes){
            assertTrue(Math.abs(d.y1())<.01&&Math.abs(d.y2())<.01
                ||Math.abs(d.x1()-13*s)<.01&&Math.abs(d.x2()-13*s)<.01);
            assertTrue(Math.hypot(d.x2()-d.x1(),d.y2()-d.y1())<=2.5*s+.02);
            assertEquals(.15*s,d.width(),.02);
        }
        assertTrue(dashes.getFirst().x1()>=s-.01);
        assertTrue(dashes.getLast().y2()<=17*s+.01);
        assertTrue(UrbanRoadMarkings.secondaryDashes(line,3*s).isEmpty());
    }
}
