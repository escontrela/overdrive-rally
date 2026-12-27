package com.davidpe.overdriverally.infrastructure.gdx;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarSelectionStore;
import com.davidpe.overdriverally.application.race.PracticeGhost;
import com.davidpe.overdriverally.application.race.PracticeSetup;
import com.davidpe.overdriverally.domain.track.SpaCircuit;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ScreenFactoryPracticeSetupTest {
    @TempDir Path repository;
    private static class Store implements CarSelectionStore {
        String id=CarCatalog.ASTRA_ID;
        int writes;
        public Optional<String> loadSelectedCarId(){return Optional.of(id);}
        public void saveSelectedCarId(String value){id=value;writes++;}
    }
    private ScreenFactory factory(Store store) {
        var input=new GameInput(new GameInput.KeyState(){
            public boolean pressed(int k){return false;}
            public boolean justPressed(int k){return false;}
        });
        return new ScreenFactory(input,r->{},new CameraDistanceState(),
            new LocalTrainingHallOfFameRepository(repository),store);
    }

    @Test void selectingSpaAndPorscheUsesSameFrozenChoiceForFuelGhostAndRecords() {
        var store=new Store();
        var factory=factory(store);
        var setup=factory.newPracticeSetup();
        assertEquals(TrackDefinition.FIRST_CIRCUIT_ID,setup.selection().circuit().definition().id());
        setup.change(1);
        assertEquals(CarCatalog.PORSCHE_ID,setup.selection().player().id());
        setup.move(1);setup.change(1);
        assertEquals(SpaCircuit.ID,setup.selection().circuit().definition().id());
        setup.move(1);
        assertEquals(PracticeSetup.Row.START,setup.row());
        var session=factory.createPracticeSession();
        assertEquals(SpaCircuit.ID,session.definition().id());
        assertFalse(session.isRace());assertFalse(session.isDuel());
        factory.prepareTrainingFuel(session);
        var porsche=factory.carCatalog().find(CarCatalog.PORSCHE_ID).orElseThrow();
        assertEquals(porsche.fuelSpec(),session.playerFuel().spec());
        List<String> key=new ArrayList<>();
        factory.preparePracticeGhost(session,new PracticeGhost.Store(){
            public PracticeGhost.Lap load(String trackId,String carId){key.add(trackId);key.add(carId);return null;}
            public void save(String trackId,String carId,PracticeGhost.Lap lap){fail("No ghost save on entry");}
        });
        assertEquals(List.of(SpaCircuit.ID,CarCatalog.PORSCHE_ID),key);
        assertEquals(CarCatalog.ASTRA_ID,store.id);assertEquals(0,store.writes);
        assertEquals(CarCatalog.ASTRA_ID,factory.selectedCar().id());

        // Record capture follows the frozen entry, never the active garage car or the Monza file.
        session.lapTimer().crossStartFinish();session.lapTimer().advance(101.234);session.lapTimer().crossStartFinish();
        assertTrue(factory.captureTrainingResult(session));
        var pending=factory.hallOfFameQuery().pending().orElseThrow();
        assertEquals(SpaCircuit.ID,pending.circuit().trackId());assertEquals(CarCatalog.PORSCHE_ID,pending.record().carId());
        assertTrue(factory.hallOfFameQuery().confirmPending("SPA"));
        factory.hallOfFameQuery().select("monza");
        assertTrue(factory.hallOfFameQuery().ranking().isEmpty());
        factory.hallOfFameQuery().select("spa");
        assertEquals(CarCatalog.PORSCHE_ID,factory.hallOfFameQuery().ranking().entries().getFirst().carId());
    }

    @Test void cancelledOrReopenedPracticeStartsWithGarageDefaultAndMonza() {
        var store=new Store();var factory=factory(store);
        var setup=factory.newPracticeSetup();setup.change(-1);setup.move(1);setup.change(1);
        factory.cancelPracticeSetup();
        assertEquals(TrackDefinition.FIRST_CIRCUIT_ID,factory.createPracticeSession().definition().id());
        var reopened=factory.newPracticeSetup();
        assertEquals(CarCatalog.ASTRA_ID,reopened.selection().player().id());
        assertEquals(TrackDefinition.FIRST_CIRCUIT_ID,reopened.selection().circuit().definition().id());
        assertEquals(0,store.writes);
    }
}
