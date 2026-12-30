package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import java.util.ArrayList;
import java.util.List;

/** Real qualifying and three-lap race, using normal pilot inputs and real contact recovery.
 * No GL, position writes, timing injection or changes to race rules. */
public final class ArteixoRaceEvidence {
    public static void main(String[] args) {
        var circuit=PlayableCircuit.simpleRaceProduction().stream()
            .filter(c -> c.descriptor().id().equals("arteixo")).findFirst().orElseThrow().definition();
        var drivers=new ArrayList<RaceDriver>();
        drivers.add(new RaceDriver(RaceDriver.PLAYER_ID,"Player",CarCatalog.astra()));
        drivers.addAll(RaceRivalCatalog.production());
        var qualifying=new TrackSession(circuit);
        qualifying.configureRace(RaceScore.Phase.QUALIFYING,drivers,
            drivers.stream().map(RaceDriver::id).toList(),3,TimeOfDay.DAY,true);
        var pole=drive(qualifying,400);
        print(pole);
        var race=new TrackSession(circuit);
        race.configureRace(RaceScore.Phase.RACE,drivers,pole.standings().stream().map(RaceScore.Standing::id).toList(),
            3,TimeOfDay.NIGHT,true);
        var result=drive(race,750);
        print(result);
        if(pole.standings().stream().anyMatch(s->s.status()!=RaceScore.Status.FINISHED)
            ||result.standings().stream().anyMatch(s->s.status()!=RaceScore.Status.FINISHED))
            throw new IllegalStateException("Some entrants did not finish");
    }
    private static RaceScore.Result drive(TrackSession session,int seconds) {
        var pilot=new TrainingRivalPilot();var recovery=new TrainingRivalRecovery();
        for(int tick=0;tick<seconds*120&&session.raceResult()==null;tick++) {
            var traffic=session.raceRivalViews().stream().map(v->TrainingTrafficDecision.VehicleView.from(v.pose())).toList();
            var pose=session.astra().snapshot();
            var normal=pilot.actions(pose,session.definition().track(),traffic,session.definition().obstacles(),session.playerSlipstream());
            var actions=recovery.actions(pose,normal,1f/120f,traffic,session.definition().obstacles(),List.of());
            session.step(actions,1d/120);
            recovery.observeContact(session.drainImpactCues().stream().flatMap(c->c.sources().stream())
                .anyMatch(src->src.driverId().equals(RaceDriver.PLAYER_ID)));
        }
        if(session.raceResult()==null) throw new IllegalStateException("Phase did not finish: "+session.raceStandings());
        return session.raceResult();
    }
    private static void print(RaceScore.Result result) {
        System.out.println(result.phase()+" "+result.standings().stream()
            .map(r->r.id()+" "+r.status()+" laps="+r.completedLaps()+" best="+r.bestLap()).toList());
    }
}
