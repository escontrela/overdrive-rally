package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

class DuelSetupTest {
  @Test void menusSelectDescriptorsAndPositiveLapTarget() {
    var circuit = new DuelSetup.CircuitChoice(CircuitCatalog.monza(), TrackDefinition.FIRST_CIRCUIT);
    var alternate = new DuelSetup.CircuitChoice(new CircuitDescriptor("alternate","Alternate",TrackDefinition.FIRST_CIRCUIT.id()),TrackDefinition.FIRST_CIRCUIT);
    var setup = new DuelSetup(CarCatalog.production().cars(), CarCatalog.PORSCHE_ID,
        RaceRivalCatalog.production(),List.of(circuit,alternate));
    assertEquals(CarCatalog.porsche(),setup.selection().player());
    setup.change(-1);
    assertEquals(CarCatalog.astra(),setup.selection().player());
    setup.move(1);
    assertEquals(CarCatalog.trainingRival(),setup.selection().rival());
    setup.change(1);
    assertEquals(RaceRivalCatalog.production().get(1),setup.selection().rivalDriver());
    setup.move(1);setup.change(1);
    assertSame(alternate,setup.selection().circuit());
    setup.move(1);
    for(int i=0;i<10;i++)setup.change(-1);
    assertEquals(1,setup.selection().laps());
    for(int i=0;i<200;i++)setup.change(1);
    assertEquals(DuelSetup.MAX_LAPS,setup.selection().laps());
    setup.move(1);
    assertEquals(DuelSetup.Row.TIME_OF_DAY,setup.row());
    assertEquals(TimeOfDay.DAY,setup.selection().timeOfDay());
    setup.change(1);
    assertEquals(TimeOfDay.NIGHT,setup.selection().timeOfDay());
    setup.change(-1);
    assertEquals(TimeOfDay.DAY,setup.selection().timeOfDay());
    setup.change(-1);
    assertEquals(TimeOfDay.NIGHT,setup.selection().timeOfDay());
    setup.move(1);
    assertEquals(DuelSetup.Row.START,setup.row());
    assertThrows(IllegalArgumentException.class,()->new DuelSetup.Selection(CarCatalog.astra(),RaceRivalCatalog.production().getFirst(),circuit,0));
  }
}
