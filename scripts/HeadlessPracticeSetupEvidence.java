package com.badlogic.gdx.backends.lwjgl3;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarSelectionStore;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.screen.PracticeSetupScreen;
import com.davidpe.overdriverally.infrastructure.persistence.LocalTrainingHallOfFameRepository;
import java.nio.file.Files;
import java.util.Optional;

/** Real practice menu, selected car/circuit session, and per-circuit Hall of Fame captures. */
public final class HeadlessPracticeSetupEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args) throws Exception {
        output=args[0];new java.io.File(output).mkdirs();
        var egl=initializeGraphics();
        try {
            var input=input();
            var factory=new ScreenFactory(input,r->{},new CameraDistanceState(),
                new LocalTrainingHallOfFameRepository(Files.createTempDirectory("practice-evidence-")),
                new CarSelectionStore(){
                    public Optional<String> loadSelectedCarId(){return Optional.of(CarCatalog.ASTRA_ID);}
                    public void saveSelectedCarId(String value){throw new AssertionError("Practice must not save Garage selection");}
                });
            for(var size:new int[][]{{800,600},{1280,720}}) {
                width=size[0];height=size[1];
                var setup=factory.newPracticeSetup();
                captureScreen(new PracticeSetupScreen(input,r->{},setup),"practice-monza");
                setup.change(1);setup.move(1);setup.change(1);
                captureScreen(new PracticeSetupScreen(input,r->{},setup),"practice-spa-porsche");
            }
            var session=factory.createPracticeSession();
            if(!session.definition().id().equals("spa-francorchamps-v1"))throw new AssertionError("Selection lost");
            captureScreen(factory.createTrackScreen(session),"practice-spa-driving");
            factory.hallOfFameQuery().select("spa");
            captureScreen(factory.createHallOfFameScreen(),"practice-spa-records");
        }finally {closeGraphics(egl);}
    }
}
