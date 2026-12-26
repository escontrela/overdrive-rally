package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.SceneryPlacement;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpectatorIdleTest {
    private static SceneryPlacement person(float x, float size) {
        return new SceneryPlacement(SceneryPlacement.Kind.SPECTATOR,
                new TrackPoint(x,-201),45,size,size,2);
    }

    @Test void movementIsBoundedAsynchronousDeterministicAndOnlyForPeople() {
        var standing = SpectatorIdle.forPlacement(person(135,20));
        var seated = SpectatorIdle.forPlacement(person(145,14));
        assertEquals(standing,SpectatorIdle.forPlacement(person(135,20)));
        assertNotEquals(standing.phase(),seated.phase());
        assertNotEquals(standing.radiansPerSecond(),seated.radiansPerSecond());
        assertTrue(seated.radius()<standing.radius());
        assertNotEquals(standing.displacement(0),standing.displacement(.5));
        for(var motion:new SpectatorIdle.Motion[]{standing,seated})
            for(int i=0;i<2000;i++){
                double shift=motion.displacement(i*.011);
                assertTrue(Math.hypot(motion.dx()*shift,motion.dy()*shift)<=motion.radius()+1e-5);
            }
        var car=new SceneryPlacement(SceneryPlacement.Kind.CAR,new TrackPoint(135,-201),0,34,65,2);
        assertNull(SpectatorIdle.forPlacement(car));
    }

    @Test void pauseDoesNotAdvanceAndFrameRatesHaveSameIdlePosition() {
        var motion=SpectatorIdle.forPlacement(person(28,20));
        float previous=Float.NaN;
        for(int fps:new int[]{30,60,120}){
            var clock=new SpectatorIdle.Clock();
            for(int i=0;i<fps*3;i++)clock.advance(1f/fps,true);
            float value=motion.displacement(clock.seconds());
            if(!Float.isNaN(previous))assertEquals(previous,value,1e-5);
            previous=value;
            for(int i=0;i<fps;i++)clock.advance(1f/fps,false);
            assertEquals(value,motion.displacement(clock.seconds()),0f);
            clock.advance(Float.NaN,true);clock.advance(-1f,true);
            assertEquals(value,motion.displacement(clock.seconds()),0f);
            clock.advance(.1f,true);
            assertNotEquals(value,motion.displacement(clock.seconds()));
        }
    }
}
