package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.Viewport;
import java.nio.IntBuffer;
import java.util.function.Consumer;

/** A bounded emissive-only bloom mask, two separable Gaussian passes, additive world composite.
 * Ordinary scene brightness never enters the mask, so white paint, cars and the HUD cannot bloom.
 * Render source sprites in world coordinates with a smooth footprint to avoid subpixel flashes. */
public final class SelectiveBloom implements Disposable {
    private static final String BLUR = """
        #ifdef GL_ES
        precision mediump float;
        #endif
        varying vec4 v_color;
        varying vec2 v_uv;
        uniform sampler2D u_texture;
        uniform vec2 u_step;
        void main() {
            vec3 c=texture2D(u_texture,v_uv).rgb*0.227027;
            c+=(texture2D(u_texture,v_uv+u_step*1.384615).rgb
               +texture2D(u_texture,v_uv-u_step*1.384615).rgb)*0.316216;
            c+=(texture2D(u_texture,v_uv+u_step*3.230769).rgb
               +texture2D(u_texture,v_uv-u_step*3.230769).rgb)*0.070270;
            gl_FragColor=vec4(c,1.0)*v_color;
        }
        """;
    private final ShaderProgram shader;
    private final SpriteBatch batch;
    private final Texture seed;
    private FrameBuffer mask, scratch;
    private TextureRegion maskRegion, scratchRegion;
    private final IntBuffer value=BufferUtils.newIntBuffer(4);
    private final int[] blend=new int[4];
    private boolean blendEnabled, collecting, disposed;
    private OrthographicCamera camera;
    private int emitters;

    public SelectiveBloom() {
        shader=new ShaderProgram(WorldColorGrade.VERTEX,BLUR);
        if(!shader.isCompiled()) { String log=shader.getLog(); shader.dispose(); throw new IllegalStateException("Bloom blur: "+log); }
        SpriteBatch createdBatch=null; Texture createdSeed=null;
        try {
            createdBatch=new SpriteBatch();
            Pixmap p=new Pixmap(32,32,Pixmap.Format.RGBA8888);
            try {
                p.setBlending(Pixmap.Blending.None);
                for(int y=0;y<32;y++) for(int x=0;x<32;x++)
                    p.drawPixel(x,y,0xffffff00 | Math.round(seedAlpha(2*x/31f-1,2*y/31f-1)*255));
                createdSeed=new Texture(p);
                createdSeed.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
            } finally { p.dispose(); }
        } catch(RuntimeException|Error failure) {
            if(createdBatch!=null)createdBatch.dispose(); if(createdSeed!=null)createdSeed.dispose();shader.dispose();throw failure;
        }
        batch=createdBatch;seed=createdSeed;
    }

    static float seedAlpha(float x,float y) {
        float t=Math.max(0,1-x*x-y*y);
        return t*t;
    }
    static int[] dimensions(int width,int height) {
        float scale=Math.min(.5f,Math.min(960f/Math.max(1,width),720f/Math.max(1,height)));
        return new int[]{Math.max(1,Math.round(width*scale)),Math.max(1,Math.round(height*scale))};
    }
    static boolean visible(OrthographicCamera c,float x,float y,float radius) {
        return Math.abs(x-c.position.x)<=c.viewportWidth*c.zoom/2+radius
            && Math.abs(y-c.position.y)<=c.viewportHeight*c.zoom/2+radius;
    }
    private static FrameBuffer buffer(int w,int h) {
        FrameBuffer f=new FrameBuffer(Pixmap.Format.RGBA8888,w,h,false);
        f.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
        f.getColorBufferTexture().setWrap(Texture.TextureWrap.ClampToEdge,Texture.TextureWrap.ClampToEdge);
        return f;
    }
    private static TextureRegion region(FrameBuffer f) {
        TextureRegion r=new TextureRegion(f.getColorBufferTexture());r.flip(false,true);return r;
    }
    private void resize(Viewport viewport) {
        float sx=Gdx.graphics.getBackBufferWidth()/(float)Math.max(1,Gdx.graphics.getWidth());
        float sy=Gdx.graphics.getBackBufferHeight()/(float)Math.max(1,Gdx.graphics.getHeight());
        int[] size=dimensions(Math.round(viewport.getScreenWidth()*sx),Math.round(viewport.getScreenHeight()*sy));
        if(mask!=null && mask.getWidth()==size[0] && mask.getHeight()==size[1])return;
        FrameBuffer next=buffer(size[0],size[1]), other=null;
        try {other=buffer(size[0],size[1]);}
        catch(RuntimeException|Error failure){next.dispose();throw failure;}
        if(mask!=null)mask.dispose(); if(scratch!=null)scratch.dispose();
        mask=next;scratch=other;maskRegion=region(mask);scratchRegion=region(scratch);
    }

