package com.badlogic.gdx.backends.lwjgl3;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;

public class HeadlessRunoffDustEvidence extends HeadlessSimpleRaceEvidence {
  public static void main(String[] args) throws Exception {
    output=args[0];
    new java.io.File(output).mkdirs();
    long[] egl=initializeGraphics();
    try {
      captureRunoff("monza-sand",TrackDefinition.FIRST_CIRCUIT);
      captureRunoff("spa-gravel",SpaCircuit.create());
    } finally { closeGraphics(egl); }
  }
  static TrackPoint point(PracticeTrack t,float p,float lateral) {
    var c=t.pointAt(p); var d=t.tangentAt(p);
    return new TrackPoint(c.x()-d.y()*lateral,c.y()+d.x()*lateral);
  }
  static float heading(TrackPoint d) {
    return (float)Math.toDegrees(Math.atan2(d.x(),d.y()));
  }
  static void captureRunoff(String name,TrackDefinition definition) throws Exception {
    var t=definition.track();
    var runoff=definition.runoff().sand();
    float progress=0,lateral=0;
    for(float p=4000;p<t.centerlineLength()-500;p+=50) {
      float left=runoff.widthBeyondKerbAt(p,TrackSide.LEFT_OF_TRAVEL);
      if(left<75||runoff.widthBeyondKerbAt(p+250,TrackSide.LEFT_OF_TRAVEL)<75) continue;
      float angle=Math.abs((heading(t.tangentAt(p+250))-heading(t.tangentAt(p))+540)%360-180);
      if(angle>8)continue;
      float candidate=t.halfWidth()+TrackSurface.KERB_WIDTH+27;
      var q=point(t,p,candidate);
      if(runoff.isSand(q.x(),q.y())){progress=p;lateral=candidate;break;}
    }
    if(progress==0) throw new IllegalStateException("no suitable runoff");
    var spot=point(t,progress,lateral);
    var tangent=t.tangentAt(progress);
    var s=new TrackSession(definition);
    s.astra().setPosition(spot.x(),spot.y());
    s.astra().setHeadingDegrees(heading(tangent));
    s.astra().setVelocity(tangent.x()*180,tangent.y()*180);
    final float line=lateral;
    var input=input();
    var screen=new TrackScreen(input, r->{}, new CameraDistanceState(CameraDistance.MEDIA),s, delta->{
      var car=s.astra();
      var target=point(t,t.progressAt(car.x(),car.y())+250,line);
      float yaw=(float)Math.toDegrees(Math.atan2(target.x()-car.x(),target.y()-car.y()));
      float diff=(yaw-car.headingDegrees()+540)%360-180;
      s.step(new DrivingActions(.6f,0f,Math.max(-1f,Math.min(1f,diff/25)),false),delta);
    },()->false,d->{},null,null,CarCatalog.astra());
    try {
      screen.show();screen.resize(width,height);
      int max=0;
      for(int f=0;f<80;f++) {
        input.poll();
        screen.render(1f/60f);
        int count=screen.sandDustPuffCount();
        if(count>max) {
          max=count;
          if(f>8)save(name);
        }
      }
      System.out.println(name+" maxpuffs="+max+" position="+s.astra().x()+","+s.astra().y());
      if(max<4)throw new IllegalStateException("no actual runoff dust");
    } finally{screen.dispose();}
  }
}
