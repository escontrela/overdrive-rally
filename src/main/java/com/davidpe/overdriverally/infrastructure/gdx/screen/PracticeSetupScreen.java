package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.race.PracticeSetup;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;

/** The same panel typography and real car/track thumbnails as the competitive selectors. */
public final class PracticeSetupScreen extends DuelPanelScreen {
    private final GameInput input;
    private final ScreenTransitionHandler transitions;
    private final PracticeSetup setup;
    private final DuelPreviewArt previews=new DuelPreviewArt();

    public PracticeSetupScreen(GameInput input,ScreenTransitionHandler transitions,PracticeSetup setup) {
        this.input=input;this.transitions=transitions;this.setup=setup;
    }

    @Override public void render(float delta) {
        if(input.justPressed(GameInput.KEY_EXIT)) {
            transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_PRACTICE_SETUP);return;
        }
        if(input.justPressed(GameInput.KEY_UP)) setup.move(-1);
        else if(input.justPressed(GameInput.KEY_DOWN)) setup.move(1);
        else if(input.justPressed(GameInput.KEY_LEFT)) setup.change(-1);
        else if(input.justPressed(GameInput.KEY_RIGHT)) setup.change(1);
        else if(input.justPressed(GameInput.KEY_CONFIRM)) {
            if(setup.row()==PracticeSetup.Row.START) {
                transitions.onTransitionRequested(ScreenTransitionRequest.START_STAGE_ONE);return;
            }
            setup.move(1);
        }

        var selection=setup.selection();
        beginFrame(BG);endFrame();
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(AMBER);shapes.rect(58,529,5,46);
        for(var row:PracticeSetup.Row.values()) {
            shapes.setColor(row==setup.row()?SELECTED:PANEL);
            shapes.rect(58,rowY(row),684,82);
            if(row==setup.row()) {shapes.setColor(CYAN);shapes.rect(58,rowY(row),4,82);}
        }
        DuelPreviewArt.drawCircuit(shapes,selection.circuit().definition(),375,rowY(PracticeSetup.Row.CIRCUIT)+41);
        shapes.end();
        batch.begin();
        duelLeft(true,"PRACTICE TRACK",78,572,Color.WHITE);
        previews.drawCar(batch,selection.player(),375,rowY(PracticeSetup.Row.CAR)+41,106);
        String[] labels={"PLAYER","CIRCUIT","START PRACTICE"};
        String[] values={selection.player().label(),selection.circuit().descriptor().displayName(),"ENTER  >"};
        for(var row:PracticeSetup.Row.values()) {
            Color color=row==setup.row()?CYAN:Color.WHITE;
            duelLeft(false,labels[row.ordinal()],82,rowY(row)+49,color);
            String value=values[row.ordinal()];
            if(row==setup.row()&&setup.canChange()) value="<  "+value+"  >";
            duelRight(false,value,718,rowY(row)+49,color);
        }
        duelSmallCentered("FREE PRACTICE  /  LAP TIMES  /  TRACK RECORDS",400,113,AMBER);
        duelCentered(false,"ENTER  CONFIRM     ESC  BACK",400,31,MUTED);
        endFrame();drawJoyConIndicator(input);
    }

    private static float rowY(PracticeSetup.Row row) {return 423-108*row.ordinal();}
    @Override protected void disposePanelExtra(){previews.dispose();}
}
