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
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.PitServiceSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.player.*;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.domain.ambient.BirdConfig;
import static org.lwjgl.egl.EGL10.*;
import static org.lwjgl.egl.EGL12.*;
import static org.lwjgl.egl.EGL14.*;
public class HeadlessFuelEvidence {
  static int width=1280,height=720;
  static String output="docs/evidence/ove-203/raw";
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
    var trackSurface = new TrackSurface(definition.track(), definition.runoff().sand(), definition.pitLane());
    var playerStall = PracticeTrackPitStalls.create(definition.track(), definition.pitLane()).get(1);
    var rival = new TrackSession(new Astra(100_000f, 100_000f), new SurfaceSampler(trackSurface),
        BirdConfig.defaults(), new SplittableRandom(2));
    rival.configureFuel(FuelTank.TRAINING, new FuelTank.Spec(12,2,.006,.100), false);
    rival.setTrainingRivalEnabled(true);
    for (int i=0;i<40_000 && !"BOXED".equals(rival.trainingRivalStintState());i++)
      rival.step(DrivingActions.neutral(), 1d/120);
    if (!"BOXED".equals(rival.trainingRivalStintState())) throw new Error("rival did not park");
    for(int i=0;i<120;i++) rival.step(DrivingActions.neutral(), 1d/120);
    if(rival.trainingRivalPitServiceState()!=PitServiceSession.State.SERVICE)throw new Error("rival not serviced");
    for(var size:new int[][]{{800,600},{1280,720}}){
      width=size[0];height=size[1];
      var normal=new TrackSession(definition);
      capture(normal, CarCatalog.astra(), "hud-normal", normal.visualSnapshot());
      var reserve=new TrackSession(definition);
      reserve.astra().configureFuel(new FuelTank.Spec(.1,.02,.1,.1), false);
      reserve.astra().advance(DrivingActions.neutral(), .85f);
      if(!reserve.playerFuel().inReserve()) throw new Error("not in reserve");
      capture(reserve, CarCatalog.astra(), "hud-reserve", reserve.visualSnapshot());
      reserve.astra().advance(DrivingActions.neutral(), 1f);
      if(!reserve.playerFuel().empty()) throw new Error("not empty");
      capture(reserve, CarCatalog.astra(), "hud-empty", reserve.visualSnapshot());
      var infinite=new TrackSession(definition);
      infinite.configureFuel(FuelTank.TRAINING,FuelTank.TRAINING,true);
      capture(infinite, CarCatalog.astra(), "hud-infinite", infinite.visualSnapshot());
      // Show the advisory markings before the car parks. The centre is camera focus only.
      for (var stall : PracticeTrackPitStalls.create(definition.track(), definition.pitLane())) {
        var car = new Astra(stall.position().x() - 85f * (float)Math.sin(Math.toRadians(stall.headingDegrees())),
                            stall.position().y() - 85f * (float)Math.cos(Math.toRadians(stall.headingDegrees())));
        car.setHeadingDegrees(stall.headingDegrees());
        var waiting = new TrackSession(car, new SurfaceSampler(trackSurface));
        var centre = new Astra(stall.position().x(), stall.position().y());
        capture(waiting, CarCatalog.astra(), "guide-" + stall.marking().name().toLowerCase(Locale.ROOT), centre.snapshot());
      }
      for(var car:CarCatalog.production().cars()){
        var astra=new Astra(playerStall.position().x(),playerStall.position().y());
        astra.setHeadingDegrees(playerStall.headingDegrees());
        var session=new TrackSession(astra,new SurfaceSampler(trackSurface));
        session.configureFuel(car.fuelSpec(),FuelTank.TRAINING,false);
        for(int i=0;i<121;i++) session.step(DrivingActions.neutral(),1d/120);
        if(session.playerPitServiceState()!=PitServiceSession.State.SERVICE)
          throw new Error("player not in service "+car.id());
        capture(session,car,"box-"+car.id(),session.visualSnapshot());
      }
      capture(rival,CarCatalog.astra(),"box-subaru-rival",rival.trainingRivalSnapshot());
      captureSettings();
    }
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface);eglDestroyContext(display,context);eglTerminate(display);
  }
  static void captureSettings() {
    var mode=new VideoDisplaySettings.VideoMode(1280,720,60);
    var backend=(VideoDisplaySettings.DisplayBackend) Proxy.newProxyInstance(
      VideoDisplaySettings.DisplayBackend.class.getClassLoader(),
      new Class[]{VideoDisplaySettings.DisplayBackend.class}, (p,m,a)->switch(m.getName()){
        case "monitorName" -> "Fixture";
        case "advertisedModes" -> List.of(new VideoDisplaySettings.VideoMode(800,600,60), mode);
        case "currentDisplayMode" -> mode;
        case "logicalWidth","framebufferWidth" -> width;
        case "logicalHeight","framebufferHeight" -> height;
        default -> zero(m.getReturnType());
      });
    var screen=new VideoSettingsScreen(new GameInput(), r->{}, new VideoDisplaySettings(backend));
    try {
      screen.setFuelSettings(true, ignored->{});
      screen.show();screen.resize(width,height);screen.render(0f);
      var pix=new Pixmap(width,height,Pixmap.Format.RGBA8888);
      pix.getPixels().put(ScreenUtils.getFrameBufferPixels(0,0,width,height,true));
      PixmapIO.writePNG(new FileHandle(output+"/settings-infinite-"+width+"x"+height+".png"),pix);
      pix.dispose();
    } finally {screen.dispose();}
  }

  static void capture(TrackSession session,CarDescriptor car,String name,Astra.Snapshot focus)
      throws Exception {
    GameInput input=new GameInput(new GameInput.KeyState(){
      public boolean pressed(int k){return false;}
      public boolean justPressed(int k){return false;}
    });
    var screen=new TrackScreen(input,r->{},new CameraDistanceState(CameraDistance.CERCANA),
        session,d->{},()->true,d->{},null,null,car);
    try {
      screen.show();screen.resize(width,height);
      var field=TrackScreen.class.getDeclaredField("followCamera");
      field.setAccessible(true);
      var follow=(FollowCamera)field.get(screen);
      // Visual fixture only: freeze simulation and camera focus, do not change production camera.
      follow.reset(focus.x(), focus.y());
      input.poll();screen.render(0f);
      var pixels=ScreenUtils.getFrameBufferPixels(0,0,width,height,true);
      var pix=new Pixmap(width,height,Pixmap.Format.RGBA8888);
      pix.getPixels().put(pixels);
      PixmapIO.writePNG(new FileHandle(output+"/"+name+"-"+width+"x"+height+".png"),pix);
      pix.dispose();
      System.out.println(name+" "+width+"x"+height);
    } finally {screen.dispose();}
  }
}
