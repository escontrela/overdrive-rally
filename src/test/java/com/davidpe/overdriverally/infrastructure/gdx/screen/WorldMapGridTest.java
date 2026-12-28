package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.application.race.RaceRivalCatalog;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import org.junit.jupiter.api.Test;

class WorldMapGridTest {
  @Test void geometricProjectionUsesLongitudeEastAndLatitudeNorth() {
    var local=RaceDriver.local(CarCatalog.astra()).profile().origin().orElseThrow();
    var mexico=RaceRivalCatalog.production().get(2).profile().origin().orElseThrow();
    var chile=RaceRivalCatalog.production().getLast().profile().origin().orElseThrow();
    var b=WorldMapGrid.WORLD;
    assertTrue(b.contains(local));assertTrue(b.contains(mexico));assertTrue(b.contains(chile));
    var madrid=WorldMapGrid.project(local,b,0,0,360,145);
    var mexicoCity=WorldMapGrid.project(mexico,b,0,0,360,145);
    var santiago=WorldMapGrid.project(chile,b,0,0,360,145);
    assertTrue(madrid.x()>mexicoCity.x());
    assertTrue(madrid.y()>mexicoCity.y());
    assertTrue(mexicoCity.y()>santiago.y());
    assertTrue(WorldMapGrid.EUROPE.contains(local));
    assertFalse(WorldMapGrid.EUROPE.contains(mexico));
    assertFalse(WorldMapGrid.EUROPE.contains(chile));
    for(var circuit:PlayableCircuit.production())
      assertTrue(WorldMapGrid.EUROPE.contains(circuit.descriptor().venue().orElseThrow().location()));
  }
  @Test void silhouetteIsSparseAndDeterministic() {
    var cells=WorldMapGrid.landCells(WorldMapGrid.WORLD,90,36);
    assertTrue(cells.size()>500);
    assertTrue(cells.size()<2100);
    assertEquals(cells,WorldMapGrid.landCells(WorldMapGrid.WORLD,90,36));
  }
}
