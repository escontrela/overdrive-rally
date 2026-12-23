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
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.player.*;
import com.davidpe.overdriverally.domain.track.*;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import static org.lwjgl.egl.EGL10.*;
import static org.lwjgl.egl.EGL12.*;
import static org.lwjgl.egl.EGL14.*;
public class HeadlessStartGridEvidence {
  static int width=1280,height=720;
  static String output="docs/evidence/ove-204/raw";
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
    var grid = definition.startGrid().orElseThrow();
    var pole = grid.slots().getFirst().frame();
    var trackSurface = new TrackSurface(definition.track(), definition.runoff().sand(), definition.pitLane());
    // Actual production TrackScreen, camera centred between the finish and the last grid slot.
    var focusPoint = definition.track().pointAt(-300f);
    var focus = new Astra(focusPoint.x(), focusPoint.y()).snapshot();
    for(var size:new int[][]{{800,600},{1280,720}}){
      width=size[0];height=size[1];
      var player = new Astra(pole.centre().x(), pole.centre().y());
      player.setHeadingDegrees((float)Math.toDegrees(Math.atan2(pole.forward().x(), pole.forward().y())));
      var session = new TrackSession(player, new SurfaceSampler(trackSurface));
      if(session.startLightSignal().aspect()!=StartLightSignal.Aspect.AMBER)throw new Error("expected amber");
      capture(session, CarCatalog.astra(), "amber", focus);
      for(int i=0;i<60;i++)session.step(DrivingActions.neutral(),1d/120);
      if(session.startLightSignal().aspect()!=StartLightSignal.Aspect.DARK)throw new Error("expected dark");
      capture(session, CarCatalog.astra(), "dark", focus);
      // Ordinary spawn and real driving towards the beam; no change of production spawn or controls.
      var driving = new TrackSession(definition);
      TrackPoint anchor = grid.gantry().centre();
      var gas = new DrivingActions(1f, 0f, 0f, false, true);
      boolean reached = false;
      for(int i=0;i<1200;i++){
        driving.step(gas,1d/120);
        var car=driving.visualSnapshot();
        if(Math.hypot(car.x()-anchor.x(),car.y()-anchor.y()) < 16f){reached=true;break;}
      }
      if(!reached)throw new Error("normal controls did not reach gantry");
      capture(driving, CarCatalog.astra(), "passing", driving.visualSnapshot());
    }
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface);eglDestroyContext(display,context);eglTerminate(display);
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
