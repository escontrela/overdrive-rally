package com.badlogic.gdx.backends.lwjgl3;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.application.race.StartCountdownCues;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

/** Captures the real competitive starting lights at each audible beat, with a fixed camera.
 * Compile alongside HeadlessSimpleRaceEvidence; needs a software EGL context. */
public final class HeadlessStartSignalEvidence extends HeadlessSimpleRaceEvidence {
  public static void main(String[] args) throws Exception {
    output=args.length>0?args[0]:"/tmp/ove216-start";
    Files.createDirectories(Path.of(output));
    width=1280;height=720;distance=CameraDistance.CERCANA;
    long[] egl=initializeGraphics();
    try {
      var def=TrackDefinition.FIRST_CIRCUIT;
      var drivers=new ArrayList<RaceDriver>();drivers.add(new RaceDriver("player","Player",CarCatalog.astra()));
      drivers.addAll(RaceRivalCatalog.production());
      var session=new TrackSession(def);
      session.configureRace(RaceScore.Phase.RACE,drivers,drivers.stream().map(RaceDriver::id).toList(),
          3,TimeOfDay.DAY,true);
      // Actual gantry, actual grid and authoritative countdown. No animation recreation.
      var centre=def.startGrid().orElseThrow().gantry().centre();
      var cues=new StartCountdownCues();
      captureAt(session,CarCatalog.astra(),"00-preparacion",centre.x(),centre.y());
      for(int tick=1;tick<=360;tick++) {
        session.step(DrivingActions.neutral(),1d/120);
        var signal=session.startLightSignal();
        var cue=cues.observe(session.competitiveCountdownNumber(),signal.aspect());
        if(cue!=StartCountdownCues.Cue.NONE) {
          System.out.printf("START %.3fs %s %d lamps %s%n",tick/120d,signal.aspect(),signal.litCount(),cue);
          captureAt(session,CarCatalog.astra(),String.format("%02d-%s",tick/120,signal.aspect()),
              centre.x(),centre.y());
        }
      }
    } finally { closeGraphics(egl); }
  }
}
