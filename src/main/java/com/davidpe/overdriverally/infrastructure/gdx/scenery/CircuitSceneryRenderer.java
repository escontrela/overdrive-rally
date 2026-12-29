package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.track.SceneryPlacement;
import java.util.List;

/** Draws an immutable decoration plan with one atlas and the screen's existing sprite batch.
 * All sprite regions and conservative world bounds are cached at construction.
 */
public final class CircuitSceneryRenderer implements Disposable {
    static final String ATLAS = "assets/images/scenery/circuit/circuit-scenery.png";
    private static final int CELL_SIZE = 256;
    private static final int VARIANTS = 4;
    private final Texture texture, industrialTexture, urbanTexture, landmarkTexture;
    private final List<Drawable> drawables;
    private boolean disposed;
    private int visibleCount;
    private final SpectatorIdle.Clock idleClock = new SpectatorIdle.Clock();

    private record Drawable(SceneryPlacement placement, Aabb bounds, TextureRegion region,
            SpectatorIdle.Motion idle) {
        static Drawable of(SceneryPlacement p, TextureRegion region) {
            var idle = SpectatorIdle.forPlacement(p);
            var bounds = idle == null ? p.bounds() : p.bounds().expanded(idle.radius());
            return new Drawable(p, bounds, region, idle);
        }
    }

    public CircuitSceneryRenderer(List<SceneryPlacement> placements) {
        if (placements.isEmpty()) {
            texture = null; industrialTexture=null; urbanTexture=null; landmarkTexture=null; drawables = List.of(); return;
        }
        Texture created = new Texture(ATLAS);
        Texture industrial = null;
        Texture urban = null;
        Texture landmark = null;
        try {
            int kinds = SceneryPlacement.Kind.INDUSTRIAL_HALL.ordinal();
            if (created.getWidth() != CELL_SIZE * kinds || created.getHeight() != CELL_SIZE * VARIANTS) {
                throw new IllegalStateException("Unexpected circuit scenery atlas dimensions");
            }
            created.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            TextureRegion[][] regions = new TextureRegion[SceneryPlacement.Kind.values().length][VARIANTS];
            for (int k = 0; k < kinds; k++) for (int v = 0; v < VARIANTS; v++) {
                regions[k][v] = new TextureRegion(created, k * CELL_SIZE, v * CELL_SIZE,
                        CELL_SIZE, CELL_SIZE);
            }
            if(placements.stream().anyMatch(p->p.kind()==SceneryPlacement.Kind.INDUSTRIAL_HALL)) {
                industrial=new Texture("assets/images/scenery/circuit/industrial-halls.png");
                if(industrial.getWidth()!=CELL_SIZE||industrial.getHeight()!=CELL_SIZE*VARIANTS)throw new IllegalStateException("Unexpected industrial atlas dimensions");
                industrial.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
                for(int v=0;v<VARIANTS;v++)regions[kinds][v]=new TextureRegion(industrial,0,v*CELL_SIZE,CELL_SIZE,CELL_SIZE);
            }
            if(placements.stream().anyMatch(p->p.kind()==SceneryPlacement.Kind.URBAN_HOUSE)) {
                urban=new Texture("assets/images/scenery/circuit/urban-houses.png");
                if(urban.getWidth()!=CELL_SIZE||urban.getHeight()!=CELL_SIZE*VARIANTS)throw new IllegalStateException("Unexpected urban house atlas dimensions");
                urban.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
                for(int v=0;v<VARIANTS;v++)regions[SceneryPlacement.Kind.URBAN_HOUSE.ordinal()][v]=new TextureRegion(urban,0,v*CELL_SIZE,CELL_SIZE,CELL_SIZE);
            }
            if(placements.stream().anyMatch(p->p.kind()==SceneryPlacement.Kind.URBAN_LANDMARK||p.kind()==SceneryPlacement.Kind.TRUCK||p.kind()==SceneryPlacement.Kind.URBAN_COMMERCIAL||p.kind()==SceneryPlacement.Kind.URBAN_INDUSTRIAL_CUSTOM||p.kind()==SceneryPlacement.Kind.URBAN_CORNER)) {
                landmark=new Texture("assets/images/scenery/circuit/arteixo-industrial-landmarks.png");
                if(landmark.getWidth()!=CELL_SIZE*4||landmark.getHeight()!=CELL_SIZE*VARIANTS)throw new IllegalStateException("Unexpected industrial landmark atlas dimensions");
                landmark.setFilter(Texture.TextureFilter.Linear,Texture.TextureFilter.Linear);
                for(int v=0;v<VARIANTS;v++){
                    regions[SceneryPlacement.Kind.URBAN_LANDMARK.ordinal()][v]=new TextureRegion(landmark,0,v*CELL_SIZE,CELL_SIZE,CELL_SIZE);
                    regions[SceneryPlacement.Kind.TRUCK.ordinal()][v]=new TextureRegion(landmark,CELL_SIZE,v*CELL_SIZE,CELL_SIZE,CELL_SIZE);
                    regions[SceneryPlacement.Kind.URBAN_COMMERCIAL.ordinal()][v]=new TextureRegion(landmark,2*CELL_SIZE,v*CELL_SIZE,CELL_SIZE,CELL_SIZE);
                    regions[SceneryPlacement.Kind.URBAN_INDUSTRIAL_CUSTOM.ordinal()][v]=new TextureRegion(landmark,3*CELL_SIZE,v*CELL_SIZE,CELL_SIZE,CELL_SIZE);
                    regions[SceneryPlacement.Kind.URBAN_CORNER.ordinal()][v]=new TextureRegion(landmark,3*CELL_SIZE,3*CELL_SIZE,CELL_SIZE,CELL_SIZE);
                }
            }
            drawables = placements.stream().map(p -> Drawable.of(p,
                    regions[p.kind().ordinal()][p.variant()])).toList();
            texture = created;
            industrialTexture=industrial;
            urbanTexture=urban;
            landmarkTexture=landmark;
        } catch (RuntimeException | Error failure) {
            created.dispose();
            if(industrial!=null)industrial.dispose();
            if(urban!=null)urban.dispose();
            if(landmark!=null)landmark.dispose();
            throw failure;
        }
    }

