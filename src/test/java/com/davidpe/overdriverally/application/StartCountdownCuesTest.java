package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.StartCountdownCues;
import com.davidpe.overdriverally.application.race.StartCountdownCues.Cue;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import com.davidpe.overdriverally.domain.race.StartLightSignal.Aspect;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StartCountdownCuesTest {
  @Test void allCompetitiveStartsSoundExactlyThreeTimesAndGoOnGreenAtEveryFrameRate() {
    for (int fps : new int[]{30, 60, 120}) {
      var duel = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
      duel.configureDuel(3);
      verify(duel, fps);
      for (var phase : RaceScore.Phase.values()) {
        var session = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
        var drivers = List.of(new RaceDriver("player", "Player", CarCatalog.astra()),
            new RaceDriver("rival", "Rival", CarCatalog.trainingRival()));
        session.configureRace(phase, drivers, List.of("player", "rival"), 3, TimeOfDay.DAY, true);
        verify(session, fps);
      }
    }
  }

  private static void verify(TrackSession session, int fps) {
    var cues = new StartCountdownCues();
    var emitted = new ArrayList<Cue>();
    var seconds = new ArrayList<Double>();
    var observedAspects = new ArrayList<Aspect>();
    var observedLights = new ArrayList<StartLightSignal>();
    var previousSignal=session.startLightSignal();
    Aspect previous=previousSignal.aspect();
    assertEquals(Aspect.RED, previous);
    assertEquals(3,previousSignal.litCount());
    assertEquals(Cue.NONE, cues.observe(session.competitiveCountdownNumber(), previous));
    var spawn=session.astra().snapshot();
    for (int frame = 1; frame <= 4 * fps; frame++) {
      // Hold the real accelerator across the countdown: no launch before the green.
      session.step(new DrivingActions(1,0,0,false,true), 1.0 / fps);
      var signal=session.startLightSignal();
      var aspect = signal.aspect();
      int number = session.competitiveCountdownNumber();
      var cue = cues.observe(number, aspect);
      boolean firstGreen = previous == Aspect.AMBER && aspect == Aspect.GREEN;
      assertEquals(firstGreen, cue == Cue.GO, "GO must occur in the very frame lights turn green");
      if (aspect != Aspect.GREEN) {
        assertEquals(spawn.x(),session.astra().x(),0);
        assertEquals(spawn.y(),session.astra().y(),0);
        assertEquals(0,session.astra().speed(),0);
        assertFalse(session.lapTimer().running(),"lap timing is held throughout red and amber");
      }
      if(!signal.equals(previousSignal)) {
        observedLights.add(signal);
        assertNotEquals(Cue.NONE,cue,"each lamp transition is accompanied by a cue");
      }
      if (cue != Cue.NONE) {
        emitted.add(cue);
        seconds.add(frame / (double)fps);
        observedAspects.add(aspect);
        assertEquals(StartLightSignal.LAMP_COUNT,signal.litCount());
        assertEquals(Cue.NONE, cues.observe(number, aspect), "same simulation state cannot replay a cue");
      }
      previous = aspect;
      previousSignal=signal;
    }
    assertEquals(List.of(Cue.WARNING, Cue.WARNING, Cue.GO), emitted);
    assertEquals(List.of(Aspect.RED,Aspect.AMBER,Aspect.GREEN),observedAspects);
    assertEquals(List.of(new StartLightSignal(Aspect.RED,5),new StartLightSignal(Aspect.AMBER,5),
        new StartLightSignal(Aspect.GREEN,5)),observedLights);
    for (int i = 0; i < 3; i++) assertEquals(i + 1, seconds.get(i), 1.0 / fps + 1e-8);
  }

  @Test void noTrainingCueAndNoReplayAfterGreen() {
    var cues = new StartCountdownCues();
    assertEquals(Cue.NONE, cues.observe(0, Aspect.AMBER));
    assertEquals(Cue.NONE, cues.observe(0, Aspect.DARK));
    assertEquals(Cue.WARNING, cues.observe(2, Aspect.RED));
    assertEquals(Cue.NONE, cues.observe(1, Aspect.RED), "wrong visual stage cannot trigger its cue");
    assertEquals(Cue.WARNING, cues.observe(1, Aspect.AMBER));
    assertEquals(Cue.NONE, cues.observe(0, Aspect.RED));
    assertEquals(Cue.GO, cues.observe(0, Aspect.GREEN));
    assertEquals(Cue.NONE, cues.observe(0, Aspect.GREEN));
    assertEquals(Cue.NONE, cues.observe(3, Aspect.RED));
    assertEquals(Cue.WARNING, cues.observe(2, Aspect.RED), "new start rearms cues");
    assertEquals(Cue.WARNING, cues.observe(1, Aspect.AMBER));
    assertEquals(Cue.GO, cues.observe(0, Aspect.GREEN));
  }

  @Test void pauseDuringAmberDoesNotAdvanceTheClockOrReplayItsWarning() {
    var session=new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    session.configureDuel(3);
    var cues=new StartCountdownCues();
    assertEquals(Cue.NONE,cues.observe(session.competitiveCountdownNumber(),session.startLightSignal().aspect()));
    for(int tick=0;tick<120;tick++)session.step(DrivingActions.neutral(),1d/120);
    assertEquals(Cue.WARNING,cues.observe(session.competitiveCountdownNumber(),session.startLightSignal().aspect()));
    for(int tick=0;tick<120;tick++)session.step(DrivingActions.neutral(),1d/120);
    assertEquals(Aspect.AMBER,session.startLightSignal().aspect());
    assertEquals(Cue.WARNING,cues.observe(session.competitiveCountdownNumber(),session.startLightSignal().aspect()));
    session.pause();
    for(int j=0;j<20;j++){
      assertEquals(Aspect.AMBER,session.startLightSignal().aspect());
      assertEquals(Cue.NONE,cues.observe(session.competitiveCountdownNumber(),session.startLightSignal().aspect()));
    }
    for(int tick=0;tick<120;tick++)session.step(DrivingActions.neutral(),1d/120);
    assertEquals(Cue.GO,cues.observe(session.competitiveCountdownNumber(),session.startLightSignal().aspect()));
    session.reset();
    assertEquals(Aspect.RED,session.startLightSignal().aspect());
    assertEquals(3,session.startLightSignal().litCount());
    assertEquals(Cue.NONE,cues.observe(session.competitiveCountdownNumber(),session.startLightSignal().aspect()));
  }
}
