package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Reusable indeterminate loading control panel. Preparation is never allowed to touch GL;
 * completion (including GPU resource creation) runs once at the end of a render frame. */
public final class LoadingScreen<T> extends DuelPanelScreen {
    private static final float MIN_VISIBLE_SECONDS=.40f;
    private final GameInput input;
    private final String detail;
    private final LoadingTask<T> task;
    private final Consumer<T> complete;
    private final Runnable back;
    private float elapsed;
    private boolean handled;
    private boolean failed;

    public LoadingScreen(GameInput input,String detail,Supplier<T> prepare,Consumer<T> complete,Runnable back){
        this.input=Objects.requireNonNull(input);
        this.detail=Objects.requireNonNull(detail);
        this.task=new LoadingTask<>(prepare);
        this.complete=Objects.requireNonNull(complete);
        this.back=Objects.requireNonNull(back);
    }

    @Override public void show(){task.start();}

    @Override public void render(float delta){
        if(Float.isFinite(delta)&&delta>0)elapsed+=Math.min(delta,.1f);
        beginFrame(BG);endFrame();
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(PANEL);shapes.rect(210,237,380,126);
        shapes.setColor(failed?MUTED:AMBER);shapes.rect(210,237,4,126);
        int lit=activeSegment(elapsed);
        for(int i=0;i<8;i++){
            shapes.setColor(failed?SELECTED:i==lit?AMBER:i==(lit+7)%8?CYAN:SELECTED);
            shapes.rect(269.5f+i*34,261,23,5);
        }
        shapes.end();
        batch.begin();
        duelCentered(false,failed?"LOADING FAILED":"LOADING",400,337,
                failed?AMBER:blinkOn(elapsed)?Color.WHITE:MUTED);
        duelSmallCentered(failed?"UNABLE TO PREPARE THE REQUEST":detail,400,298,Color.WHITE);
        if(failed)duelSmallCentered("ESC  BACK",400,214,MUTED);
        endFrame();
    }

    static int activeSegment(float seconds){return (int)(Math.max(0,seconds)*8)%8;}
    static boolean blinkOn(float seconds){return (int)(Math.max(0,seconds)*3)%2==0;}

    /** Owned by the composition root, not called from render(). No screen is disposed mid-draw. */
    public void finishAtFrameEnd(){
        if(failed){
            if(input.justPressed(GameInput.KEY_EXIT)||input.justPressed(GameInput.KEY_CONFIRM))back.run();
            return;
        }
        if(handled||elapsed<MIN_VISIBLE_SECONDS||!task.ready())return;
        handled=true;
        try {complete.accept(task.result());}
        catch(RuntimeException e){
            failed=true;
            if(Gdx.app!=null)Gdx.app.error("Loading","Unable to complete loading",e);
        }
    }

    @Override protected void disposePanelExtra(){task.close();}
}
