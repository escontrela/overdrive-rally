package com.davidpe.overdriverally.application;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.StartCountdownCues;
import com.davidpe.overdriverally.application.race.StartCountdownCues.Cue;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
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
    Aspect previous = session.startLightSignal().aspect();
    assertEquals(Aspect.RED, previous);
    assertEquals(Cue.NONE, cues.observe(session.competitiveCountdownNumber(), previous));
    for (int frame = 1; frame <= 4 * fps; frame++) {
      session.step(DrivingActions.neutral(), 1.0 / fps);
      var aspect = session.startLightSignal().aspect();
      int number = session.competitiveCountdownNumber();
      var cue = cues.observe(number, aspect);
      boolean firstGreen = previous == Aspect.RED && aspect == Aspect.GREEN;
      assertEquals(firstGreen, cue == Cue.GO, "GO must occur in the very frame lights turn green");
      if (cue != Cue.NONE) {
        emitted.add(cue);
        seconds.add(frame / (double)fps);
        assertEquals(cue == Cue.GO ? Aspect.GREEN : Aspect.RED, aspect);
        assertEquals(Cue.NONE, cues.observe(number, aspect), "same simulation state cannot replay a cue");
      }
      previous = aspect;
    }
    assertEquals(List.of(Cue.WARNING, Cue.WARNING, Cue.GO), emitted);
    for (int i = 0; i < 3; i++) assertEquals(i + 1, seconds.get(i), 1.0 / fps + 1e-8);
  }

  @Test void noTrainingCueAndNoReplayAfterGreen() {
    var cues = new StartCountdownCues();
    assertEquals(Cue.NONE, cues.observe(0, Aspect.AMBER));
    assertEquals(Cue.NONE, cues.observe(0, Aspect.DARK));
    assertEquals(Cue.WARNING, cues.observe(2, Aspect.RED));
    assertEquals(Cue.WARNING, cues.observe(1, Aspect.RED));
    assertEquals(Cue.NONE, cues.observe(0, Aspect.RED));
    assertEquals(Cue.GO, cues.observe(0, Aspect.GREEN));
    assertEquals(Cue.NONE, cues.observe(0, Aspect.GREEN));
  }
}
