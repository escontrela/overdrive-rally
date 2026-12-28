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
import com.davidpe.overdriverally.infrastructure.gdx.screen.DuelSetupScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.DuelResultScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;
import com.davidpe.overdriverally.application.race.DuelSetup;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.race.DuelScore;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.player.*;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.domain.race.LapProgress;
import com.davidpe.overdriverally.visual.EvidenceAutopilot;
import static org.lwjgl.egl.EGL10.*;
import static org.lwjgl.egl.EGL12.*;
import static org.lwjgl.egl.EGL14.*;
public class HeadlessDuelEvidence {
  static int width=1280,height=720;
  static String output="docs/evidence/ove-207/raw";
  static Object zero(Class<?> c) {
    if(c==boolean.class)return false;if(c==int.class)return 0;if(c==long.class)return 0L;
    if(c==float.class)return 0f;if(c==double.class)return 0d;return null;
  }
  static GLVersion gv;
  public static void main(String[] args) throws Exception {
    if(args.length>0) output=args[0];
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
    new java.io.File(output).mkdirs();
    var definition = TrackDefinition.FIRST_CIRCUIT;
    var setup = new DuelSetup(CarCatalog.production().cars(), CarCatalog.PORSCHE_ID,
        com.davidpe.overdriverally.application.race.RaceRivalCatalog.production(),
        List.of(new DuelSetup.CircuitChoice(CircuitCatalog.monza(), definition)));
    // Show one actual configured lap for the same selected cars throughout the fixture.
    setup.move(3); setup.change(-1); setup.change(-1); setup.move(-3);
    var selection = setup.selection();
    var session = new TrackSession(selection.circuit().definition());
    session.configureDuel(selection.laps());
    session.configureFuel(selection.player().fuelSpec(), selection.rival().fuelSpec(), true);
    for (var size : new int[][]{{800,600},{1280,720}}) {
      width=size[0]; height=size[1];
      captureScreen(new WelcomeScreen(input(),r->{}), "menu");
      captureScreen(new DuelSetupScreen(input(),r->{},setup), "setup");
      capture(session,selection.player(),"grid",session.visualSnapshot());
    }
    // Confirm each actual garage atlas can be displayed. The original selection stays untouched.
    width=800;height=600;
    for (var car:CarCatalog.production().cars()) {
      var variant = new DuelSetup(CarCatalog.production().cars(), car.id(),
          com.davidpe.overdriverally.application.race.RaceRivalCatalog.production(),
          List.of(new DuelSetup.CircuitChoice(CircuitCatalog.monza(), definition)));
      captureScreen(new DuelSetupScreen(input(),r->{},variant), "select-"+car.id());
    }
    // Parked player is passed by the rival; wait for a real positive gap, no injected telemetry.
    for (int tick=0; tick<24000 && !(session.duelGapSeconds()>0.5);tick++)
      session.step(DrivingActions.neutral(), 1.0/120.0);
    if (!(session.duelGapSeconds()>0.5)) throw new Error("No measured positive gap");
    System.out.println("ACTUAL_DUEL_GAP_BEHIND="+session.duelGapSeconds());
    for (var size : new int[][]{{800,600},{1280,720}}) {
      width=size[0];height=size[1];
      capture(session,selection.player(),"gap-behind",session.visualSnapshot());
      var row=session.cones().stream().map(c->c.placement())
          .filter(c->PracticeTrackCenterlineCones.GROUP_ID.equals(c.groupId())).toList();
      var mid=row.get(row.size()/2);
      var focus=definition.track().pointAt(mid.progress());
      captureAt(session,selection.player(),"roadside-cones",focus.x(),focus.y());
    }
    for (int tick=0; tick<24000 && session.duelResult()==null;tick++) {
      session.step(DrivingActions.neutral(), 1.0/120.0);
    }
    if (session.duelResult()==null || session.duelResult().outcome()!=DuelScore.Outcome.RIVAL)
      throw new Error("Expected actual rival finish, got " + session.duelResult());
    System.out.println("ACTUAL_DUEL_RESULT="+session.duelResult());
    for (var size : new int[][]{{800,600},{1280,720}}) {
      width=size[0]; height=size[1];
      captureScreen(new DuelResultScreen(input(),r->{},session.duelReport(),
          selection.player(),selection.rival(),selection.circuit().descriptor().displayName()), "result");
    }
    // In a fresh duel both drive; the player starts on pole. Capture a real negative gap.
    var lead = new TrackSession(definition);
    lead.configureDuel(1);
    lead.configureFuel(FuelTank.TRAINING,FuelTank.TRAINING,true);
    for (int tick=0; tick<1800 && !(lead.duelGapSeconds() < -0.15);tick++) {
      lead.step(new DrivingActions(1,0,0,false,true),1.0/120);
    }
    if (!(lead.duelGapSeconds() < -0.15)) throw new Error("No measured negative gap");
    System.out.println("ACTUAL_DUEL_GAP_AHEAD="+lead.duelGapSeconds());
    for (var size : new int[][]{{800,600},{1280,720}}) {
      width=size[0]; height=size[1];
      capture(lead,selection.player(),"gap-ahead",lead.visualSnapshot());
    }
    // A longer actual duel gives both participants valid lap histories for the chart.
    var battle = new TrackSession(definition);
    battle.configureDuel(3);
    battle.configureFuel(FuelTank.TRAINING,FuelTank.TRAINING,true);
    for (int frame=0; frame<30000 && battle.duelResult()==null;frame++)
      EvidenceAutopilot.drive(battle,1);
    var report=battle.duelReport();
    if (report==null || report.playerLaps().isEmpty() || report.rivalLaps().isEmpty())
      throw new Error("Expected both actual lap histories in multi-lap duel: "+report);
    System.out.println("ACTUAL_DUEL_CHART="+report);
    for (var size : new int[][]{{800,600},{1280,720}}) {
      width=size[0]; height=size[1];
      captureScreen(new DuelResultScreen(input(),r->{},report,selection.player(),
          selection.rival(),selection.circuit().descriptor().displayName()), "result-comparison");
    }
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface);eglDestroyContext(display,context);eglTerminate(display);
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
    var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.CERCANA),
        session,d->{},()->true,d->{},null,null,car);
    try {
      screen.show();screen.resize(width,height);
      var field=TrackScreen.class.getDeclaredField("followCamera");
      field.setAccessible(true);
      var follow=(FollowCamera)field.get(screen);
      follow.reset(focusX, focusY);
      input.poll();screen.render(0f);save(name);
    } finally {screen.dispose();}
  }
}