    /** Must be called before any world framebuffer is bound. Body submits only actual emitters. */
    public void prepare(Viewport viewport,OrthographicCamera camera,Consumer<SelectiveBloom> source) {
        if(disposed||collecting)throw new IllegalStateException("Invalid bloom pass");
        resize(viewport);this.camera=camera;emitters=0;saveBlend();
        try {
            mask.begin();
            try {
                Gdx.gl.glClearColor(0,0,0,1);Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
                batch.setProjectionMatrix(camera.combined);batch.setShader(null);batch.enableBlending();
                batch.setBlendFunctionSeparate(GL20.GL_SRC_ALPHA,GL20.GL_ONE,GL20.GL_ZERO,GL20.GL_ONE);
                batch.begin();collecting=true;
                try {source.accept(this);}finally{collecting=false;batch.end();}
            }finally{mask.end();}
            if(emitters>0) {
                blur(scratch,maskRegion,1.25f/mask.getWidth(),0);
                blur(mask,scratchRegion,0,1.25f/mask.getHeight());
            }
        }finally{this.camera=null;batch.setShader(null);batch.enableBlending();batch.setColor(Color.WHITE);restoreBlend();}
    }

    public void emitter(float x,float y,float radius,Color color,float strength) {
        if(!collecting)throw new IllegalStateException("Bloom mask is not open");
        if(strength<=0||!visible(camera,x,y,radius+camera.viewportWidth*camera.zoom*16/mask.getWidth()))return;
        batch.setColor(color.r,color.g,color.b,Math.min(1,strength));
        batch.draw(seed,x-radius,y-radius,2*radius,2*radius);emitters++;
    }
    private void blur(FrameBuffer target,TextureRegion input,float dx,float dy) {
        target.begin();
        try {
            batch.setShader(shader);batch.disableBlending();batch.setColor(Color.WHITE);batch.begin();
            try{shader.setUniformf("u_step",dx,dy);drawScreen(input,camera);}finally{batch.end();}
        }finally{target.end();}
    }
    /** Composite within the world's color target, never in the HUD pass. */
    public void composite(OrthographicCamera camera,float intensity) {
        if(disposed || collecting || mask==null || emitters==0 || intensity<=0)return;
        saveBlend();
        try {
            batch.setProjectionMatrix(camera.combined);batch.setShader(null);batch.enableBlending();
            batch.setBlendFunctionSeparate(GL20.GL_ONE,GL20.GL_ONE,GL20.GL_ZERO,GL20.GL_ONE);
            batch.setColor(intensity,intensity,intensity,1);batch.begin();
            try{drawScreen(maskRegion,camera);}finally{batch.end();}
        }finally{batch.setColor(Color.WHITE);restoreBlend();}
    }
    private void drawScreen(TextureRegion r,OrthographicCamera c) {
        float w=c.viewportWidth*c.zoom,h=c.viewportHeight*c.zoom;
        batch.draw(r,c.position.x-w/2,c.position.y-h/2,w,h);
    }
    private int read(int p){value.clear();Gdx.gl.glGetIntegerv(p,value);return value.get(0);}
    private void saveBlend(){blendEnabled=Gdx.gl.glIsEnabled(GL20.GL_BLEND);blend[0]=read(GL20.GL_BLEND_SRC_RGB);blend[1]=read(GL20.GL_BLEND_DST_RGB);blend[2]=read(GL20.GL_BLEND_SRC_ALPHA);blend[3]=read(GL20.GL_BLEND_DST_ALPHA);}
    private void restoreBlend(){Gdx.gl.glBlendFuncSeparate(blend[0],blend[1],blend[2],blend[3]);if(blendEnabled)Gdx.gl.glEnable(GL20.GL_BLEND);else Gdx.gl.glDisable(GL20.GL_BLEND);}
    @Override public void dispose(){if(disposed)return;disposed=true;try{batch.dispose();}finally{try{shader.dispose();}finally{try{seed.dispose();}finally{if(mask!=null)mask.dispose();if(scratch!=null)scratch.dispose();}}}}
}
