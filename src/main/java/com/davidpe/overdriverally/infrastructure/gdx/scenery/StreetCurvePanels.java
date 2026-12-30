package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.track.GuardBarrier;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.ProgressInterval;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackDistanceScale;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.util.ArrayList;
import java.util.List;

/** Visual-only delineation of enclosed street curves. A straight retains the actual metal rail;
 * curved lengths use spaced chevron panels. The continuous collision boundary stays unchanged. */
final class StreetCurvePanels {
    private static final float HALF_WINDOW = TrackDistanceScale.metresToWorldUnits(8f);
    private static final double MIN_TURN_RADIANS = Math.toRadians(5);
    private static final float PANEL_PITCH = TrackDistanceScale.metresToWorldUnits(5.5f);
    private static final float MAX_HALF_LENGTH = TrackDistanceScale.metresToWorldUnits(1.7f);

    private final PracticeTrack track;
    private final ProgressInterval pits;

    private StreetCurvePanels(TrackDefinition circuit) {
        this.track = circuit.track();
        this.pits = circuit.runoff().pitStraightExclusion();
    }

    static StreetCurvePanels forCircuit(TrackDefinition circuit) {
        return RoadEdgePaint.forCircuit(circuit) == RoadEdgePaint.STREET
                ? new StreetCurvePanels(circuit) : null;
    }

    /** Bridge short near-straight stretches within a bend, avoiding isolated metal stubs
     * caused by tiny changes of curvature along the mapped road. */
    boolean[] curvedSegments(GuardBarrier.Run run) {
        List<GuardBarrier.Point> points=run.points();
        boolean[] curved=new boolean[run.segmentCount()];
        for(int i=0;i<curved.length;i++)curved[i]=replaces(points.get(i),points.get(i+1));
        for(int i=0;i<curved.length;i++){
            if(curved[i])continue;
            int first=i;
            float length=distance(points.get(i),points.get(i+1));
            while(i+1<curved.length&&!curved[i+1]){
                i++;
                length+=distance(points.get(i),points.get(i+1));
            }
            if(first>0&&i+1<curved.length&&length<=TrackDistanceScale.metresToWorldUnits(12f)
                    &&!pits.contains(points.get(first).progress())&&!pits.contains(points.get(i+1).progress())){
                java.util.Arrays.fill(curved,first,i+1,true);
            }
        }
        return curved;
    }

    private boolean replaces(GuardBarrier.Point a, GuardBarrier.Point b) {
        float span = b.progress() - a.progress();
        if (span < -track.centerlineLength()/2) span += track.centerlineLength();
        if (span > track.centerlineLength()/2) span -= track.centerlineLength();
        float middle = a.progress() + span/2;
        if (pits.contains(middle)) return false;
        TrackPoint before = track.tangentAt(middle - HALF_WINDOW);
        TrackPoint after = track.tangentAt(middle + HALF_WINDOW);
        double turn = Math.atan2(before.x()*after.y()-before.y()*after.x(),
                before.x()*after.x()+before.y()*after.y());
        return Math.abs(turn) >= MIN_TURN_RADIANS;
    }

    /** Position disjoint signs at even intervals along the actual curved rail polyline, rather
     * than every N samples (which crowds the inside of a tight bend). */
    List<Panel> panels(List<GuardBarrier.Point> points, int firstSegment, int endSegment) {
        float length = 0;
        for (int i=firstSegment; i<endSegment; i++) length += distance(points.get(i), points.get(i+1));
        if (length < 8f) return List.of(); // tiny join between adjacent runs: no overlapping prop
        int count = Math.max(1, Math.round(length/PANEL_PITCH));
        float pitch = length/count;
        float halfLength = Math.min(MAX_HALF_LENGTH, pitch*.32f);
        List<Panel> panels = new ArrayList<>(count);
        int i = firstSegment;
        float traversed = 0;
        for (int sign=0; sign<count; sign++) {
            float target = (sign+.5f)*pitch;
            while (i+1<endSegment && traversed+distance(points.get(i),points.get(i+1))<target) {
                traversed += distance(points.get(i),points.get(i+1));
                i++;
            }
            GuardBarrier.Point a=points.get(i), b=points.get(i+1);
            float d=distance(a,b);
            if (d<.01f) continue;
            float fraction=Math.max(0,Math.min(1,(target-traversed)/d));
            float x=a.x()+(b.x()-a.x())*fraction, y=a.y()+(b.y()-a.y())*fraction;
            float p=a.progress();
            float span=b.progress()-p;
            if(span < -track.centerlineLength()/2)span+=track.centerlineLength();
            if(span > track.centerlineLength()/2)span-=track.centerlineLength();
            TrackPoint tangent=track.tangentAt(p+span*fraction);
            // Follow the physical rail chord, orient arrows in racing direction.
            float tx=(b.x()-a.x())/d,ty=(b.y()-a.y())/d;
            if(tx*tangent.x()+ty*tangent.y()<0){tx=-tx;ty=-ty;}
            panels.add(new Panel(x,y,tx,ty,halfLength));
        }
        return List.copyOf(panels);
    }

    private static float distance(GuardBarrier.Point a, GuardBarrier.Point b) {
        return (float)Math.hypot(b.x()-a.x(),b.y()-a.y());
    }

    record Panel(float x,float y,float towardX,float towardY,float halfLength) {}
}
