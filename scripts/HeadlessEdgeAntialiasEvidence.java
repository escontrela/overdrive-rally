package com.badlogic.gdx.backends.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.VisualLightingProfile;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.WorldColorGrade;
import java.util.Arrays;

/** Render the actual grade shader on a known diagonal and flat scene. Test edge-only coverage,
 * deterministic repeated frames and resize. No simulated scene or image postprocessing. */
public final class HeadlessEdgeAntialiasEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args) throws Exception {
        width=800;height=600;
        var egl=initializeGraphics();
        var camera=new OrthographicCamera(800,600);
        var viewport=new FitViewport(800,600,camera);
        var off=new VisualLightingProfile(1,1,0,0,0,0,0,0,0,0);
        var on=new VisualLightingProfile(1,1,0,0,0,0,0,0,0,.8f);
        WorldColorGrade before=new WorldColorGrade(off),after=new WorldColorGrade(on);
        ShapeRenderer shape=new ShapeRenderer();
        try {
            for(var size:new int[][]{{800,600},{1280,720},{800,600}}) {
                width=size[0];height=size[1];viewport.update(width,height,false);
                camera.position.set(0,0,0);camera.update();
                var a=render(before,shape,viewport,camera);
                var b=render(after,shape,viewport,camera);
                if(!Arrays.equals(b,render(after,shape,viewport,camera)))throw new AssertionError("Static edge flicker");
                int partialBefore=partial(a),partialAfter=partial(b);
                if(partialAfter<=partialBefore+100)throw new AssertionError("No meaningful diagonal coverage gain");
                if(!samePatch(a,b,viewport.getScreenX()+20,viewport.getScreenY()+20,20))throw new AssertionError("Flat area changed");
                if(Gdx.gl.glGetError()!=0)throw new AssertionError("GL error");
                System.out.printf("%dx%d partial edge pixels %d -> %d, flat/static identical%n",width,height,partialBefore,partialAfter);
            }
        }finally{shape.dispose();before.dispose();after.dispose();closeGraphics(egl);}
    }
    private static byte[] render(WorldColorGrade grade,ShapeRenderer shape,FitViewport viewport,OrthographicCamera camera) {
        ScreenUtils.clear(Color.BLACK);viewport.apply();grade.begin(viewport,Color.BLACK);
        try {
            shape.setProjectionMatrix(camera.combined);shape.begin(ShapeRenderer.ShapeType.Filled);
            shape.setColor(Color.WHITE);shape.triangle(-280,-120,290,207,290,-120);shape.end();
        }finally{grade.end();}
        viewport.apply();grade.draw(camera);return ScreenUtils.getFrameBufferPixels(0,0,width,height,false);
    }
    private static boolean samePatch(byte[] a,byte[] b,int x,int y,int size) {
        for(int j=y;j<y+size;j++)for(int i=x;i<x+size;i++)if(a[(j*width+i)*4]!=b[(j*width+i)*4])return false;
        return true;
    }
    private static int partial(byte[] a){int count=0;for(int i=0;i<a.length;i+=4){int v=a[i]&255;if(v>10&&v<245)count++;}return count;}
}
