package com.badlogic.gdx.backends.lwjgl3;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.*;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.race.*;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.screen.SimpleRaceSetupScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;

public final class HeadlessSpaEvidence extends HeadlessSimpleRaceEvidence {
  public static void main(String[] args) throws Exception {
    output=args[0];new java.io.File(output).mkdirs();width=1280;height=720;
    var egl=initializeGraphics();
    try {
      var cars=CarCatalog.production();
      var setup=new SimpleRaceSetup(cars.cars(),CarCatalog.ASTRA_ID,PlayableCircuit.simpleRaceProduction(),RaceRivalCatalog.production());
      setup.move(1);setup.change(1);
      captureScreen(new SimpleRaceSetupScreen(input(),r->{},setup),"spa-selector");
      var selection=setup.selection();var c=selection.circuit().definition();
      distance=CameraDistance.EXTREMA_LEJANA;
      for(var time:TimeOfDay.values()){
        var s=new TrackSession(c);
        var ids=selection.drivers().stream().map(RaceDriver::id).toList();
        s.configureRace(RaceScore.Phase.RACE,selection.drivers(),ids,selection.laps(),time,true);
        var stand=c.grandstands().get(1).bounds();
        var car=s.astra().snapshot();
        captureAt(s,selection.player(),"spa-grid-"+time,(stand.centerX()+car.x())/2,(stand.centerY()+car.y())/2);
        // Pan the real view to an outer visitor zone and adjacent track. Nothing mutates car state.
        var z=c.scenery().zones().stream().filter(a->a.kind()==CircuitScenery.ZoneKind.BAR).skip(2).findFirst().orElseThrow();
        var road=c.track().pointAt(c.track().progressAt(z.center().x(),z.center().y()));
        var input=input();
        var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.LEJANA),s,d->{},()->true,d->{},null,null,selection.player());
        try {
            screen.show();screen.resize(width,height);
            var camera=TrackScreen.class.getDeclaredField("followCamera");camera.setAccessible(true);
            ((FollowCamera)camera.get(screen)).reset((z.center().x()+road.x())/2,(z.center().y()+road.y())/2);
            input.poll();screen.render(0);save("spa-visitor-"+time);
        } finally {screen.dispose();}
      }
    }finally{closeGraphics(egl);}
  }
}
