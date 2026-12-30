package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.TrackObstacle;
import java.util.ArrayList;
import java.util.List;

/** Closed fictional race on the real Arteixo street route. North-up local metres are converted to
 * the shared HUD world scale; the spline rounds road junctions for gameplay. No special physics. */
public final class ArteixoCircuit {
    public static final String ID="arteixo-urban-v1";
    public static final int MAPPED_ROUTE_METRES=2359;
    private static final float S=TrackDistanceScale.WORLD_UNITS_PER_METRE;
    private static final float DESIGN=S/(6f*PracticeTrack.ROUTE_SCALE);
    static TrackPoint point(float east,float south){return new TrackPoint(east*S,-south*S);}
    private static float u(float east){return 500+east*DESIGN;}
    private static float v(float south){return 300+south*DESIGN;}
    private static float[] points(){
        float[] p=ArteixoGeography.ROUTE.clone();
        for(int i=0;i<p.length;i+=2){p[i]=u(p[i]);p[i+1]=v(p[i+1]);}return p;
    }
    private static PracticeTrack.CheckpointAnchor gate(String id,int i){
        float[] p=ArteixoGeography.ROUTE;return new PracticeTrack.CheckpointAnchor(id,u(p[2*i]),v(p[2*i+1]));
    }
    // Finish next to the football-field parking (east/right of the northbound race lane).
    static final PracticeTrack TRACK=new PracticeTrack(points(),PracticeTrack.WIDTH,u(-126),v(-16),
            List.of(gate("ARTEIXO-NORTH",36),gate("ARTEIXO-DEPUTACION",53),gate("ARTEIXO-PONTE",69),
                gate("ARTEIXO-S1",85),gate("ARTEIXO-PONTE-SOUTH",107),gate("ARTEIXO-FISTERRA",128),
                gate("ARTEIXO-S2",148),gate("ARTEIXO-CAION",160),gate("ARTEIXO-ARSENIO",180),gate("ARTEIXO-FIELD",5)),
            "ARTEIXO-S1","ARTEIXO-S2");
    private ArteixoCircuit(){}
    public static TrackDefinition create(){
        var track=TRACK;float length=track.centerlineLength();
        var finish=FinishLine.acrossTrack(track,0);
        float at=length-TrackDefinition.SPAWN_BEHIND_FINISH;
        var spawn=new Spawn(track.pointAt(at),TrackDefinition.headingDegrees(track.tangentAt(at)));
        // A short parallel pit lane in the actual parking strip, not the football pitch.
        var pit=PracticeTrackPitLane.create(track,new PitLaneConfig(30,-300,100,195,192,85,245,6,-160,132,18,150,80),
            new PracticeTrackPitLane.Anchors(length-1550,length-1000,950,1500,length-760));
        var reserved=new ProgressInterval(length-1575,1525,length);
        var tuning=new RunoffConfig(25,28,22,32,12,120,14,.06f,240,2.1f,7,65,20,14,30,450,12);
        var runoff=PitPerimeterBarrier.enclose(StreetRailGapClosure.close(
            RunoffPlanner.plan(track,List.of(),List.of(),List.of(),reserved,tuning,true),pit),pit);
        var obstacles=new ArrayList<TrackObstacle>(runoff.barrier().obstacles());
        obstacles.addAll(pit.buildings());obstacles.addAll(pit.separationBlocks());
        var scenery=ArteixoScenery.configuration(track,finish,runoff,pit,obstacles);
        return new TrackDefinition(ID,track,spawn,finish,List.of(),obstacles,List.of(),runoff,pit,
            scenery,new CircuitLighting.Profile(255,230,245,150,true));
    }
}
