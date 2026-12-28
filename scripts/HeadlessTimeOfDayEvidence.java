package com.badlogic.gdx.backends.lwjgl3;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.DuelSetup;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.application.race.SimpleRaceSetup;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.screen.DuelSetupScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.SimpleRaceSetupScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Real menu captures at both time values, with the time row selected and unselected. */
public final class HeadlessTimeOfDayEvidence extends HeadlessSimpleRaceEvidence {
  public static void main(String[] args) throws Exception {
    output=args.length>0?args[0]:"/tmp/ove218-icons";
    Files.createDirectories(Path.of(output));width=800;height=600;
    var egl=initializeGraphics();
    try {
      var catalog=CarCatalog.production();
      var def=TrackDefinition.FIRST_CIRCUIT;
      var race=new SimpleRaceSetup(catalog.cars(),CarCatalog.ASTRA_ID,
          List.of(new PlayableCircuit(CircuitCatalog.monza(),def)),RaceRivalCatalog.production());
      var duel=new DuelSetup(catalog.cars(),CarCatalog.ASTRA_ID,com.davidpe.overdriverally.application.race.RaceRivalCatalog.production(),
          List.of(new DuelSetup.CircuitChoice(CircuitCatalog.monza(),def)));
      for(int night=0;night<2;night++){
        race.move(SimpleRaceSetup.Row.TIME_OF_DAY.ordinal());
        duel.move(DuelSetup.Row.TIME_OF_DAY.ordinal());
        if(night==1){race.change(1);duel.change(1);}
        String time=race.selection().timeOfDay().name();
        if(!time.equals(duel.selection().timeOfDay().name()))throw new AssertionError("Time differs");
        captureScreen(new SimpleRaceSetupScreen(input(),r->{},race),"race-"+time+"-selected");
        captureScreen(new DuelSetupScreen(input(),r->{},duel),"duel-"+time+"-selected");
        race.move(-SimpleRaceSetup.Row.TIME_OF_DAY.ordinal());
        duel.move(-DuelSetup.Row.TIME_OF_DAY.ordinal());
        captureScreen(new SimpleRaceSetupScreen(input(),r->{},race),"race-"+time+"-idle");
        captureScreen(new DuelSetupScreen(input(),r->{},duel),"duel-"+time+"-idle");
      }
    } finally {closeGraphics(egl);}
  }
}
