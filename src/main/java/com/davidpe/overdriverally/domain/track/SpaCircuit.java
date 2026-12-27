package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;
import com.davidpe.overdriverally.domain.collision.TrackObstacle;

/** Original, deliberately compressed top-down adaptation of Spa-Francorchamps.
 *  Polygon and checkpoint anchors are authored in a separate circuit-local frame. */
public final class SpaCircuit {
    public static final String ID = "spa-francorchamps-v1";
    private static final float SCALE = 1.15f;
    private static float u(float x) { return 500 + (x-620)*SCALE; }
    private static float v(float y) { return 300 + (y-900)*SCALE; }
    private static float[] points(float... raw) {
        float[] out=raw.clone();
        for(int i=0;i<out.length;i+=2){out[i]=u(raw[i]);out[i+1]=v(raw[i+1]);}
        return out;
    }
    private static PracticeTrack.CheckpointAnchor gate(String id,float x,float y) {
        return new PracticeTrack.CheckpointAnchor(id,u(x),v(y));
    }
    // Main straight and La Source; the route then descends towards Raidillon and the
    // long Kemmel straight, before the technical infield and the fast return to the chicane.
    static final PracticeTrack TRACK = new PracticeTrack(points(
        497,535, 477,500, 457,465, 437,430, 417,395, 407,375, 409,352, 427,338, 449,341, 470,359,
        500,389, 562,449, 611,510, 670,580,
        692,608, 716,613, 732,640, 738,690, 745,723,
        785,780, 837,910, 886,1070, 929,1200,
        925,1217, 889,1229, 901,1261, 922,1300,
        900,1325, 849,1358, 795,1399, 770,1410,
        748,1396, 750,1372, 781,1348, 819,1320,
        807,1274, 791,1191, 774,1102, 761,1062,
        737,1046, 681,1044, 648,1057, 633,1090,
        612,1138, 590,1202, 560,1260, 537,1272,
        500,1251, 477,1243, 452,1260, 427,1300,
        410,1345, 383,1363, 347,1349, 309,1315,
        294,1288, 313,1244, 347,1198, 391,1148,
        448,1110, 502,1084, 540,1054, 568,1000, 595,930,
        600,894, 581,848, 562,795, 543,735, 530,696, 500,669, 490,645,
        502,625, 527,622, 543,616, 537,605, 517,570
    ), PracticeTrack.WIDTH, u(477),v(500), List.of(
        gate("SPA-LA-SOURCE",470,359),gate("SPA-EAU-ROUGE",688,599),
        gate("SPA-RAIDILLON",740,708),gate("SPA-SECTOR-ONE",838,915),
        gate("SPA-LES-COMBES",902,1255),gate("SPA-BRUXELLES",756,1397),
        gate("SPA-POUHON",669,1052),gate("SPA-FAGNES",532,1268),
        gate("SPA-SECTOR-TWO",410,1340),gate("SPA-STAVELOT",322,1240),
        gate("SPA-BLANCHIMONT",593,933),gate("SPA-CHICANE",527,622)
    ), "SPA-SECTOR-ONE","SPA-SECTOR-TWO");

    private SpaCircuit() {}
    public static TrackDefinition create() {
        var track=TRACK;
        float length=track.centerlineLength();
        var finish=FinishLine.acrossTrack(track,0);
        float spawnAt=length-TrackDefinition.SPAWN_BEHIND_FINISH;
        var spawn=new Spawn(track.pointAt(spawnAt),TrackDefinition.headingDegrees(track.tangentAt(spawnAt)));
        var braking=List.of(new BrakingZone("La Source",track.progressAt(worldX(417),worldY(395)),TurnDirection.RIGHT,null,BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("Les Combes",track.progressAt(worldX(929),worldY(1200)),TurnDirection.RIGHT,null,BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("Bruxelles",track.progressAt(worldX(770),worldY(1410)),TurnDirection.RIGHT,null,BrakingZone.DEFAULT_DISTANCES_METRES),
            new BrakingZone("Chicane",track.progressAt(worldX(530),worldY(696)),TurnDirection.RIGHT,null,BrakingZone.DEFAULT_DISTANCES_METRES));
        var panels=BrakingPanelPlanner.plan(track,braking).panels();
        var stands=List.<Grandstand>of(
            stand(track,"SPA-MAIN-1",length-1400,440,860),
            stand(track,"SPA-MAIN-2",length-350,440,860),
            stand(track,"SPA-MAIN-3",700,440,860),
            stand(track,"SPA-KEMMEL",length*.29f,540,750),
            stand(track,"SPA-RETURN",length*.84f,540,750));
        var runoff=RunoffPlanner.plan(track,stands,List.of(),panels,new ProgressInterval(length-2900,2340,length),new RunoffConfig(40,95,75,225,45,200,14,.30f,300,5,7,80,30,14,45,600,120));
        var pit=PracticeTrackPitLane.create(track,new PitLaneConfig(40,-330,115,245,270,170,330,6,-165,150,24,170,80),
            new PracticeTrackPitLane.Anchors(length-1900,length-1250,950,1650,length-1180));
        List<TrackObstacle> obstacles=new ArrayList<>(stands);
        obstacles.addAll(runoff.barrier().obstacles());obstacles.addAll(pit.buildings());obstacles.addAll(pit.separationBlocks());
        return new TrackDefinition(ID,track,spawn,finish,braking,obstacles,List.of(),runoff,pit,
            SpaScenery.configuration(),new CircuitLighting.Profile(270,250,245,165,true));
    }
    private static Grandstand stand(PracticeTrack t,String id,float progress,float lateral,float length) {
        var c=t.pointAt(progress);var f=t.tangentAt(progress);
        return new StraightGrandstand(id,PracticeTrackGrandstands.MATERIAL,progress,lateral,
            c.x()-f.y()*lateral,c.y()+f.x()*lateral,TrackDefinition.headingDegrees(f),
            length,150,8,2,lateral-t.halfWidth()-75-TrackSurface.KERB_WIDTH);
    }
    static TrackPoint point(float x,float y) { return new TrackPoint(worldX(x),worldY(y)); }
    private static float worldX(float x) {return 6f*2.6f*(u(x)-500f);}
    private static float worldY(float y) {return 6f*2.6f*(300f-v(y));}
}
