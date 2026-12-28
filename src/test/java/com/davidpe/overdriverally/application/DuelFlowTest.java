package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.ScreenAdapter;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.race.DuelScore;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

class DuelFlowTest {
  @Test void setupSuspendsAttractAndDuelResultDoesNotEnterFreeTrainingRanking() {
    Graphics previous = Gdx.graphics;
    Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
        new Class<?>[]{Graphics.class}, (proxy,m,a) -> m.getReturnType()==boolean.class?false:
            m.getReturnType()==int.class?0:null);
    try {
      GameInput input = new GameInput(new GameInput.KeyState() {
        public boolean pressed(int k){return false;}
        public boolean justPressed(int k){return false;}
      });
      var factory = new Factory(input);
      var game = new OverdriveRallyGame(input,factory);
      game.create();
      transition(game, ScreenTransitionRequest.OPEN_DUEL_SETUP);
      assertEquals("setup",factory.page);
      game.endFrame(1000);
      assertEquals("setup",factory.page);
      transition(game,ScreenTransitionRequest.OPEN_DUEL_BRIEFING);
      assertEquals("briefing",factory.page);
      assertNull(game.session());
      game.endFrame(1000);
      assertEquals("briefing",factory.page);
      transition(game,ScreenTransitionRequest.CANCEL_DUEL_BRIEFING);
      assertEquals("setup",factory.page);
      assertNull(game.session());
      transition(game,ScreenTransitionRequest.OPEN_DUEL_BRIEFING);
      transition(game,ScreenTransitionRequest.START_DUEL);
      assertTrue(game.session().isDuel());
      assertEquals("duel",factory.page);
      transition(game,ScreenTransitionRequest.SHOW_DUEL_RESULT);
      assertEquals("result",factory.page);
      assertEquals(DuelScore.Outcome.ABANDONED,game.session().duelResult().outcome());
      transition(game,ScreenTransitionRequest.EXIT_DUEL);
      assertEquals("welcome",factory.page);
      transition(game,ScreenTransitionRequest.START_STAGE_ONE);
      assertFalse(game.session().isDuel());
      assertEquals("free",factory.page);
      game.dispose();
    } finally { Gdx.graphics=previous; }
  }

  private static void transition(OverdriveRallyGame game,ScreenTransitionRequest target) {
    game.requestTransition(target);game.endFrame(0);
  }
  private static class Factory extends ScreenFactory {
    String page;
    Factory(GameInput input){super(input,r->{});}
    Screen show(String value){page=value;return new ScreenAdapter(){};}
    @Override public Screen createWelcomeScreen(){return show("welcome");}
    @Override public Screen createDuelSetupScreen(){return show("setup");}
    @Override public Screen createDuelBriefingScreen(){return show("briefing");}
    @Override public Screen resumeDuelSetupScreen(){return show("setup");}
    @Override public TrackSession createDuelSession(){
      var s=new TrackSession(TrackDefinition.FIRST_CIRCUIT);s.configureDuel(2);return s;
    }
    @Override public Screen createDuelTrackScreen(TrackSession s){return show("duel");}
    @Override public Screen createDuelResultScreen(TrackSession s){s.finishOrAbandonDuel();return show("result");}
    @Override public Screen createTrackScreen(TrackSession s){return show("free");}
  }
}
