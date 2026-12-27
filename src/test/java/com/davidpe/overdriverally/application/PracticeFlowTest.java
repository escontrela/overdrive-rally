package com.davidpe.overdriverally.application;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.ScreenAdapter;
import com.davidpe.overdriverally.application.race.PracticeSetup;
import com.davidpe.overdriverally.domain.track.SpaCircuit;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PracticeFlowTest {
    @Test void openingSelectorDoesNotStartSimulationAndConfirmUsesSelectedCircuit() {
        Graphics original=Gdx.graphics;
        Gdx.graphics=(Graphics)Proxy.newProxyInstance(Graphics.class.getClassLoader(),new Class<?>[]{Graphics.class},
            (proxy,method,args)->method.getReturnType()==boolean.class?false:method.getReturnType()==int.class?0:null);
        try {
            var input=new GameInput(new GameInput.KeyState() {
                public boolean pressed(int k){return false;}
                public boolean justPressed(int k){return false;}
            });
            var factory=new Factory(input);
            var game=new OverdriveRallyGame(input,factory);
            game.create();
            step(game,ScreenTransitionRequest.OPEN_PRACTICE_SETUP);
            assertEquals("setup",factory.page);assertNull(game.session());
            game.endFrame(3600);assertEquals("setup",factory.page);
            factory.setup.move(1);factory.setup.change(1);
            step(game,ScreenTransitionRequest.EXIT_PRACTICE_SETUP);
            assertEquals("welcome",factory.page);assertNull(game.session());
            step(game,ScreenTransitionRequest.OPEN_PRACTICE_SETUP);
            factory.setup.move(1);factory.setup.change(1);
            step(game,ScreenTransitionRequest.START_STAGE_ONE);
            assertEquals("track",factory.page);assertEquals(SpaCircuit.ID,game.session().definition().id());
            game.dispose();
        }finally {Gdx.graphics=original;}
    }
    private static void step(OverdriveRallyGame game,ScreenTransitionRequest request) {
        game.requestTransition(request);game.endFrame(0);
    }
    private static final class Factory extends ScreenFactory {
        PracticeSetup setup;String page;
        Factory(GameInput input){super(input,r->{});}
        private Screen show(String name){page=name;return new ScreenAdapter(){};}
        @Override public Screen createWelcomeScreen(){return show("welcome");}
        @Override public Screen createPracticeSetupScreen(){setup=newPracticeSetup();return show("setup");}
        @Override public Screen createTrackScreen(TrackSession session){return show("track");}
    }
}
