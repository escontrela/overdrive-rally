package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.SceneryPlacement;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CinematicLightingTest {
    @Test void dayAndNightUseDistinctVisualProfiles() {
        var day=VisualLightingProfile.forTime(TimeOfDay.DAY);
        var night=VisualLightingProfile.forTime(TimeOfDay.NIGHT);
        assertTrue(day.foliageScatter()>night.foliageScatter());
        assertTrue(day.contactOpacity()>night.contactOpacity());
        assertEquals(0f,day.atmosphere());
        assertTrue(day.sunShadowOpacity()>0f);
        assertEquals(0f,night.sunShadowOpacity());
        assertTrue(night.atmosphere()>0f && night.atmosphere()<1f);
        assertTrue(day.contrast()>1f && night.contrast()>1f);
        assertTrue(day.filmGrain()>0 && day.filmGrain()<.02f);
        assertTrue(night.filmGrain()>0 && night.filmGrain()<.02f);
    }

    @Test void occlusionMaskFallsOffAndDoesNotPaintBeyondItsFootprint() {
        assertEquals(1f,ContactOcclusionRenderer.maskAlpha(0,0));
        assertEquals(0f,ContactOcclusionRenderer.maskAlpha(1,0),1e-6f);
        assertEquals(0f,ContactOcclusionRenderer.maskAlpha(1,1),1e-6f);
        assertTrue(ContactOcclusionRenderer.maskAlpha(.65f,0)>
                ContactOcclusionRenderer.maskAlpha(.9f,0));
        assertEquals(ContactOcclusionRenderer.maskAlpha(.75f,.6f),
                ContactOcclusionRenderer.maskAlpha(-.75f,-.6f),1e-6f);
    }

    @Test void staticOcclusionRespectsPlacementAndSkipsFlatSurfaces() {
        var center=new TrackPoint(30,40);
        var car=new SceneryPlacement(SceneryPlacement.Kind.CAR,center,70,30,50,1);
        var f=ContactOcclusionRenderer.footprint(car);
        assertEquals(30,f.x()); assertEquals(40,f.y()); assertEquals(70,f.rotation());
        assertTrue(f.width()>car.width() && f.height()>car.height() && f.weight()>0);
        for (var kind : new SceneryPlacement.Kind[]{SceneryPlacement.Kind.PARKING,
                SceneryPlacement.Kind.TERRACE,SceneryPlacement.Kind.GRANDSTAND,SceneryPlacement.Kind.SPECTATOR}) {
            assertEquals(0f,ContactOcclusionRenderer.footprint(
                    new SceneryPlacement(kind,center,0,20,20,0)).weight());
        }
    }

    @Test void sunDirectionIsWorldFixedAndHeightControlsReach() {
        var low=SunShadowProjection.project(0,0,30,60,0,10,1,false);
        var high=SunShadowProjection.project(0,0,30,60,90,30,1,false);
        var turned=SunShadowProjection.project(0,0,30,60,90,10,1,false);
        assertEquals(low.x(),turned.x()); assertEquals(low.y(),turned.y());
        assertTrue(high.x()>low.x() && high.y()<low.y());
        assertTrue(low.x()>0 && low.y()<0);
        assertTrue(low.width()>30 && low.height()>60);
        assertEquals(90,turned.rotation());
        assertNotEquals(low.width(),turned.width());
    }

    @Test void daytimeCastersUseTallGeometryAndIgnoreFlatMarkings() {
        var track=com.davidpe.overdriverally.domain.track.TrackDefinition.FIRST_CIRCUIT;
        var flat=new SceneryPlacement(SceneryPlacement.Kind.PARKING,new TrackPoint(12,21),0,100,100,0);
        var raised=new SceneryPlacement(SceneryPlacement.Kind.BUILDING,new TrackPoint(12,21),0,100,100,0);
        var base=ContactOcclusionRenderer.sunCasters(java.util.List.of(flat),java.util.List.of(),track);
        var result=ContactOcclusionRenderer.sunCasters(java.util.List.of(flat,raised),java.util.List.of(),track);
        assertEquals(base.size()+1,result.size());
        assertTrue(result.getFirst().x()>12 && result.getFirst().y()<21);
    }

    @Test void bloomUsesHalfResolutionAndSoftStableSeed() {
        assertArrayEquals(new int[]{400,300},SelectiveBloom.dimensions(800,600));
        assertArrayEquals(new int[]{960,720},SelectiveBloom.dimensions(3840,2880));
        assertArrayEquals(new int[]{960,240},SelectiveBloom.dimensions(4000,1000));
        assertEquals(1f,SelectiveBloom.seedAlpha(0,0));
        assertEquals(0f,SelectiveBloom.seedAlpha(1,0));
        assertTrue(SelectiveBloom.seedAlpha(.4f,0)>SelectiveBloom.seedAlpha(.8f,0));
        assertEquals(SelectiveBloom.seedAlpha(.6f,.2f),SelectiveBloom.seedAlpha(-.6f,-.2f));
        assertTrue(VisualLightingProfile.forTime(TimeOfDay.NIGHT).bloomIntensity()>
            VisualLightingProfile.forTime(TimeOfDay.DAY).bloomIntensity());
    }

    @Test void framebufferResolutionIsBoundedWithoutUpscalingOrAspectDistortion() {
        assertEquals(1f,WorldColorGrade.targetScale(800,600));
        assertEquals(1f,WorldColorGrade.targetScale(1920,1440));
        assertEquals(.5f,WorldColorGrade.targetScale(3840,2880));
        assertEquals(.48f,WorldColorGrade.targetScale(4000,1000),1e-6f);
    }
}
