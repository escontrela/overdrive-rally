package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.StartLightSignal;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StartSignalVisibilityTest {
  @Test void rearGridNeedsRepeatWithCloseCameraButPoleAndWideViewDoNot() {
    var definition = TrackDefinition.FIRST_CIRCUIT;
    var grid = definition.startGrid().orElseThrow();
    var renderer = new StartGridRenderer(definition.startGrid());
    for (var slot : grid.slots()) {
      var p = slot.frame().centre();
      assertEquals(slot.position() <= 4, renderer.signalFullyVisible(p.x(), p.y(),400,300));
      assertTrue(renderer.signalFullyVisible(p.x(),p.y(),600,450));
    }
  }

  @Test void repeatIsCompetitiveAndTemporaryAndUsesTheAuthoritativeGreen() {
    var drivers = new ArrayList<RaceDriver>();
    drivers.add(new RaceDriver("player","Player",CarCatalog.astra()));
    drivers.addAll(RaceRivalCatalog.production());
    var order = new ArrayList<>(drivers.stream().map(RaceDriver::id).toList());
    order.remove("player"); order.add("player");
    var session = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    session.configureRace(RaceScore.Phase.RACE,drivers,order,3,TimeOfDay.NIGHT,true);
    for (int tick=0;tick<360;tick++) {
      session.step(DrivingActions.neutral(),1d/120);
      assertEquals(0,session.competitiveElapsedSeconds(),1e-8);
      assertTrue(StartSignalRenderer.repeatNeeded(true,false,session.competitiveElapsedSeconds()));
    }
    assertEquals(StartLightSignal.Aspect.GREEN,session.startLightSignal().aspect());
    assertFalse(StartSignalRenderer.repeatNeeded(true,true,session.competitiveElapsedSeconds()));
    assertFalse(StartSignalRenderer.repeatNeeded(false,false,session.competitiveElapsedSeconds()));
    for (int tick=0;tick<120;tick++)session.step(DrivingActions.neutral(),1d/120);
    assertFalse(StartSignalRenderer.repeatNeeded(true,false,session.competitiveElapsedSeconds()));
  }
}
