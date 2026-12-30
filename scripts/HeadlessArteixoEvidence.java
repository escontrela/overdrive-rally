package com.badlogic.gdx.backends.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.*;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.race.*;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.infrastructure.gdx.*;
import com.davidpe.overdriverally.infrastructure.gdx.screen.*;

/** Real world/gameplay screenshots of the sports precinct, industrial straight and south junction. */
public final class HeadlessArteixoEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args) throws Exception {
        output=args[0];new java.io.File(output).mkdirs();width=1280;height=720;
        var egl=initializeGraphics();
        try {
            var playable=PlayableCircuit.production().stream().filter(c->c.descriptor().id().equals("arteixo")).findFirst().orElseThrow();
            var setup=new SimpleRaceSetup(CarCatalog.production().cars(),CarCatalog.ASTRA_ID,java.util.List.of(playable),RaceRivalCatalog.production());
            var select=setup.selection();var ids=select.drivers().stream().map(RaceDriver::id).toList();
            captureScreen(new SimpleRaceSetupScreen(input(),r->{},setup),"arteixo-selector");
            for(var time:TimeOfDay.values()){
                var session=new TrackSession(playable.definition());session.configureRace(RaceScore.Phase.RACE,select.drivers(),ids,select.laps(),time,true);
                var input=input();var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.EXTREMA_LEJANA),session,d->{},()->true,d->{},null,null,select.player());
                try {
                    screen.show();screen.resize(width,height);
                    var f=TrackScreen.class.getDeclaredField("followCamera");f.setAccessible(true);var camera=(FollowCamera)f.get(screen);
                    var t=session.definition().track();
                    for(var view:new float[][]{{-105,-6},{-135,-55},{95,-265},{218,30},{-80,432}}){
                        float s=TrackDistanceScale.WORLD_UNITS_PER_METRE;
                        camera.reset(view[0]*s,-view[1]*s);input.poll();screen.render(0);
                        if(Gdx.gl.glGetError()!=0)throw new IllegalStateException("GL error");
                        save("arteixo-"+(int)view[0]+"-"+(int)view[1]+"-"+time);
                    }
                }finally{screen.dispose();}
            }
        }finally{closeGraphics(egl);}
    }
}
