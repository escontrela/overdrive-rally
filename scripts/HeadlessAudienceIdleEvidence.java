package com.badlogic.gdx.backends.lwjgl3;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.CircuitAudience;
import com.davidpe.overdriverally.domain.track.CircuitScenery;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/** Renders real sequential frames with a stopped car, then checks the pause and resume path. */
public final class HeadlessAudienceIdleEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args) throws Exception {
        output=args.length>0?args[0]:"/tmp/ove219-idle";
        Files.createDirectories(Path.of(output));width=1280;height=720;
        var egl=initializeGraphics();
        try {
            var c=TrackDefinition.FIRST_CIRCUIT;
            var crowd=CircuitAudience.plan(c,c.scenery(),c.landscape(),CircuitScenery.Mode.COMPETITION);
            var anchor=crowd.clusters().stream().min(java.util.Comparator.comparingDouble(g->
                Math.abs(g.anchor().progress()-c.track().centerlineLength()*.42f))).orElseThrow().anchor();
            var road=c.track().pointAt(c.track().progressAt(anchor.x(),anchor.y()));
            var s=new TrackSession(c);
            var drivers=new ArrayList<RaceDriver>();drivers.add(new RaceDriver("player","Player",CarCatalog.astra()));
            drivers.addAll(RaceRivalCatalog.production());
            s.configureRace(RaceScore.Phase.RACE,drivers,drivers.stream().map(RaceDriver::id).toList(),3,TimeOfDay.DAY,true);
            for(int t=0;t<360;t++)s.step(DrivingActions.neutral(),1d/120);
            s.astra().setPosition(road.x(),road.y());s.astra().setVelocity(0,0);
            for(int t=0;t<120;t++)s.step(DrivingActions.neutral(),1d/120);
            var paused=new AtomicBoolean(false);
            var input=input();
            var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.CERCANA),
                s,d->{},paused::get,d->{},null,null,CarCatalog.astra());
            try {
                screen.show();screen.resize(width,height);
                var field=TrackScreen.class.getDeclaredField("followCamera");
                field.setAccessible(true);
                ((FollowCamera)field.get(screen)).reset((anchor.x()+road.x())/2,(anchor.y()+road.y())/2);
                for(int frame=0;frame<48;frame++){
                    input.poll();screen.render(1f/24);
                    save(String.format("idle-%03d",frame));
                }
                paused.set(true);
                for(int frame=0;frame<12;frame++){input.poll();screen.render(1f/24);}
                save("paused");
                paused.set(false);
                for(int frame=0;frame<12;frame++){input.poll();screen.render(1f/24);}
                save("resumed");
            }finally{screen.dispose();}
        }finally{closeGraphics(egl);}
    }
}
