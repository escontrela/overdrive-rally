package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.math.EarClippingTriangulator;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.track.CircuitLandscape;
import java.util.ArrayList;
import java.util.List;

/** Textured, world-anchored land parcels. Cached in the existing road batch before kerbs and
 * racing asphalt. No framebuffer, extra screen pass, per-frame triangulation or random noise. */
final class TerrainCoverRenderer implements Disposable {
    private record Parcel(CircuitLandscape.CoverKind kind, TrackMesh mesh, Aabb bounds) {}
    private final List<Parcel> parcels, markings;
    private final Texture green;

    TerrainCoverRenderer(List<CircuitLandscape.Cover> cover) {
        var result=new ArrayList<Parcel>();
        var triangulator=new EarClippingTriangulator();
        for(var area:cover) {
            int n=area.points().size();
            var outline=new float[n*2];var vertices=new float[n*5];
            float color=switch(area.kind()){
                case GREEN -> Color.WHITE_FLOAT_BITS;
                case PAVING -> Color.toFloatBits(.87f,.88f,.87f,1);
                case YARD -> Color.toFloatBits(.79f,.80f,.82f,1);
                case EARTH -> Color.toFloatBits(.91f,.80f,.65f,1);
                case DIRT_TRACK -> Color.toFloatBits(.99f,.89f,.72f,1);
                case SIDEWALK -> Color.toFloatBits(.91f,.91f,.85f,1);
                case STREET -> Color.WHITE_FLOAT_BITS;
                case COURT -> Color.toFloatBits(.61f,.28f,.22f,1);
                case TRACK_MARKING -> Color.toFloatBits(.91f,.90f,.85f,1);
                case ROAD_MARKING -> Color.toFloatBits(.88f,.88f,.83f,1);
            };
            Aabb bounds=null;
            for(int i=0;i<n;i++){
                var p=area.points().get(i);float x=p.x(),y=p.y();
                outline[i*2]=x;outline[i*2+1]=y;
                int at=i*5;vertices[at]=x;vertices[at+1]=y;vertices[at+2]=color;
                vertices[at+3]=x/512;vertices[at+4]=-y/512;
                var point=new Aabb(x,y,x,y);bounds=bounds==null?point:bounds.union(point);
            }
            result.add(new Parcel(area.kind(),new TrackMesh(vertices,triangulator.computeTriangles(outline).toArray()),bounds));
        }
        parcels=result.stream().filter(p->p.kind()!=CircuitLandscape.CoverKind.TRACK_MARKING).toList();
        markings=result.stream().filter(p->p.kind()==CircuitLandscape.CoverKind.TRACK_MARKING).toList();
        green=parcels.stream().noneMatch(p->p.kind()==CircuitLandscape.CoverKind.GREEN)?null:loadGreen();
    }
    private static Texture loadGreen(){
        var texture=new Texture(Gdx.files.internal(TerrainMaterial.RALLY_FINE.grassPath()),true);
        try{
            texture.setWrap(Texture.TextureWrap.Repeat,Texture.TextureWrap.Repeat);
            texture.setFilter(Texture.TextureFilter.MipMapLinearLinear,Texture.TextureFilter.Linear);
            return texture;
        }catch(RuntimeException|Error failure){texture.dispose();throw failure;}
    }
    void render(PolygonSpriteBatch batch,TerrainTextures textures,Texture solidPixel,OrthographicCamera camera,float extent){
        float x=camera.position.x,y=camera.position.y;
        for(var parcel:parcels){
            var b=parcel.bounds();
            if(b.maxX()<x-extent||b.minX()>x+extent||b.maxY()<y-extent||b.minY()>y+extent)continue;
            var texture=switch(parcel.kind()){
                case GREEN -> green;
                case PAVING,EARTH,DIRT_TRACK,SIDEWALK -> textures.sand();
                case STREET -> textures.asphalt();
                case ROAD_MARKING, COURT, TRACK_MARKING -> solidPixel;
                case YARD -> textures.grass();
            };
            var mesh=parcel.mesh();
            batch.draw(texture,mesh.rawVertices(),0,mesh.rawVertices().length,mesh.rawTriangles(),0,mesh.rawTriangles().length);
        }
    }
    /** Painted street lines on the race surface: same cached solid batch after asphalt wear. */
    void renderMarkings(PolygonSpriteBatch batch,Texture pixel,OrthographicCamera camera,float extent){
        float x=camera.position.x,y=camera.position.y;
        for(var parcel:markings){
            var b=parcel.bounds();
            if(b.maxX()<x-extent||b.minX()>x+extent||b.maxY()<y-extent||b.minY()>y+extent)continue;
            var mesh=parcel.mesh();
            batch.draw(pixel,mesh.rawVertices(),0,mesh.rawVertices().length,mesh.rawTriangles(),0,mesh.rawTriangles().length);
        }
    }
    @Override public void dispose(){if(green!=null)green.dispose();}
}
