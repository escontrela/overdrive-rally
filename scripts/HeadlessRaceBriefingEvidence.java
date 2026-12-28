package com.badlogic.gdx.backends.lwjgl3;

import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.util.ArrayList;
import java.util.List;

/** Actual menu and briefing renders; drive the same keyboard edge boundary as the real game. */
public final class HeadlessRaceBriefingEvidence extends HeadlessSimpleRaceEvidence {
  private static final class Keys implements GameInput.KeyState {
    int active=-1;
    public boolean pressed(int key){return key==active;}
    public boolean justPressed(int key){return key==active;}
  }
  private static void press(GameInput input, Keys keys, Screen screen, int key) {
    keys.active=key;input.poll();screen.render(0);keys.active=-1;input.poll();
  }
  private static void expect(List<ScreenTransitionRequest> requests, ScreenTransitionRequest value) {
    if(!requests.equals(List.of(value)))throw new AssertionError(requests+" expected "+value);
    requests.clear();
  }

  public static void main(String[] args) throws Exception {
    output=args[0];new java.io.File(output).mkdirs();
    var egl=initializeGraphics();
    try {
      var keys=new Keys();var input=new GameInput(keys);var requests=new ArrayList<ScreenTransitionRequest>();
      var factory=new ScreenFactory(input,requests::add);
      for (var size:new int[][]{{800,600},{1280,720}}){
        width=size[0];height=size[1];
        // Real selector opens briefing, not a TrackSession; ESC preserves the selected SPA night race.
        {
          var setup=factory.createSimpleRaceSetupScreen();
          setup.show();setup.resize(width,height);
          press(input,keys,setup,GameInput.KEY_RIGHT);
          press(input,keys,setup,GameInput.KEY_DOWN);press(input,keys,setup,GameInput.KEY_RIGHT);
          press(input,keys,setup,GameInput.KEY_DOWN);press(input,keys,setup,GameInput.KEY_RIGHT);
          press(input,keys,setup,GameInput.KEY_DOWN);press(input,keys,setup,GameInput.KEY_RIGHT);
          press(input,keys,setup,GameInput.KEY_DOWN);
          press(input,keys,setup,GameInput.KEY_CONFIRM);
          expect(requests,ScreenTransitionRequest.OPEN_RACE_BRIEFING);setup.dispose();
          var briefing=factory.createRaceBriefingScreen();
          briefing.show();briefing.resize(width,height);briefing.render(0);save("spa-night-briefing");
          press(input,keys,briefing,GameInput.KEY_EXIT);expect(requests,ScreenTransitionRequest.CANCEL_RACE_BRIEFING);
          briefing.dispose();
          setup=factory.resumeSimpleRaceSetupScreen(); setup.show();setup.resize(width,height);
          setup.render(0);save("spa-night-settings-retained");
          press(input,keys,setup,GameInput.KEY_CONFIRM);expect(requests,ScreenTransitionRequest.OPEN_RACE_BRIEFING);setup.dispose();
          briefing=factory.createRaceBriefingScreen();briefing.show();briefing.resize(width,height);
          press(input,keys,briefing,GameInput.KEY_CONFIRM);expect(requests,ScreenTransitionRequest.START_QUALIFYING);briefing.dispose();
          var session=factory.createQualifyingSession();
          if(!session.definition().id().equals("spa-francorchamps-v1") || session.timeOfDay()!=com.davidpe.overdriverally.domain.race.TimeOfDay.NIGHT
              || session.raceDrivers().size()!=6 || session.playerLapProgress().total()!=1)
            throw new AssertionError("Wrong started qualifying session");
          if(width==1280) captureScreen(factory.createSimpleRaceTrackScreen(session),"spa-qualifying-grid");
        }
        // Select Alex Vega, not the default Impreza. Press ESC then re-enter and start.
        var setup=factory.createDuelSetupScreen();setup.show();setup.resize(width,height);
        press(input,keys,setup,GameInput.KEY_RIGHT);
        press(input,keys,setup,GameInput.KEY_DOWN);
        press(input,keys,setup,GameInput.KEY_RIGHT);press(input,keys,setup,GameInput.KEY_RIGHT);
        setup.render(0);save("duel-rival-selector");
        for(int i=0;i<4;i++)press(input,keys,setup,GameInput.KEY_DOWN);
        press(input,keys,setup,GameInput.KEY_CONFIRM);expect(requests,ScreenTransitionRequest.OPEN_DUEL_BRIEFING);setup.dispose();
        var briefing=factory.createDuelBriefingScreen();briefing.show();briefing.resize(width,height);
        briefing.render(0);save("monza-duel-briefing");
        press(input,keys,briefing,GameInput.KEY_EXIT);expect(requests,ScreenTransitionRequest.CANCEL_DUEL_BRIEFING);briefing.dispose();
        setup=factory.resumeDuelSetupScreen();setup.show();setup.resize(width,height);
        press(input,keys,setup,GameInput.KEY_CONFIRM);expect(requests,ScreenTransitionRequest.OPEN_DUEL_BRIEFING);setup.dispose();
        briefing=factory.createDuelBriefingScreen();briefing.show();briefing.resize(width,height);
        press(input,keys,briefing,GameInput.KEY_CONFIRM);expect(requests,ScreenTransitionRequest.START_DUEL);briefing.dispose();
        var session=factory.createDuelSession();
        if(!session.participantIds().equals(List.of("player","alex-vega")))throw new AssertionError("Wrong selected rival");
        if(width==1280)captureScreen(factory.createDuelTrackScreen(session),"monza-duel-grid");
      }
      System.out.println("Actual menu transitions and rendered grids verified.");
    } finally { closeGraphics(egl); }
  }
}