    /** Advance only presentation time; paused and hidden sessions do not move spectators. */
    public void advanceIdle(float delta, boolean active) { idleClock.advance(delta, active); }

    public void render(SpriteBatch batch, OrthographicCamera camera) {
        if (disposed) throw new IllegalStateException("Scenery renderer disposed");
        float hw = camera.viewportWidth * camera.zoom / 2f, hh = camera.viewportHeight * camera.zoom / 2f;
        float left = camera.position.x - hw, right = camera.position.x + hw;
        float bottom = camera.position.y - hh, top = camera.position.y + hh;
        visibleCount = 0;
        for (Drawable d : drawables) if (intersects(d.bounds(), left, bottom, right, top)) visibleCount++;
        if (visibleCount == 0) return;
        batch.setProjectionMatrix(camera.combined);
        float previousColor = batch.getPackedColor();
        batch.setPackedColor(Color.WHITE_FLOAT_BITS);
        batch.begin();
        try {
            for (Drawable d : drawables) {
                if (!intersects(d.bounds(), left, bottom, right, top)) continue;
                SceneryPlacement p = d.placement();
                float w = p.width(), h = p.height();
                float x = p.center().x(), y = p.center().y();
                if (d.idle() != null) {
                    float shift = d.idle().displacement(idleClock.seconds());
                    x += d.idle().dx() * shift;
                    y += d.idle().dy() * shift;
                }
                batch.draw(d.region(), x - w / 2, y - h / 2,
                        w / 2, h / 2, w, h, 1, 1, p.rotationDegrees());
            }
        } finally {
            batch.end();
            batch.setPackedColor(previousColor);
        }
    }

    private static boolean intersects(Aabb box, float left, float bottom, float right, float top) {
        return box.maxX() >= left && box.minX() <= right && box.maxY() >= bottom && box.minY() <= top;
    }

    public int visibleCount() { return visibleCount; }

    @Override public void dispose() {
        if (disposed) return;
        disposed = true;
        if (texture != null) texture.dispose();
        if (industrialTexture != null) industrialTexture.dispose();
        if (urbanTexture != null) urbanTexture.dispose();
        if(landmarkTexture!=null)landmarkTexture.dispose();
    }
}
