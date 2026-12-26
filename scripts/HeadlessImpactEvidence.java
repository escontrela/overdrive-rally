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
      boolean all = args.length<2;
      if(all || args[1].equals("light")) captureIncident(2,false,false);
      if(all || args[1].equals("field")) captureIncident(6,false,false);
      if(all || args[1].equals("strong")) captureIncident(2,true,false);
      if(all || args[1].equals("barrier")) captureBarrier();
      if(all || args[1].equals("rivals")) captureIncident(3,false,true);
    } finally { closeGraphics(egl); }
  }
  @SuppressWarnings("unchecked")
  private static void captureIncident(int count,boolean strong,boolean rivalsOnly) throws Exception {
    Class<?> fixtureType=Class.forName("com.davidpe.overdriverally.application.RigidContactSessionTest");
    var create=rivalsOnly?fixtureType.getDeclaredMethod("rivalOnlyFixture"):
        strong?fixtureType.getDeclaredMethod("strongFixture"):fixtureType.getDeclaredMethod("fixture",int.class);
    create.setAccessible(true);
    Object fixture=strong||rivalsOnly?create.invoke(null):create.invoke(null,count);
    String name=rivalsOnly?"incident-rivals":strong?"incident-strong":"incident-"+count;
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
        if(frame>0) session.step(new DrivingActions(rivalsOnly?0:1,0,0,false,true),1d/30);
        var p=cars.get(rivalsOnly?1:0);var q=cars.get(rivalsOnly?2:1);
        camera.reset((p.x()+q.x())*.5f,(p.y()+q.y())*.5f);
        input.poll();
        // An observer camera is intentionally not pulled back toward the parked
        // player by the gameplay safe zone. The simulation itself still advances
        // normally, and both NPC poses are production snapshots.
        screen.render(rivalsOnly||frame==0?0f:1f/30f);
        save(String.format(Locale.ROOT,"%s-%03d",name,frame));
        for(int i=0;i<cars.size();i++) {
          var a=cars.get(i);
          csv.write(String.format(Locale.ROOT,"%.6f,%d,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%d%n",
              frame/30d,i,a.x(),a.y(),a.velocityX(),a.velocityY(),a.yawRateRadPerSecond(),
              a.headingDegrees(),session.trainingRivalImpulseCount()));
        }
      }
      if(rivalsOnly) {
        var metric=TrackSession.class.getDeclaredMethod("carPairImpulseCount");
        metric.setAccessible(true);
        if((long)metric.invoke(session)==0 || session.trainingRivalImpulseCount()!=0)
          throw new IllegalStateException("no isolated rival-rival physical impact");
      } else if(session.trainingRivalImpulseCount()==0)throw new IllegalStateException("no physical impact");
    } finally { screen.dispose(); }
  }

  /** Actual Monza guardrail and real production contact/surface pipeline. */
  private static void captureBarrier() throws Exception {
    var type=Class.forName("com.davidpe.overdriverally.application.Stage1SandBarrierIntegrationTest");
    var create=type.getDeclaredMethod("sessionAt",float.class,float.class,float.class,float.class,float.class);
    create.setAccessible(true);
    // Shallow oblique at 154 km/h. The first front-left corner turns the
    // rectangle; the rear then hits the same rail before the nose returns.
    float h=65f,speed=700f;
    var session=(TrackSession)create.invoke(null,30000f,140f,h,
        (float)Math.sin(Math.toRadians(h))*speed,(float)Math.cos(Math.toRadians(h))*speed);
    var input=input();
    var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.CERCANA),
        session,d->{},()->false,d->{},null,null,CarCatalog.astra());
    try(var csv=Files.newBufferedWriter(Path.of(output,"incident-barrier.csv"))) {
      csv.write("time,x,y,vx,vy,yawRadPerSecond,heading,lateral\n");
      screen.show();screen.resize(width,height);
      var field=TrackScreen.class.getDeclaredField("followCamera");field.setAccessible(true);
      var camera=(FollowCamera)field.get(screen);
      float maxLateral=-Float.MAX_VALUE;boolean rebounded=false;
      for(int frame=0;frame<60;frame++) {
        if(frame>0)session.step(DrivingActions.neutral().withStabilityControl(true),1d/30);
        var car=session.astra();
        float lateral=session.definition().track().lateralDistanceAt(car.x(),car.y());
        maxLateral=Math.max(maxLateral,lateral);
        rebounded|=maxLateral-lateral>10 && frame>5;
        if(lateral>187)throw new IllegalStateException("guardrail crossed");
        camera.reset(car.x(),car.y());
        input.poll();screen.render(frame==0?0:1f/30);
        save(String.format(Locale.ROOT,"incident-barrier-%03d",frame));
        csv.write(String.format(Locale.ROOT,"%.6f,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f%n",
            frame/30d,car.x(),car.y(),car.velocityX(),car.velocityY(),car.yawRateRadPerSecond(),
            car.headingDegrees(),lateral));
      }
      if(!rebounded)throw new IllegalStateException("no measured rebound from wall");
    } finally {screen.dispose();}
  }
}
