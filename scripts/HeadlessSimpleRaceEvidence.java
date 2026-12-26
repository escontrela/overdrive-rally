package com.badlogic.gdx.backends.lwjgl3;
import com.badlogic.gdx.*;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.utils.*;
import com.badlogic.gdx.files.FileHandle;
import java.lang.reflect.Proxy;
import java.nio.*;
import java.util.*;
import org.lwjgl.*;
import org.lwjgl.egl.*;
import org.lwjgl.opengl.GL;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import com.davidpe.overdriverally.application.race.SimpleRaceSetup;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.RacePrizes;
import com.davidpe.overdriverally.infrastructure.gdx.screen.SimpleRaceSetupScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.SimpleRaceResultsScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WorkshopScreen;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.player.*;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.NightLightingRenderer;
import static org.lwjgl.egl.EGL10.*;
import static org.lwjgl.egl.EGL12.*;
import static org.lwjgl.egl.EGL14.*;
public class HeadlessSimpleRaceEvidence {
  static int width=1280,height=720;
  static String output="docs/evidence/ove-213/raw";
  static CameraDistance distance=CameraDistance.CERCANA;
  static Object zero(Class<?> c) {
    if(c==boolean.class)return false;if(c==int.class)return 0;if(c==long.class)return 0L;
    if(c==float.class)return 0f;if(c==double.class)return 0d;return null;
  }
  static GLVersion gv;
  public static void main(String[] args) throws Exception {
    if(args.length>0) output=args[0];
    long[] egl=initializeGraphics();
    new java.io.File(output).mkdirs();
    var definition=TrackDefinition.FIRST_CIRCUIT;
    var catalog=CarCatalog.production();
    var setup=new SimpleRaceSetup(catalog.cars(),CarCatalog.ASTRA_ID,
      List.of(new com.davidpe.overdriverally.application.track.PlayableCircuit(CircuitCatalog.monza(),definition)),RaceRivalCatalog.production());
    var selection=setup.selection();
    var drivers=selection.drivers();
    var ids=drivers.stream().map(RaceDriver::id).toList();
    for(var size:new int[][]{{800,600},{1280,720}}){
      width=size[0];height=size[1];
      captureScreen(new SimpleRaceSetupScreen(input(),r->{},setup),"race-setup");
    }
    var qualifying=new TrackSession(definition);
    qualifying.configureRace(RaceScore.Phase.QUALIFYING,drivers,ids,3,TimeOfDay.DAY,true);
    distance=CameraDistance.EXTREMA_LEJANA;
    for(var size:new int[][]{{800,600},{1280,720}}){
      width=size[0];height=size[1];
      // Centre between the front and rear rows so the real six-car grid is visible.
      var views=qualifying.raceRivalViews();
      float cx=qualifying.astra().x(),cy=qualifying.astra().y();
      for(var view:views){cx+=view.pose().x();cy+=view.pose().y();}
      captureAt(qualifying,selection.player(),"qualifying-grid",cx/drivers.size(),cy/drivers.size());
    }
    drive(qualifying,360);
    if(qualifying.raceResult()==null)throw new Error("Qualifying did not end");
    var ranked=qualifying.raceResult().standings().stream().map(RaceScore.Standing::id).toList();
    for(var size:new int[][]{{800,600},{1280,720}}){
      width=size[0];height=size[1];
      captureScreen(new SimpleRaceResultsScreen(input(),r->{},qualifying.raceResult(),drivers,0,0),"qualifying-results");
    }
    var race=new TrackSession(definition);
    race.configureRace(RaceScore.Phase.RACE,drivers,ranked,3,TimeOfDay.NIGHT,true);
    var views=race.raceRivalViews();
    float cx=race.astra().x(),cy=race.astra().y();
    for(var view:views){cx+=view.pose().x();cy+=view.pose().y();}
    width=1280;height=720;
    captureAt(race,selection.player(),"race-night-grid",cx/drivers.size(),cy/drivers.size());
    drive(race,900);
    if(race.raceResult()==null)throw new Error("Race did not end");
    long reward=new RacePrizes().award(race.raceResult(),RaceDriver.PLAYER_ID);
    for(var size:new int[][]{{800,600},{1280,720}}){
      width=size[0];height=size[1];
      captureScreen(new SimpleRaceResultsScreen(input(),r->{},race.raceResult(),drivers,reward,reward),"race-results");
      captureScreen(new WorkshopScreen(input(),r->{},catalog,selection.player(),id->{},()->reward),"garage-savings");
    }
    // Actual live running grid with player last, then a results replay of an abandoned player.
    var live=new TrackSession(definition);
    var lastGrid=new ArrayList<>(ranked);lastGrid.remove(RaceDriver.PLAYER_ID);lastGrid.add(RaceDriver.PLAYER_ID);
    live.configureRace(RaceScore.Phase.RACE,drivers,lastGrid,3,TimeOfDay.DAY,true);
    for(int tick=0;tick<5*120;tick++) live.step(DrivingActions.neutral(),1.0/120);
    width=1280;height=720;
    capture(live,selection.player(),"race-live-standings",live.astra().snapshot());
    // Replay the five measured rival results with the player's actual first two laps only.
    var replay=new RaceScore(RaceScore.Phase.RACE,ranked,3,RaceDriver.PLAYER_ID);
    replay.waitAtStart(3);
    var observed=new ArrayList<RaceScore.Observation>();
    for(var row:race.raceResult().standings()) {
      var player=row.id().equals(RaceDriver.PLAYER_ID);
      var completed=player?row.laps().subList(0,2):row.laps();
      var best=completed.stream().mapToDouble(com.davidpe.overdriverally.domain.race.CompletedLap::seconds).min().orElseThrow();
      observed.add(new RaceScore.Observation(row.id(),completed.size(),player?Double.NaN:row.lastCompletionAt(),0,best,completed));
    }
    replay.observe(observed,1);
    var abandonedResult=replay.abandon();
    captureScreen(new SimpleRaceResultsScreen(input(),r->{},abandonedResult,drivers,0,0),"race-abandoned-prizes");
    System.out.println("QUALIFIED="+qualifying.raceResult().standings().stream().filter(row->row.status()==RaceScore.Status.FINISHED).count());
    System.out.println("FINISHED="+race.raceResult().standings().stream().filter(row->row.status()==RaceScore.Status.FINISHED).count()+" REWARD="+reward);
    closeGraphics(egl);
  }
  static long[] initializeGraphics() {
    long display=eglGetDisplay(0);
    int[] major={0},minor={0}, count={0};
    if(!eglInitialize(display,major,minor))throw new Error("eglInitialize "+Integer.toHexString(eglGetError()));
    EGL.createDisplayCapabilities(display,major[0],minor[0]);
    if(!eglBindAPI(EGL_OPENGL_API))throw new Error("bind "+Integer.toHexString(eglGetError()));
    var config=org.lwjgl.BufferUtils.createPointerBuffer(1);
    if(!eglChooseConfig(display,new int[]{EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_BIT,EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE},config,count)||count[0]<1)throw new Error("config "+Integer.toHexString(eglGetError()));
    long cfg=config.get(0);
    long context=eglCreateContext(display,cfg,EGL_NO_CONTEXT,new int[]{EGL_NONE});
    long surface=eglCreatePbufferSurface(display,cfg,new int[]{EGL_WIDTH,1280,EGL_HEIGHT,720,EGL_NONE});
    if(!eglMakeCurrent(display,surface,surface,context))throw new Error("current "+Integer.toHexString(eglGetError()));
    GL.createCapabilities();
    GdxNativesLoader.load();
    Gdx.gl20=Gdx.gl=new Lwjgl3GL20(); Gdx.files=new Lwjgl3Files();
    gv=new GLVersion(Application.ApplicationType.Desktop,Gdx.gl.glGetString(GL20.GL_VERSION),Gdx.gl.glGetString(GL20.GL_VENDOR),Gdx.gl.glGetString(GL20.GL_RENDERER));
    System.out.println(gv.getDebugVersionString());
    Gdx.graphics=(Graphics)Proxy.newProxyInstance(Graphics.class.getClassLoader(),new Class[]{Graphics.class},(p,m,a)->switch(m.getName()){
       case "getWidth","getBackBufferWidth"->width;case "getHeight","getBackBufferHeight"->height;
       case "getGLVersion"->gv;case "getGL20"->Gdx.gl20;case "getBackBufferScale"->1f;default->zero(m.getReturnType());
    });
    Gdx.app=(Application)Proxy.newProxyInstance(Application.class.getClassLoader(),new Class[]{Application.class},(p,m,a)->switch(m.getName()){
       case "getType"->Application.ApplicationType.Desktop;case "getGraphics"->Gdx.graphics;case "getFiles"->Gdx.files;
       case "hashCode"->1;case "equals"->p==a[0];default->zero(m.getReturnType());
    });
    return new long[]{display,surface,context};
  }
  static void closeGraphics(long[] egl) {
    long display=egl[0],surface=egl[1],context=egl[2];
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface);eglDestroyContext(display,context);eglTerminate(display);
  }
  static void drive(TrackSession session,int simulatedSeconds) throws Exception {
    Class<?> type=Class.forName("com.davidpe.overdriverally.application.TrainingRivalPilot");
    var ctor=type.getDeclaredConstructor();ctor.setAccessible(true);Object pilot=ctor.newInstance();
    Class<?> trafficType=Class.forName("com.davidpe.overdriverally.application.TrainingTrafficDecision$VehicleView");
    var from=trafficType.getDeclaredMethod("from",Astra.Snapshot.class);from.setAccessible(true);
    var method=type.getDeclaredMethod("actions",Astra.Snapshot.class,PracticeTrack.class,List.class,List.class,Slipstream.Snapshot.class);
    method.setAccessible(true);
    for(int tick=0;tick<(simulatedSeconds+4)*120&&session.raceResult()==null;tick++){
      var traffic=new java.util.ArrayList<Object>();
      for(var view:session.raceRivalViews())traffic.add(from.invoke(null,view.pose()));
      var actions=(DrivingActions)method.invoke(pilot,session.astra().snapshot(),session.definition().track(),traffic,session.definition().obstacles(),session.playerSlipstream());
      session.step(actions,1.0/120);
    }
  }
  static GameInput input() {
    return new GameInput(new GameInput.KeyState(){
      public boolean pressed(int k){return false;}
      public boolean justPressed(int k){return false;}
    });
  }
  static void captureScreen(Screen screen,String name) throws Exception {
    try {
      screen.show(); screen.resize(width,height); screen.render(0);
      save(name);
    } finally {screen.dispose();}
  }
  static void save(String name) throws Exception {
    var pixels=ScreenUtils.getFrameBufferPixels(0,0,width,height,true);
    var pix=new Pixmap(width,height,Pixmap.Format.RGBA8888);
    pix.getPixels().put(pixels);
    PixmapIO.writePNG(new FileHandle(output+"/"+name+"-"+width+"x"+height+".png"),pix);
    pix.dispose();
    System.out.println(name+" "+width+"x"+height);
  }
  static void capture(TrackSession session,CarDescriptor car,String name,Astra.Snapshot focus)
      throws Exception {
    captureAt(session,car,name,focus.x(),focus.y());
  }
  static void captureAt(TrackSession session,CarDescriptor car,String name,float focusX,float focusY)
      throws Exception {
    GameInput input=input();
    var screen=new TrackScreen(input,r->{},new CameraDistanceState(distance),
        session,d->{},()->true,d->{},null,null,car);
    try {
      screen.show();screen.resize(width,height);
      var field=TrackScreen.class.getDeclaredField("followCamera");
      field.setAccessible(true);
      var follow=(FollowCamera)field.get(screen);
      follow.reset(focusX, focusY);
      input.poll();screen.render(0f);
      var lightingField=TrackScreen.class.getDeclaredField("nightLighting");
      lightingField.setAccessible(true);
      var renderer=(NightLightingRenderer)lightingField.get(screen);
      if(session.timeOfDay()==TimeOfDay.NIGHT) {
        if(renderer==null||renderer.visibleFixtures()==0||renderer.visibleCars()<2)throw new Error("Missing night fixtures/cars");
        System.out.printf("NIGHT %s fixtures=%d illuminatedCars=%d%n",name,renderer.visibleFixtures(),renderer.visibleCars());
      } else if(renderer!=null)throw new Error("Day allocated night renderer");
      save(name);
    } finally {screen.dispose();}
  }
}
