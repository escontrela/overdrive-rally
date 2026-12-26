package com.badlogic.gdx.backends.lwjgl3;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

/** Real TrackScreen comparisons of one circuit, same camera/location, different attendance profile.
 * Compile with HeadlessSimpleRaceEvidence; the fixture only positions the car for the screenshots. */
public final class HeadlessAudienceEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args) throws Exception {
        output=args.length>0?args[0]:"/tmp/ove217-audience";
        Files.createDirectories(Path.of(output));
        width=1280;height=720;distance=CameraDistance.CERCANA;
        var egl=initializeGraphics();
        try {
            var c=TrackDefinition.FIRST_CIRCUIT;
            var scenery=c.scenery();
            var landscape=c.landscape();
            var audience=CircuitAudience.plan(c,scenery,landscape,CircuitScenery.Mode.COMPETITION);
            var stand=c.grandstands().getFirst().bounds();
            var group=audience.clusters().stream().min(java.util.Comparator.comparingDouble(g ->
                    Math.abs(g.anchor().progress()-c.track().centerlineLength()*.42f))).orElseThrow().anchor();
            var lot=scenery.zones().stream().filter(z->z.kind()==CircuitScenery.ZoneKind.PARKING).findFirst().orElseThrow();
            for(var time:TimeOfDay.values()){
                // The day comparison shows all three areas; the event night view checks crowd lighting.
                for(boolean event:new boolean[]{false,true}){
                    var mode=event?"race":"training";
                    if(time==TimeOfDay.NIGHT && !event)continue;
                    var sites=new TrackPoint[]{new TrackPoint(stand.centerX(),stand.centerY()),
                            new TrackPoint(group.x(),group.y()),lot.center()};
                    for(int i=0;i<sites.length;i++){
                        if(time==TimeOfDay.NIGHT && i==2)continue;
                        var s=new TrackSession(c);
                        if(event){
                            var drivers=new ArrayList<RaceDriver>();drivers.add(new RaceDriver("player","Player",CarCatalog.astra()));
                            drivers.addAll(RaceRivalCatalog.production());
                            s.configureRace(RaceScore.Phase.RACE,drivers,drivers.stream().map(RaceDriver::id).toList(),3,time,true);
                            for(int t=0;t<360;t++)s.step(DrivingActions.neutral(),1d/120);
                        }else s.configureTimeOfDay(time);
                        var p=sites[i];var road=c.track().pointAt(c.track().progressAt(p.x(),p.y()));
                        s.astra().setPosition(road.x(),road.y());s.astra().setVelocity(0,0);
                        // Sync the presentation from the real session (no modified renderer).
                        for(int t=0;t<120;t++)s.step(DrivingActions.neutral(),1d/120);
                        var name=mode+"-"+time+"-"+new String[]{"stands","fence","parking"}[i];
                        if(i==2){distance=CameraDistance.EXTREMA_LEJANA;captureView(s,name,p.x(),p.y());}
                        else{
                            distance=CameraDistance.CERCANA;
                            captureView(s,name,(p.x()+road.x())/2,(p.y()+road.y())/2);
                        }
                    }
                }
            }
        }finally{closeGraphics(egl);}
    }
    private static void captureView(TrackSession session,String name,float x,float y) throws Exception {
        var input=input();
        var screen=new TrackScreen(input,r->{},new CameraDistanceState(distance),session,
                d->{},()->true,d->{},null,null,CarCatalog.astra());
        try {
            screen.show();screen.resize(width,height);
            var field=TrackScreen.class.getDeclaredField("followCamera");
            field.setAccessible(true);
            ((FollowCamera)field.get(screen)).reset(x,y);
            input.poll();screen.render(0f);save(name);
        } finally {screen.dispose();}
    }
}
