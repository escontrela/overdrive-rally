package com.badlogic.gdx.backends.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.SelectiveBloom;
import java.util.Arrays;

/** Actual GPU-path checks: no brightness extraction, correct FBO orientation, clearing on off,
 * deterministic fixed position, and in-session resize. Runs on the same EGL backend as race evidence. */
public final class HeadlessSelectiveBloomEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args) throws Exception {
        width=800;height=600;
        var egl=initializeGraphics();
        var camera=new OrthographicCamera(800,600);
        var viewport=new FitViewport(800,600,camera);
        try {
            var bloom=new SelectiveBloom();
            try {
                for(var size:new int[][]{{800,600},{1280,720},{800,600}}) {
                    width=size[0];height=size[1];viewport.update(width,height,false);
                    camera.position.set(0,0,0);camera.update();
                    var first=render(bloom,viewport,camera,true);
                    var again=render(bloom,viewport,camera,true);
                    if(!Arrays.equals(first,again))throw new AssertionError("Static bloom flicker");
                    var off=render(bloom,viewport,camera,false);
                    int x=viewport.getScreenX()+Math.round(viewport.getScreenWidth()*.3125f);
                    int y=viewport.getScreenY()+Math.round(viewport.getScreenHeight()*.7f);
                    int flipY=viewport.getScreenY()+Math.round(viewport.getScreenHeight()*.3f);
                    if(red(first,x,y)<=red(off,x,y)+12)throw new AssertionError("Emitter not present at correct world point");
                    if(red(first,x,flipY)!=red(off,x,flipY))throw new AssertionError("Vertical FBO inversion or stray bloom");
                    if(!Arrays.equals(off,render(bloom,viewport,camera,false)))throw new AssertionError("Stale source after OFF");
                    if(Gdx.gl.glGetError()!=0)throw new AssertionError("GL error");
                    System.out.printf("%dx%d source=%d base=%d mirrored=%d static=identical%n",width,height,red(first,x,y),red(off,x,y),red(first,x,flipY));
                }
            } finally {bloom.dispose();}
        } finally {closeGraphics(egl);}
    }
    private static byte[] render(SelectiveBloom bloom,FitViewport viewport,OrthographicCamera camera,boolean on) {
        bloom.prepare(viewport,camera,mask->{if(on)mask.emitter(-150,120,21,Color.RED,1);});
        // Bright backbuffer alone must not trigger glow. The source mask was independently cleared.
        ScreenUtils.clear(.2f,.2f,.2f,1);viewport.apply();bloom.composite(camera,.8f);
        return ScreenUtils.getFrameBufferPixels(0,0,width,height,false);
    }
    private static int red(byte[] data,int x,int y){return data[4*(y*width+x)]&255;}
}
