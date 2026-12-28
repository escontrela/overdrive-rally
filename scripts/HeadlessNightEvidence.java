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
public class HeadlessNightEvidence {
  static int width=1280,height=720;
  static String output="docs/evidence/ove-211/raw";
  static CameraDistance distance=CameraDistance.CERCANA;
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
    setup.move(4); // focus the new Time of Day row
    for (var size : new int[][]{{800,600},{1280,720}}) {
      width=size[0]; height=size[1];
      captureScreen(new DuelSetupScreen(input(),r->{},setup), "setup-day");
      setup.change(1);
      captureScreen(new DuelSetupScreen(input(),r->{},setup), "setup-night");
      setup.change(1);
    }
    for (var time : TimeOfDay.values()) {
      if(setup.selection().timeOfDay()!=time)setup.change(1);
      var selection=setup.selection();
      var session=new TrackSession(selection.circuit().definition());
      session.configureDuel(selection.laps(),selection.timeOfDay());
      session.configureFuel(selection.player().fuelSpec(),selection.rival().fuelSpec(),true);
      for (var size : new int[][]{{800,600},{1280,720}}) {
        width=size[0]; height=size[1];
        capture(session,selection.player(),"grid-"+time.name().toLowerCase(),session.visualSnapshot());
      }
      while(session.duelStarting())session.step(DrivingActions.neutral(),1.0/120);
      for (float progress : new float[]{29500,33800,14000}) {
        place(session,progress,progress+120);
        width=1280;height=720;
        capture(session,selection.player(),"track-"+(int)progress+"-"+time.name().toLowerCase(),session.visualSnapshot());
      }
      var camp=definition.scenery().zones().stream().filter(z->z.kind()==CircuitScenery.ZoneKind.CAMP).findFirst().orElseThrow();
      var road=definition.track().pointAt(definition.track().progressAt(camp.center().x(),camp.center().y()));
      distance=CameraDistance.EXTREMA_LEJANA;
      place(session,definition.track().progressAt(road.x(),road.y()),definition.track().progressAt(road.x(),road.y())+150);
      captureAt(session,selection.player(),"visitor-"+time.name().toLowerCase(),road.x(),road.y());
      var bar=definition.scenery().zones().stream().filter(z->z.kind()==CircuitScenery.ZoneKind.BAR)
          .filter(z->z.center().x()>0).findFirst().orElseThrow();
      var barRoad=definition.track().pointAt(definition.track().progressAt(bar.center().x(),bar.center().y()));
      float progress=definition.track().progressAt(barRoad.x(),barRoad.y());
      place(session,progress,progress+120);
      captureAt(session,selection.player(),"terrace-"+time.name().toLowerCase(),
          (barRoad.x()+bar.center().x())/2,(barRoad.y()+bar.center().y())/2);
      var lane=definition.pitLane();
      int pit=lane.sampleCount()/2;
      place(session,lane.canonicalAtSample(pit),lane.canonicalAtSample(pit)+120);
      captureAt(session,selection.player(),"pit-"+time.name().toLowerCase(),lane.centreXAt(pit),lane.centreYAt(pit));
      distance=CameraDistance.CERCANA;
    }
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface);eglDestroyContext(display,context);eglTerminate(display);
  }
  // Evidence fixture only: place both cars on the actual road in known poses; no custom drawing.
  static void place(TrackSession session,float p,float r) throws Exception {
    var track=session.definition().track();
    var secondary=TrackSession.class.getDeclaredField("secondaryVehicle");secondary.setAccessible(true);
    Object handle=secondary.get(session);
    var af=handle.getClass().getDeclaredField("astra");af.setAccessible(true);
    Astra rival=(Astra)af.get(handle);
    for(int i=0;i<2;i++) {
      Astra car=i==0?session.astra():rival;
      float progress=i==0?p:r;
      var point=track.pointAt(progress);var tangent=track.tangentAt(progress);
      car.setPosition(point.x(),point.y());
      car.setHeadingDegrees((float)Math.toDegrees(Math.atan2(tangent.x(),tangent.y())));
      car.setVelocity(tangent.x()*400,tangent.y()*400);
    }
    var sync=TrackSession.class.getDeclaredMethod("synchroniseInterpolation");sync.setAccessible(true);sync.invoke(session);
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
        if(renderer==null||renderer.visibleFixtures()==0||renderer.visibleCars()!=2)throw new Error("Missing night fixtures/cars");
        System.out.printf("NIGHT %s fixtures=%d illuminatedCars=%d%n",name,renderer.visibleFixtures(),renderer.visibleCars());
      } else if(renderer!=null)throw new Error("Day allocated night renderer");
      save(name);
    } finally {screen.dispose();}
  }
}
