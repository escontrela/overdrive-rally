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
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.StraightGrandstand;
import java.util.ArrayList;
import java.util.List;

/** Ground-plane AO approximation. Cached, soft oriented footprints from visual geometry instead of
 * screen-space depth (unavailable in a sprite world). No collision shape or physical state changes. */
public final class ContactOcclusionRenderer implements Disposable {
    private static final int SIZE = 64;
    private static final Color TINT = new Color(.035f, .045f, .050f, 1f);
    private final Texture mask;
    private final TextureRegion region, roundRegion;
    private final SpriteBatch batch;
    private final List<Footprint> staticFootprints;
    private final float opacity, sunOpacity;
    private final List<SunShadowProjection.Shape> sunCasters;
    private OrthographicCamera camera;
    private boolean drawing, disposed, blendEnabled;
    private final IntBuffer glValue=BufferUtils.newIntBuffer(4);
    private int srcRgb,dstRgb,srcAlpha,dstAlpha;

    record Footprint(float x, float y, float width, float height, float rotation, float weight) {}

    static Footprint footprint(SceneryPlacement p) {
        float weight = switch (p.kind()) {
            case CAR, SUV, VAN, CARAVAN, BAR_KIOSK, BUILDING, INDUSTRIAL_HALL, URBAN_HOUSE, URBAN_LANDMARK, URBAN_COMMERCIAL, URBAN_INDUSTRIAL_CUSTOM, URBAN_CORNER, TRUCK, AWNING -> .72f;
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
            VisualLightingProfile profile, TrackDefinition circuit) {
        opacity = profile.contactOpacity();
        sunOpacity = profile.sunShadowOpacity();
        sunCasters = sunOpacity > 0 ? sunCasters(placements,trees,circuit) : List.of();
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
        Pixmap pix = new Pixmap(SIZE * 2, SIZE, Pixmap.Format.RGBA8888);
        try {
            pix.setBlending(Pixmap.Blending.None);
            for (int y=0;y<SIZE;y++) for (int x=0;x<SIZE;x++) {
                float a = maskAlpha(x*2f/(SIZE-1)-1f, y*2f/(SIZE-1)-1f);
                pix.drawPixel(x,y,0xffffff00 | Math.round(255*a));
                float u=x*2f/(SIZE-1)-1f, v=y*2f/(SIZE-1)-1f;
                float t=Math.max(0f,Math.min(1f,((float)Math.hypot(u,v)-.44f)/.56f));
                pix.drawPixel(x+SIZE,y,0xffffff00 | Math.round(255*(1-t*t*(3-2*t))));
            }
            mask = new Texture(pix);
        } finally { pix.dispose(); }
        mask.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        mask.setWrap(Texture.TextureWrap.ClampToEdge,Texture.TextureWrap.ClampToEdge);
        region = new TextureRegion(mask,0,0,SIZE,SIZE);
        roundRegion = new TextureRegion(mask,SIZE,0,SIZE,SIZE);
        try { batch = new SpriteBatch(); }
        catch (RuntimeException | Error failure) { mask.dispose(); throw failure; }
    }

    /** Cached projection in daylight; flat markings and people deliberately do not cast these shadows. */
    static List<SunShadowProjection.Shape> sunCasters(List<SceneryPlacement> placements,
            List<TreePlacement> trees, TrackDefinition circuit) {
        var result=new ArrayList<SunShadowProjection.Shape>();
        for (var p:placements) {
            float shortSide=Math.min(p.width(),p.height());
            float rise=switch(p.kind()) {
                case BUILDING, INDUSTRIAL_HALL, URBAN_HOUSE, URBAN_LANDMARK, URBAN_COMMERCIAL, URBAN_INDUSTRIAL_CUSTOM, URBAN_CORNER -> shortSide*.65f;
                case BAR_KIOSK, CARAVAN, VAN, AWNING -> shortSide*.42f;
                case PARASOL -> shortSide*.45f;
                case CAR, SUV -> shortSide*.24f;
                default -> 0f;
            };
            if(rise>0) result.add(SunShadowProjection.project(p.center().x(),p.center().y(),
                    p.width()*.80f,p.height()*.80f,p.rotationDegrees(),rise,.8f,
                    p.kind()==SceneryPlacement.Kind.PARASOL));
        }
        for(var tree:trees) {
            float crown=tree.canopyRadius()*1.62f;
            result.add(SunShadowProjection.project(tree.centerX(),tree.centerY(),crown,crown*.9f,
                    -35f,tree.drawnSize()*.48f,.80f,true));
        }
        for(var stand:circuit.grandstands()) {
            if(stand instanceof StraightGrandstand straight) {
                result.add(SunShadowProjection.project(straight.centerX(),straight.centerY(),
                        straight.depth(),straight.length(),-straight.headingDegrees(),
                        straight.depth()*.38f,.76f,false));
            }
        }
        for(var tower:circuit.controlTowers()) {
            result.add(SunShadowProjection.project(tower.centerX(),tower.centerY(),
                    tower.footprintLength(),tower.footprintDepth(),tower.spriteRotationDegrees(),
                    tower.footprintDepth()*.80f,.88f,true));
        }
        return List.copyOf(result);
    }

    public void drawSunStatic(OrthographicCamera camera) {
        if(sunCasters.isEmpty()) return;
        begin(camera);
        try {
            for(var s:sunCasters) drawMask(s.x(),s.y(),s.width(),s.height(),s.rotation(),
                    sunOpacity*s.weight(),s.round());
        } finally { end(); }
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
        if(sunOpacity==0) {
            draw(car.x(),car.y(),width*1.42f,length*1.25f,car.spriteRotationDegrees(),1f);
        } else {
            // Replace the previous vehicle AO footprint by one projected soft footprint, never
            // add another car shadow. The existing suspension/roll shadow remains intact.
            var s=SunShadowProjection.project(car.x(),car.y(),width*1.15f,length*1.1f,
                    car.spriteRotationDegrees(),width*.38f,1f,false);
            drawMask(s.x(),s.y(),s.width(),s.height(),s.rotation(),opacity*.90f,false);
        }
    }

    private void draw(float x,float y,float width,float height,float rotation,float weight) {
        drawMask(x,y,width,height,rotation,opacity*weight,false);
    }

    private void drawMask(float x,float y,float width,float height,float rotation,float alpha,boolean round) {
        if (!drawing) throw new IllegalStateException("AO pass not open");
        float radius = Math.max(width,height);
        if (Math.abs(x-camera.position.x)>camera.viewportWidth*camera.zoom/2+radius
                || Math.abs(y-camera.position.y)>camera.viewportHeight*camera.zoom/2+radius) return;
        batch.setColor(TINT.r,TINT.g,TINT.b,alpha);
        batch.draw(round ? roundRegion : region,x-width/2,y-height/2,width/2,height/2,width,height,1,1,rotation);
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
