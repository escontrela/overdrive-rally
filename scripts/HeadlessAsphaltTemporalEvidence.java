package com.badlogic.gdx.backends.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.FollowCamera;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;

import java.util.Arrays;

/** Actual world rendering with frozen simulation and sub-pixel pan. No HUD or moving vehicle
 * lies in the central ground sample. Run against either revision to compare temporal noise. */
public final class HeadlessAsphaltTemporalEvidence extends HeadlessSimpleRaceEvidence {
    private static final int PATCH=48, FRAMES=12;
    public static void main(String[] args) throws Exception {
        width=800;height=600;
        var egl=initializeGraphics();
        try {
            var car=CarCatalog.production().cars().stream()
                    .filter(c->c.id().equals(CarCatalog.ASTRA_ID)).findFirst().orElseThrow();
            for(var playable:PlayableCircuit.production()){
                for(var zoom:new CameraDistance[]{CameraDistance.CERCANA,CameraDistance.EXTREMA_LEJANA}){
                    var track=playable.definition();
                    var session=new TrackSession(track);
                    var p=track.track().pointAt(track.track().centerlineLength()*.26f);
                    var input=input();
                    var screen=new TrackScreen(input,r->{},new CameraDistanceState(zoom),
                            session,d->{},()->true,d->{},null,null,car);
                    try {
                        screen.show();screen.resize(width,height);
                        var field=TrackScreen.class.getDeclaredField("followCamera");
                        field.setAccessible(true);
                        var follow=(FollowCamera)field.get(screen);
                        follow.reset(p.x(),p.y()); input.poll(); screen.render(0);
                        byte[] initial=patch();
                        // Fixed camera & simulation: static grain must be exactly repeatable.
                        for(int i=0;i<3;i++){
                            follow.reset(p.x(),p.y());screen.render(0);
                            if(!Arrays.equals(initial,patch()))throw new IllegalStateException("Frame flicker at rest");
                        }
                        byte[] previous=initial;
                        double total=0,max=0;
                        for(int f=1;f<=FRAMES;f++){
                            // Near a quarter of a displayed pixel per frame, then diagonal movement.
                            follow.reset(p.x()+f*.31f*zoom.zoomFactor(),p.y()+f*.19f*zoom.zoomFactor());
                            screen.render(0);
                            byte[] next=patch();
                            double mad=meanRgbAbs(previous,next);
                            total+=mad;max=Math.max(max,mad);
                            previous=next;
                            if(Gdx.gl.glGetError()!=0)throw new IllegalStateException("GL error");
                        }
                        if(Arrays.equals(initial,previous))throw new IllegalStateException("Pan did not move the asphalt");
                        System.out.printf("%s %s STATIC=identical PAN_MAD=%.3f PEAK=%.3f%n",
                                playable.descriptor().id(),zoom,total/FRAMES,max);
                    } finally {screen.dispose();}
                }
            }
        }finally{closeGraphics(egl);}
    }

    private static byte[] patch(){
        return ScreenUtils.getFrameBufferPixels((width-PATCH)/2,(height-PATCH)/2,PATCH,PATCH,false);
    }

    private static double meanRgbAbs(byte[] a,byte[] b){
        long sum=0;
        for(int i=0;i<a.length;i+=4)for(int c=0;c<3;c++)
            sum+=Math.abs((a[i+c]&255)-(b[i+c]&255));
        return sum/(double)(PATCH*PATCH*3);
    }
}
