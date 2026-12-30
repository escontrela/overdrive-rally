package com.badlogic.gdx.backends.lwjgl3;

import com.badlogic.gdx.Gdx;
import com.davidpe.overdriverally.application.OverdriveRallyGame;
import com.davidpe.overdriverally.application.race.PracticeSetup;
import com.davidpe.overdriverally.infrastructure.gdx.screen.LoadingScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.PracticeSetupScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import com.davidpe.overdriverally.infrastructure.gdx.screen.TrackScreen;
import java.lang.reflect.Method;

/** Actual production composition root in Mesa EGL. Exercises cold selector and Arteixo loading.
 * The scripted selection is only a way to invoke the same public game transition pipeline. */
public final class HeadlessLoadingEvidence extends HeadlessSimpleRaceEvidence {
    public static void main(String[] args)throws Exception {
        output=args[0];new java.io.File(output).mkdirs();var egl=initializeGraphics();
        var input=input();var game=new OverdriveRallyGame(input);
        try {
            Method transition=OverdriveRallyGame.class.getDeclaredMethod("requestTransition",ScreenTransitionRequest.class);
            Method end=OverdriveRallyGame.class.getDeclaredMethod("endFrame",float.class);
            transition.setAccessible(true);end.setAccessible(true);
            transition.invoke(game,ScreenTransitionRequest.OPEN_PRACTICE_SETUP);end.invoke(game,0f);
            await(game,end,"catalog");
            if(!(game.getScreen() instanceof PracticeSetupScreen))throw new AssertionError("Practice selector not opened");
            var f=PracticeSetupScreen.class.getDeclaredField("setup");f.setAccessible(true);
            var setup=(PracticeSetup)f.get(game.getScreen());
            setup.move(1);setup.change(2);setup.move(1);
            if(!setup.selection().circuit().descriptor().id().equals("arteixo"))throw new AssertionError("wrong circuit");
            transition.invoke(game,ScreenTransitionRequest.START_STAGE_ONE);end.invoke(game,0f);
            await(game,end,"arteixo");
            if(!(game.getScreen() instanceof TrackScreen)||!game.session().definition().id().equals("arteixo-urban-v1"))
                throw new AssertionError("Selected track not entered");
            game.getScreen().render(0);save("arteixo-ready");
            if(Gdx.gl.glGetError()!=0)throw new AssertionError("GL error");
        }finally{game.dispose();closeGraphics(egl);}
    }

    private static void await(OverdriveRallyGame game,Method end,String name)throws Exception {
        if(!(game.getScreen() instanceof LoadingScreen<?>))throw new AssertionError("Missing loading transition");
        int frames=0;long started=System.nanoTime(),maximumRender=0,maximumPoll=0,finalise=0;
        while(game.getScreen() instanceof LoadingScreen<?>){
            long before=System.nanoTime();
            game.getScreen().render(1f/30);
            maximumRender=Math.max(maximumRender,System.nanoTime()-before);
            if(frames==0||frames==12)save(name+"-loading-"+frames);
            before=System.nanoTime();end.invoke(game,1f/30);
            long cost=System.nanoTime()-before;
            if(game.getScreen() instanceof LoadingScreen<?>)maximumPoll=Math.max(maximumPoll,cost);
            else finalise=cost;
            frames++;
            if(System.nanoTime()-started>120_000_000_000L)throw new AssertionError("Loading did not complete");
            Thread.sleep(16);
        }
        if(frames<2)throw new AssertionError("No loading frames visible");
        System.out.printf("LOADING name=%s frames=%d totalMs=%.1f maxDrawMs=%.1f maxPollMs=%.1f finaliseMs=%.1f%n",
            name,frames,(System.nanoTime()-started)/1e6,maximumRender/1e6,maximumPoll/1e6,finalise/1e6);
    }
}
