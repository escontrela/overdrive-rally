package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.BufferUtils;
import java.nio.IntBuffer;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout;
import com.davidpe.overdriverally.domain.track.SceneryPlacement;
import com.davidpe.overdriverally.domain.track.TreePlacement;
import java.util.ArrayList;
import java.util.List;

/** Ground-plane AO approximation. Cached, soft oriented footprints from visual geometry instead of
 * screen-space depth (unavailable in a sprite world). No collision shape or physical state changes. */
public final class ContactOcclusionRenderer implements Disposable {
    private static final int SIZE = 64;
    private static final Color TINT = new Color(.035f, .045f, .050f, 1f);
    private final Texture mask;
    private final TextureRegion region;
    private final SpriteBatch batch;
    private final List<Footprint> staticFootprints;
    private final float opacity;
    private OrthographicCamera camera;
    private boolean drawing, disposed, blendEnabled;
    private final IntBuffer glValue=BufferUtils.newIntBuffer(4);
    private int srcRgb,dstRgb,srcAlpha,dstAlpha;

    record Footprint(float x, float y, float width, float height, float rotation, float weight) {}

    static Footprint footprint(SceneryPlacement p) {
        float weight = switch (p.kind()) {
            case CAR, SUV, VAN, CARAVAN, BAR_KIOSK, BUILDING, AWNING -> .72f;
            case PARASOL, PATIO_TABLE, TABLE -> .46f;
            // Flat ground markings and sprite-embedded crowded stands already have shading.
            case PARKING, TERRACE, SPECTATOR, GRANDSTAND -> 0f;
        };
        return new Footprint(p.center().x(), p.center().y(), p.width() * 1.14f,
                p.height() * 1.14f, p.rotationDegrees(), weight);
    }

    /** Soft rounded rectangle: center is dense, edge and corners continuously fade to zero. */
    static float maskAlpha(float u, float v) {
        float dx = Math.max(0, Math.abs(u) - .44f);
        float dy = Math.max(0, Math.abs(v) - .44f);
        float t = Math.max(0, Math.min(1, (float)Math.hypot(dx, dy) / .56f));
        return 1f - t*t*(3f-2f*t);
    }

    public ContactOcclusionRenderer(List<SceneryPlacement> placements, List<TreePlacement> trees,
            VisualLightingProfile profile) {
        opacity = profile.contactOpacity();
        var footprints = new ArrayList<Footprint>();
        for (var p : placements) {
            Footprint f = footprint(p);
            if (f.weight() > 0) footprints.add(f);
        }
        for (var tree : trees) {
            // Smaller than the crown and softly fades; the sprite retains its original shadow.
            float size = Math.min(tree.drawnSize() * .82f, tree.canopyRadius() * 1.72f);
            footprints.add(new Footprint(tree.centerX()+size*.07f, tree.centerY()-size*.05f,
                    size, size*.83f, tree.rotationDegrees(), .48f));
        }
        staticFootprints = List.copyOf(footprints);
        Pixmap pix = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
        try {
            pix.setBlending(Pixmap.Blending.None);
            for (int y=0;y<SIZE;y++) for (int x=0;x<SIZE;x++) {
                float a = maskAlpha(x*2f/(SIZE-1)-1f, y*2f/(SIZE-1)-1f);
                pix.drawPixel(x,y,0xffffff00 | Math.round(255*a));
            }
            mask = new Texture(pix);
        } finally { pix.dispose(); }
        mask.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        mask.setWrap(Texture.TextureWrap.ClampToEdge,Texture.TextureWrap.ClampToEdge);
        region = new TextureRegion(mask);
        try { batch = new SpriteBatch(); }
        catch (RuntimeException | Error failure) { mask.dispose(); throw failure; }
    }

    public void drawStatic(OrthographicCamera camera) {
        begin(camera);
        try {
            for (Footprint f : staticFootprints)
                draw(f.x(),f.y(),f.width(),f.height(),f.rotation(),f.weight());
        } finally { end(); }
    }

    public void begin(OrthographicCamera camera) {
        if (disposed || drawing) throw new IllegalStateException("Invalid AO pass");
        this.camera = camera;
        blendEnabled=Gdx.gl.glIsEnabled(GL20.GL_BLEND);
        srcRgb=read(GL20.GL_BLEND_SRC_RGB); dstRgb=read(GL20.GL_BLEND_DST_RGB);
        srcAlpha=read(GL20.GL_BLEND_SRC_ALPHA); dstAlpha=read(GL20.GL_BLEND_DST_ALPHA);
        batch.setProjectionMatrix(camera.combined);
        try { batch.begin(); drawing=true; }
        catch (RuntimeException | Error failure) { restoreBlend(); camera=null; throw failure; }
    }

    public void drawVehicle(Astra.Snapshot car, AstraSpriteLayout layout) {
        if (car == null) return;
        float width=layout.visibleWidthWorld(car.steeringPose());
        float length=layout.visibleLengthWorld(car.steeringPose());
        draw(car.x(),car.y(),width*1.42f,length*1.25f,car.spriteRotationDegrees(),1f);
    }

    private void draw(float x,float y,float width,float height,float rotation,float weight) {
        if (!drawing) throw new IllegalStateException("AO pass not open");
        float radius = Math.max(width,height);
        if (Math.abs(x-camera.position.x)>camera.viewportWidth*camera.zoom/2+radius
                || Math.abs(y-camera.position.y)>camera.viewportHeight*camera.zoom/2+radius) return;
        batch.setColor(TINT.r,TINT.g,TINT.b,opacity*weight);
        batch.draw(region,x-width/2,y-height/2,width/2,height/2,width,height,1,1,rotation);
    }

    public void end() {
        if (!drawing) return;
        drawing=false;
        try { batch.end(); } finally { restoreBlend(); camera=null; }
    }

    private int read(int name) {
        glValue.clear(); Gdx.gl.glGetIntegerv(name,glValue); return glValue.get(0);
    }

    private void restoreBlend() {
        Gdx.gl.glBlendFuncSeparate(srcRgb,dstRgb,srcAlpha,dstAlpha);
        if(blendEnabled) Gdx.gl.glEnable(GL20.GL_BLEND);
        else Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    @Override public void dispose() {
        if(disposed) return;
        end(); disposed=true;
        try { batch.dispose(); } finally { mask.dispose(); }
    }
}
