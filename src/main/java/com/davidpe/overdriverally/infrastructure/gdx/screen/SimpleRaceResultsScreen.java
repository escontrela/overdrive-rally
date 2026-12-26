package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.domain.race.RaceScore;
import com.davidpe.overdriverally.domain.race.RacePrizes;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Shared standings panel for pole classification and race result. */
public final class SimpleRaceResultsScreen extends DuelPanelScreen {
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final RaceScore.Result result;
  private final Map<String,RaceDriver> drivers;
  private final long reward;
  private final long savings;
  private final DuelPreviewArt previews = new DuelPreviewArt();
  private final RacePrizes prizes = new RacePrizes();
  public SimpleRaceResultsScreen(GameInput input, ScreenTransitionHandler transitions, RaceScore.Result result,
      List<RaceDriver> drivers, long reward, long savings) {
    this.input=input; this.transitions=transitions; this.result=result;
    this.drivers=drivers.stream().collect(Collectors.toMap(RaceDriver::id, Function.identity()));
    this.reward=reward; this.savings=savings;
  }
  private boolean qualifying(){ return result.phase() == RaceScore.Phase.QUALIFYING; }
  @Override public void render(float delta) {
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_SIMPLE_RACE);return;
    }
    if (input.justPressed(GameInput.KEY_CONFIRM)) {
      transitions.onTransitionRequested(qualifying() && !result.abandoned()
          ? ScreenTransitionRequest.START_SIMPLE_RACE : ScreenTransitionRequest.EXIT_SIMPLE_RACE);return;
    }
    beginFrame(BG);endFrame();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    shapes.setColor(AMBER); shapes.rect(38,528,5,45);
    for (var row : result.standings()) {
      float y=463-(row.position()-1)*62;
      shapes.setColor(row.id().equals(RaceDriver.PLAYER_ID)?Color.valueOf("254052"):PANEL);
      shapes.rect(38,y,724,57);
      if (row.position()==1) {shapes.setColor(AMBER);shapes.rect(38,y,4,57);}
    }
    shapes.end();
    batch.begin();
    duelLeft(true,qualifying()?"QUALIFYING  /  STARTING GRID":"RACE  /  FINAL RESULTS",55,570,Color.WHITE);
    duelSmallLeft("POS     DRIVER / CAR",55,527,MUTED);
    if (qualifying()) { duelSmallRight("BEST LAP",575,527,MUTED);duelSmallRight("GAP",742,527,MUTED); }
    else { duelSmallRight("LAPS",444,527,MUTED);duelSmallRight("BEST",535,527,MUTED);
      duelSmallRight("TOTAL",645,527,MUTED);duelSmallRight("PRIZE",742,527,MUTED); }
    double best=result.standings().stream().mapToDouble(RaceScore.Standing::bestLap).filter(Double::isFinite).min().orElse(Double.NaN);
    for(var row:result.standings()) {
      var driver=drivers.get(row.id()); float y=463-(row.position()-1)*62;
      Color ink=row.position()==1?AMBER:row.id().equals(RaceDriver.PLAYER_ID)?CYAN:Color.WHITE;
      duelLeft(false,String.format(Locale.ROOT,"%02d",row.position()),55,y+39,ink);
      previews.drawCar(batch,driver.car(),139,y+28,65);
      duelLeft(false,driver.name(),189,y+44,ink);
      duelSmallLeft(driver.car().label(),189,y+20,MUTED);
      if(qualifying()) {
        duelRight(false,time(row.bestLap()),575,y+37,ink);
        duelRight(false,Double.isFinite(row.bestLap())?String.format(Locale.ROOT,"+%.3f",row.bestLap()-best):"NO TIME",742,y+37,ink);
      } else {
        duelSmallRight(row.completedLaps()+"/"+result.targetLaps(),444,y+36,ink);
        duelSmallRight(time(row.bestLap()),535,y+36,ink);
        duelSmallRight(row.status()==RaceScore.Status.FINISHED?time(row.lastCompletionAt()):"DNF",645,y+36,ink);
        long prize=driver.player()?reward:prizes.classifiedPrize(result,row.id());
        duelSmallRight(prize+" EUR",742,y+36,ink);
      }
    }
    if(!qualifying()) duelCentered(false,"PRIZE  +"+reward+" EUR    /    SAVINGS  "+savings+" EUR",400,113,AMBER);
    else duelCentered(false,"Starting grid set by best valid lap",400,113,AMBER);
    if(result.abandoned())duelCentered(false,"EVENT ABANDONED",400,80,MUTED);
    duelCentered(false,qualifying()&&!result.abandoned()?"ENTER  RACE     ESC  BACK":"ENTER  CONTINUE     ESC  BACK",400,37,MUTED);
    endFrame();drawJoyConIndicator(input);
  }
  private static String time(double value) {
    if(!Double.isFinite(value))return "--";
    long ms=Math.round(value*1000);return String.format(Locale.ROOT,"%d:%02d.%03d",ms/60000,ms/1000%60,ms%1000);
  }
  @Override protected void disposePanelExtra(){previews.dispose();}
}
