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
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrainingSummaryScreen;
import com.davidpe.overdriverally.application.race.TrainingSessionSummary;
import com.davidpe.overdriverally.domain.race.CompletedLap;
import static org.lwjgl.egl.EGL10.*;
import static org.lwjgl.egl.EGL12.*;
import static org.lwjgl.egl.EGL14.*;
public class HeadlessSummary {
  static int width=1280,height=720;
  static Object zero(Class<?> c) {
    if(c==boolean.class)return false;if(c==int.class)return 0;if(c==long.class)return 0L;
    if(c==float.class)return 0f;if(c==double.class)return 0d;return null;
  }
  static GLVersion gv;
  public static void main(String[] args) throws Exception {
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
    var laps=new ArrayList<CompletedLap>();
    double[] vals={72.352,69.178,67.943,68.701,65.124,66.879,66.011,67.502};
    for(int i=0;i<vals.length;i++)laps.add(new CompletedLap(i+1,vals[i],20,23,vals[i]-43));
    new java.io.File("docs/evidence/ove-202").mkdirs();
    for(var size:new int[][]{{800,600},{1280,720}}){
      width=size[0];height=size[1];
      capture(List.of(),"empty",false);capture(laps.subList(0,1),"one-lap",false);
      capture(laps,"multiple",false);capture(laps,"second-page",true);
    }
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface);eglDestroyContext(display,context);eglTerminate(display);
  }
  static void capture(List<CompletedLap> laps,String name,boolean next){
    final boolean[] pressed={false};
    GameInput input=new GameInput(new GameInput.KeyState(){
      public boolean pressed(int k){return pressed[0]&&k==GameInput.KEY_RIGHT;}
      public boolean justPressed(int k){return false;}
    });
    var screen=new TrainingSummaryScreen(input,r->{},new TrainingSessionSummary("MONZA","OPEL ASTRA",laps));
    screen.show();screen.resize(width,height);pressed[0]=next;input.poll();screen.render(1f/60f);
    var pixels=ScreenUtils.getFrameBufferPixels(0,0,width,height,true);
    var pix=new Pixmap(width,height,Pixmap.Format.RGBA8888);
    pix.getPixels().put(pixels);
    PixmapIO.writePNG(new FileHandle("docs/evidence/ove-202/"+name+"-"+width+"x"+height+".png"),pix);
    pix.dispose();screen.dispose();
    System.out.println(name+" "+width+"x"+height);
  }
}
