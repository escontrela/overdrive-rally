package com.badlogic.gdx.backends.lwjgl3;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import java.nio.file.*;
import java.util.List;
import java.util.Locale;

/** Renders the real race screen of the deterministic contact test. No authored animation;
 * the only test-only operation is placing the initial two/six cars. Run with test classes
 * on the classpath, and a software EGL context (see HeadlessSimpleRaceEvidence). */
public final class HeadlessImpactEvidence extends HeadlessSimpleRaceEvidence {
  public static void main(String[] args) throws Exception {
    output=args.length>0?args[0]:"/tmp/ove214-impact";
    Files.createDirectories(Path.of(output));
    width=1280;height=720;
    long[] egl=initializeGraphics();
    try {
      captureIncident(2,false);
      captureIncident(6,false);
      captureIncident(2,true);
    } finally { closeGraphics(egl); }
  }
  @SuppressWarnings("unchecked")
  private static void captureIncident(int count,boolean strong) throws Exception {
    Class<?> fixtureType=Class.forName("com.davidpe.overdriverally.application.RigidContactSessionTest");
    var create=strong?fixtureType.getDeclaredMethod("strongFixture"):fixtureType.getDeclaredMethod("fixture",int.class);create.setAccessible(true);
    Object fixture=strong?create.invoke(null):create.invoke(null,count);
    String name=strong?"incident-strong":"incident-"+count;
    var sessionAccessor=fixture.getClass().getDeclaredMethod("session");sessionAccessor.setAccessible(true);
    var carsAccessor=fixture.getClass().getDeclaredMethod("cars");carsAccessor.setAccessible(true);
    var session=(TrackSession)sessionAccessor.invoke(fixture);
    var cars=(List<Astra>)carsAccessor.invoke(fixture);
    var input=input();
    var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.CERCANA),
        session,d->{},()->false,d->{},null,null,CarCatalog.astra());
    try(var csv=Files.newBufferedWriter(Path.of(output,name+".csv"))) {
      csv.write("time,car,x,y,vx,vy,yawRadPerSecond,heading,firstPairImpulses\n");
      screen.show();screen.resize(width,height);
      var field=TrackScreen.class.getDeclaredField("followCamera");field.setAccessible(true);
      var camera=(FollowCamera)field.get(screen);
      // 30 real frames per simulated second, playback can be slowed without changing physics.
      for(int frame=0;frame<60;frame++) {
        if(frame>0) session.step(new DrivingActions(1,0,0,false,true),1d/30);
        var p=cars.get(0);var q=cars.get(1);
        camera.reset((p.x()+q.x())*.5f,(p.y()+q.y())*.5f);
        input.poll();
        screen.render(frame==0?0f:1f/30f);
        save(String.format(Locale.ROOT,"%s-%03d",name,frame));
        for(int i=0;i<cars.size();i++) {
          var a=cars.get(i);
          csv.write(String.format(Locale.ROOT,"%.6f,%d,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%d%n",
              frame/30d,i,a.x(),a.y(),a.velocityX(),a.velocityY(),a.yawRateRadPerSecond(),
              a.headingDegrees(),session.trainingRivalImpulseCount()));
        }
      }
      if(session.trainingRivalImpulseCount()==0)throw new IllegalStateException("no physical impact");
    } finally { screen.dispose(); }
  }
}
