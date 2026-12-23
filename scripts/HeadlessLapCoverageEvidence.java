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
public class HeadlessLapCoverageEvidence {
  static int width=1280,height=720;
  static String output="docs/evidence/ove-206/raw";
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
    for (var size : new int[][]{{800,600},{1280,720}}) {
      width=size[0]; height=size[1];
      captureSettings(85);
      captureSettings(90);
    }
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface);eglDestroyContext(display,context);eglTerminate(display);
  }
  static void captureSettings(int percent) {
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
      screen.setLapCoverageSettings(new com.davidpe.overdriverally.domain.race.LapCoverageRequirement(percent), ignored->{});
      screen.show();screen.resize(width,height);screen.render(0f);
      var pix=new Pixmap(width,height,Pixmap.Format.RGBA8888);
      pix.getPixels().put(ScreenUtils.getFrameBufferPixels(0,0,width,height,true));
      PixmapIO.writePNG(new FileHandle(output+"/settings-coverage-"+percent+"-"+width+"x"+height+".png"),pix);
      pix.dispose();
    } finally {screen.dispose();}
  }

}
