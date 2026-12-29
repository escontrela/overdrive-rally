package com.badlogic.gdx.backends.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.application.race.SimpleRaceSetup;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.CircuitScenery;
import com.davidpe.overdriverally.domain.track.CircuitLandscape;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;

import java.nio.file.Files;
import java.nio.file.Path;

/** Actual TrackScreen render on the EGL evidence backend; same fixture works before and after OVE-225. */
public final class HeadlessCinematicLightingEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args) throws Exception {
        output=args[0]; Files.createDirectories(Path.of(output));
        var egl=initializeGraphics();
        try {
            if(args.length>1 && args[1].equals("foliage")) {
                foliage();
                return;
            }
            var cars=CarCatalog.production();
            for(var playable:PlayableCircuit.simpleRaceProduction()) {
                var setup=new SimpleRaceSetup(cars.cars(),CarCatalog.ASTRA_ID,
                        java.util.List.of(playable),RaceRivalCatalog.production());
                var selection=setup.selection();
                var track=playable.definition();
                String name=playable.descriptor().id();
                for(var time:TimeOfDay.values()) {
                    var session=new TrackSession(track);
                    var ids=selection.drivers().stream().map(RaceDriver::id).toList();
                    session.configureRace(RaceScore.Phase.RACE,selection.drivers(),ids,selection.laps(),time,true);
                    var stand=track.grandstands().get(0).bounds();
                    var car=session.astra().snapshot();
                    float x=car.x(),y=car.y();
                    for(var view:session.raceRivalViews()){x+=view.pose().x();y+=view.pose().y();}
                    x/=ids.size();y/=ids.size();
                    width=1280;height=720;
                    distance=CameraDistance.LEJANA;
                    captureAt(session,selection.player(),name+"-grid-"+time,x,y);
                    distance=CameraDistance.EXTREMA_LEJANA;
                    captureAt(session,selection.player(),name+"-stand-"+time,(stand.centerX()+x)/2,(stand.centerY()+y)/2);
                    var zone=track.scenery().zones().stream()
                        .filter(z->z.kind()==CircuitScenery.ZoneKind.BAR).findFirst().orElseThrow();
                    var road=track.track().pointAt(track.track().progressAt(zone.center().x(),zone.center().y()));
                    var input=input();
                    var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.LEJANA),
                            session,d->{},()->true,d->{},null,null,selection.player());
                    try {
                        screen.show();
                        var field=TrackScreen.class.getDeclaredField("followCamera");
                        field.setAccessible(true);
                        var follow=(FollowCamera)field.get(screen);
                        for(var size:new int[][]{{800,600},{1280,720},{800,600}}) {
                            width=size[0];height=size[1];screen.resize(width,height);
                            follow.reset((zone.center().x()+road.x())/2,(zone.center().y()+road.y())/2);
                            input.poll();screen.render(0);
                            int error=Gdx.gl.glGetError();
                            if(error!=0) throw new IllegalStateException("GL error "+error);
                            save(name+"-visitor-"+time);
                        }
                    } finally {screen.dispose();}
                }
            }
        }finally{closeGraphics(egl);}
    }
    /** Monza track-side foliage with both physical cars moving in a duel, not a mockup. */
    private static void foliage() throws Exception {
        var track=com.davidpe.overdriverally.domain.track.TrackDefinition.FIRST_CIRCUIT;
        var trees=java.util.stream.Stream.concat(track.trees().stream(),
                CircuitLandscape.plan(track,track.scenery().zones()).trees().stream()).toList();
        var tree=trees.stream().min(java.util.Comparator.comparingDouble(t->{
            var road=track.track().pointAt(track.track().progressAt(t.centerX(),t.centerY()));
            return Math.hypot(road.x()-t.centerX(),road.y()-t.centerY());
        })).orElseThrow();
        float p=track.track().progressAt(tree.centerX(),tree.centerY());
        var road=track.track().pointAt(p);
        var car=CarCatalog.production().cars().stream().filter(c->c.id().equals(CarCatalog.ASTRA_ID)).findFirst().orElseThrow();
        for(var time:TimeOfDay.values()){
            var session=new TrackSession(track);
            session.configureDuel(3,time);
            while(session.duelStarting())session.step(com.davidpe.overdriverally.domain.player.DrivingActions.neutral(),1.0/120);
            HeadlessNightEvidence.place(session,p,p+120);
            width=1280;height=720;
            var input=input();
            var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.LEJANA),
                    session,d->{},()->true,d->{},null,null,car);
            try {
                screen.show();screen.resize(width,height);
                var field=TrackScreen.class.getDeclaredField("followCamera");
                field.setAccessible(true);
                ((FollowCamera)field.get(screen)).reset((road.x()+tree.centerX())/2,(road.y()+tree.centerY())/2);
                input.poll();screen.render(0);
                if(Gdx.gl.glGetError()!=0) throw new IllegalStateException("GL error");
                save("monza-foliage-"+time);
                field=TrackScreen.class.getDeclaredField("trees");field.setAccessible(true);
                var treesRenderer=(com.davidpe.overdriverally.infrastructure.gdx.scenery.TreeRenderer)field.get(screen);
                if(treesRenderer.drawnTreeCount()<1) throw new IllegalStateException("Missing foliage");
                System.out.println("Trees drawn: "+treesRenderer.drawnTreeCount());
            } finally {screen.dispose();}
        }
    }
}
