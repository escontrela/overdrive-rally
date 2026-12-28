package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.geography.Country;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import org.junit.jupiter.api.Test;

class RaceBriefingTest {
  private ScreenFactory factory() {
    return new ScreenFactory(new GameInput(new GameInput.KeyState() {
      public boolean pressed(int key) { return false; }
      public boolean justPressed(int key) { return false; }
    }), request -> {});
  }

  @Test void raceManifestAndIdentityRemainFrozenAcrossTimeAndCarChanges() {
    var factory = factory();
    var setup = factory.newSimpleRaceSetup();
    setup.change(1);
    setup.move(1); setup.change(1); // Spa
    setup.move(1); setup.change(1); // night
    setup.move(1); setup.change(1); // ten laps
    var frozen = factory.prepareRaceBriefing();
    assertEquals(RaceBriefing.Mode.SIMPLE_RACE, frozen.mode());
    assertEquals(6, frozen.drivers().size());
    assertEquals(7004,frozen.circuit().venue().orElseThrow().realLengthMetres());
    assertEquals(Country.BELGIUM, frozen.circuit().venue().orElseThrow().location().country());
    assertEquals(TimeOfDay.NIGHT, frozen.timeOfDay());
    assertEquals(10, frozen.laps());
    assertEquals(CarCatalog.PORSCHE_ID, frozen.drivers().getFirst().car().id());
    assertEquals(Country.SPAIN, frozen.drivers().getFirst().profile().origin().orElseThrow().country());
    assertEquals(RaceDriver.local(CarCatalog.astra()).profile(),frozen.drivers().getFirst().profile());
    assertEquals(RaceRivalCatalog.production(),frozen.drivers().subList(1,6));
    assertThrows(UnsupportedOperationException.class, ()->frozen.drivers().clear());

    // A canceled manifest does not authorize creation and the selector remains exactly as it was.
    factory.cancelRaceBriefing();
    assertThrows(IllegalStateException.class, factory::createQualifyingSession);
    assertEquals(frozen, factory.prepareRaceBriefing());
    setup.move(-3); setup.change(1); // change selector after the manifest has been frozen
    var session=factory.createQualifyingSession();
    assertEquals(frozen.definition().id(), session.definition().id());
    assertEquals(frozen.drivers(),session.raceDrivers());
    assertEquals(frozen.timeOfDay(),session.timeOfDay());
    assertThrows(IllegalStateException.class, factory::createQualifyingSession);
  }

  @Test void everyDuelRivalUsesItsCatalogIdentityInTheSession() {
    var factory = factory();
    var setup=factory.newDuelSetup();
    setup.change(1);
    setup.move(1); // rival
    assertTrue(setup.canChange());
    for (var rival: RaceRivalCatalog.production()) {
      assertSame(rival,setup.selection().rivalDriver());
      var manifest=factory.prepareDuelBriefing();
      assertEquals(RaceBriefing.Mode.DUEL,manifest.mode());
      assertEquals(rival,manifest.drivers().getLast());
      assertEquals(5793,manifest.circuit().venue().orElseThrow().realLengthMetres());
      assertEquals(Country.SPAIN,manifest.drivers().getFirst().profile().origin().orElseThrow().country());
      factory.cancelDuelBriefing();
      assertThrows(IllegalStateException.class,factory::createDuelSession);
      assertEquals(manifest,factory.prepareDuelBriefing());
      var session=factory.createDuelSession();
      assertTrue(session.isDuel());
      assertEquals(manifest.drivers().stream().map(RaceDriver::id).toList(),session.participantIds());
      assertEquals(rival.id(),session.rivalEffectViews().getFirst().id());
      session.reset();
      assertEquals(rival.id(),session.participantIds().getLast());
      assertThrows(IllegalStateException.class,factory::createDuelSession);
      setup.change(1);
    }
    assertSame(RaceRivalCatalog.production().getFirst(),setup.selection().rivalDriver());
    assertTrue(RaceRivalCatalog.production().stream().allMatch(r->r.profile().origin().isPresent()));
  }

  @Test void productionVenuesAndOriginsArePublicFixedReferences() {
    assertEquals(2,PlayableCircuit.production().size());
    assertTrue(PlayableCircuit.production().stream().allMatch(c->c.descriptor().venue().isPresent()));
    assertEquals(5,RaceRivalCatalog.production().stream().map(r->r.profile().origin().orElseThrow().country()).distinct().count());
    assertEquals(RaceRivalCatalog.production(),RaceRivalCatalog.production());
  }
}
