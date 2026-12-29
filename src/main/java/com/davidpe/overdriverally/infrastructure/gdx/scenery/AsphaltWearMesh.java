package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import java.util.ArrayList;
import java.util.List;

/** Subtle, diffuse rubber/polish laid over the asphalt texture. This is purely visual road wear;
 * it follows the actual continuous track ribbon, not a prescribed AI or player racing line. */
final class AsphaltWearMesh {
    private static final float[] RAILS = {-.96f,-.79f,-.52f,0f,.52f,.79f,.96f};
    private static final float[] OPACITY = {0f,.018f,.082f,.112f,.082f,.018f,0f};
    private static final int SEGMENTS_PER_CHUNK=512;
    private static final int STRIDE=TrackMesh.FLOATS_PER_VERTEX;

    private AsphaltWearMesh(){}

    static List<TrackMesh> build(PracticeTrack track, int segments) {
        if(segments<3)throw new IllegalArgumentException("Invalid wear segments");
        var chunks=new ArrayList<TrackMesh>();
        float length=track.centerlineLength();
        for(int start=0;start<segments;start+=SEGMENTS_PER_CHUNK) {
            int steps=Math.min(SEGMENTS_PER_CHUNK,segments-start);
            int rails=RAILS.length;
            float[] vertices=new float[(steps+1)*rails*STRIDE];
            short[] triangles=new short[steps*(rails-1)*6];
            for(int i=0;i<=steps;i++){
                // Wrap the closing sample exactly to the first, shared with the asphalt mesh.
                int index=(start+i)%segments;
                float s=length*index/segments;
                var point=track.pointAt(s);
                var tangent=track.tangentAt(s);
                double phase=2*Math.PI*index/segments;
                float variation=(float)(.83 + .12*Math.sin(13*phase)+.05*Math.cos(39*phase));
                float drift=(float)(.08*Math.sin(7*phase)+.035*Math.sin(23*phase));
                for(int r=0;r<rails;r++){
                    float rail=RAILS[r];
                    float lateral=track.halfWidth()*(rail+drift*(1-Math.abs(rail)));
                    int at=(i*rails+r)*STRIDE;
                    vertices[at]=point.x()-tangent.y()*lateral;
                    vertices[at+1]=point.y()+tangent.x()*lateral;
                    vertices[at+2]=Color.toFloatBits(.032f,.037f,.041f,OPACITY[r]*variation);
                    vertices[at+3]=vertices[at+4]=.5f;
                }
            }
            int at=0;
            for(int i=0;i<steps;i++)for(int r=0;r<rails-1;r++){
                short a=(short)(i*rails+r),b=(short)(a+rails);
                triangles[at++]=a;triangles[at++]=b;triangles[at++]=(short)(a+1);
                triangles[at++]=(short)(a+1);triangles[at++]=b;triangles[at++]=(short)(b+1);
            }
            chunks.add(new TrackMesh(vertices,triangles));
        }
        return List.copyOf(chunks);
    }
}
