package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.race.RaceBriefing;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.domain.geography.GeoLocation;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Shared offline event manifest screen, with the same input and lifecycle as other race menus. */
public final class RaceBriefingScreen extends DuelPanelScreen {
  private static final Color MAP_BG = Color.valueOf("14202a");
  private static final Color CELL = Color.valueOf("334b55");
  private static final Color FRAME = Color.valueOf("42576a");
  private static final Color PILOT = Color.valueOf("c1dae4");
  private static final Grid WORLD = new Grid(WorldMapGrid.WORLD, 47, 332, 443, 178, 90, 36);
  private static final Grid EUROPE = new Grid(WorldMapGrid.EUROPE, 48, 225, 163, 99, 38, 23);
  private static final float ROSTER_X = 519f, ROSTER_W = 253f, ROW_H = 64f;

  private record Grid(WorldMapGrid.Bounds bounds, float x, float y, float width, float height,
      int cols, int rows, List<WorldMapGrid.Point> cells) {
    Grid(WorldMapGrid.Bounds bounds, float x, float y, float w, float h, int cols, int rows) {
      this(bounds, x, y, w, h, cols, rows, WorldMapGrid.landCells(bounds, cols, rows));
    }
    WorldMapGrid.Point project(GeoLocation p) {
      return WorldMapGrid.project(p, bounds, x, y, width, height);
    }
    void draw(ShapeRenderer shapes) {
      shapes.setColor(MAP_BG); shapes.rect(x,y,width,height);
      shapes.setColor(CELL);
      float cw = width/cols, ch = height/rows;
      for (var cell : cells)
        shapes.rect(x+cell.x()*cw+.35f,y+cell.y()*ch+.35f,cw-.7f,ch-.7f);
    }
  }
  private record Marker(WorldMapGrid.Point point, String id, Color color, boolean venue) {}
  private final GameInput input;
  private final ScreenTransitionHandler transitions;
  private final RaceBriefing manifest;
  private final ScreenTransitionRequest confirm, cancel;
  private final DuelPreviewArt previews = new DuelPreviewArt();
  private final List<Marker> labels = new ArrayList<>();

  public RaceBriefingScreen(GameInput input, ScreenTransitionHandler transitions, RaceBriefing manifest,
      ScreenTransitionRequest confirm, ScreenTransitionRequest cancel) {
    this.input = Objects.requireNonNull(input);
    this.transitions = Objects.requireNonNull(transitions);
    this.manifest = Objects.requireNonNull(manifest);
    this.confirm = Objects.requireNonNull(confirm);
    this.cancel = Objects.requireNonNull(cancel);
  }

  @Override public void render(float delta) {
    // Shared GameInput blocks a held ENTER/ESC across screen transitions, including Joy-Con.
    if (input.justPressed(GameInput.KEY_EXIT)) {
      transitions.onTransitionRequested(cancel);
      return;
    }
    if (input.justPressed(GameInput.KEY_CONFIRM)) {
      transitions.onTransitionRequested(confirm);
      return;
    }
    beginFrame(BG); endFrame();
    shapes.setProjectionMatrix(camera.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    drawPanels();
    WORLD.draw(shapes);
    EUROPE.draw(shapes);
    labels.clear();
    drawMapMarkers(WORLD, false);
    drawMapMarkers(EUROPE, true);
    // Outline the inset's geographic coverage on the global map.
    float left = WORLD.x + (float)((EUROPE.bounds.west() - WORLD.bounds.west())
        / (WORLD.bounds.east() - WORLD.bounds.west())) * WORLD.width;
    float bottom = WORLD.y + (float)((EUROPE.bounds.south() - WORLD.bounds.south())
        / (WORLD.bounds.north() - WORLD.bounds.south())) * WORLD.height;
    float w = (float)((EUROPE.bounds.east() - EUROPE.bounds.west()) / 360) * WORLD.width;
    float h = (float)((EUROPE.bounds.north() - EUROPE.bounds.south()) / 145) * WORLD.height;
    shapes.setColor(FRAME);
    shapes.rect(left,bottom,w,1); shapes.rect(left,bottom+h,w,1);
    shapes.rect(left,bottom,1,h); shapes.rect(left+w,bottom,1,h);
    DuelPreviewArt.drawCircuit(shapes, manifest.definition(), 411, 131);
    drawTimeIcon(manifest.timeOfDay(), 469, 86, false);
    manifest.circuit().venue().ifPresent(v -> BriefingFlag.draw(shapes,v.location().country(),48,119,26,17));
    for (int i = 0; i < manifest.drivers().size(); i++) {
      var driver = manifest.drivers().get(i);
      final float y = rowY(i);
      driver.profile().origin().ifPresent(o -> BriefingFlag.draw(shapes,o.country(),551,y+37,23,15));
    }
    shapes.end();

    batch.begin();
    duelLeft(true, "RACE BRIEFING", 42, 579, Color.WHITE);
    duelSmallRight(manifest.mode() == RaceBriefing.Mode.DUEL ? "TRAINING ONE TO ONE" : "SIMPLE RACE", 749, 574, AMBER);
    duelSmallLeft("WORLD MAP / DRIVER ORIGINS", 49, 530, MUTED);
    duelSmallLeft("EUROPE DETAIL", 49, 222, MUTED);
    duelSmallLeft("AMBER  /  CIRCUIT", 234, 310, AMBER);
    duelSmallLeft("CYAN  /  YOU", 234, 288, CYAN);
    duelSmallLeft("NUMBERED  /  RIVALS", 234, 266, PILOT);
    duelSmallLeft("Fictional pilot origins", 234, 243, MUTED);
    for (var marker : labels) {
      if (!marker.venue()) duelSmallCentered(marker.id(),marker.point().x(),
          marker.point().y()+5f,BG);
    }
    drawCircuitText();
    duelLeft(false, "DRIVER LINE-UP", ROSTER_X+12, 534, Color.WHITE);
    duelSmallRight(manifest.drivers().size()+" READY", ROSTER_X+ROSTER_W-11, 534, CYAN);
    for (int i = 0; i < manifest.drivers().size(); i++) drawDriver(i,manifest.drivers().get(i));
    duelSmallLeft("ESC  BACK TO SETTINGS", 42, 39, MUTED);
    duelRight(false, manifest.mode() == RaceBriefing.Mode.DUEL ? "ENTER  START DUEL" : "ENTER  QUALIFYING", 770, 40, CYAN);
    endFrame();
    drawJoyConIndicator(input);
  }

  private void drawPanels() {
    shapes.setColor(AMBER); shapes.rect(28,546,4,38);
    shapes.setColor(PANEL);
    shapes.rect(28,198,480,345);
    shapes.rect(28,60,480,128);
    shapes.rect(ROSTER_X,60,ROSTER_W,483);
    for (int i = 0; i < manifest.drivers().size(); i++) {
      var driver = manifest.drivers().get(i);
      float y = rowY(i);
      shapes.setColor(driver.player() ? SELECTED : MAP_BG);
      shapes.rect(ROSTER_X+8,y,ROSTER_W-16,ROW_H);
      shapes.setColor(driver.player() ? CYAN : PILOT);
      shapes.rect(ROSTER_X+8,y,3,ROW_H);
    }
  }

  private float rowY(int index) { return 450 - 73 * index; }

  private void drawMapMarkers(Grid grid, boolean largeLabels) {
    // European origins also appear on the world grid as small dots; their numbers are separated
    // on the enlarged detail using the same geographic coordinates.
    for (int i = 0; i < manifest.drivers().size(); i++) {
      RaceDriver driver = manifest.drivers().get(i);
      var origin = driver.profile().origin();
      if (origin.isEmpty() || !grid.bounds.contains(origin.get())) continue;
      boolean showNumber = largeLabels || !WorldMapGrid.EUROPE.contains(origin.get());
      var point = grid.project(origin.get());
      Color color = driver.player() ? CYAN : PILOT;
      shapes.setColor(BG); shapes.circle(point.x(),point.y(),showNumber?8:3.5f,20);
      shapes.setColor(color); shapes.circle(point.x(),point.y(),showNumber?7:2.5f,20);
      if (showNumber) labels.add(new Marker(point,Integer.toString(i+1),color,false));
    }
    manifest.circuit().venue().ifPresent(v -> {
      if (!grid.bounds.contains(v.location())) return;
      var p = grid.project(v.location());
      float radius = largeLabels ? 7f : 5f;
      // Diamond rather than another numeric marker; preserve the distinction in both views.
      shapes.setColor(AMBER);
      shapes.triangle(p.x()-radius,p.y(),p.x()+radius,p.y(),p.x(),p.y()+radius);
      shapes.triangle(p.x()-radius,p.y(),p.x()+radius,p.y(),p.x(),p.y()-radius);
      shapes.setColor(BG); shapes.circle(p.x(),p.y(),2f,12);
    });
  }

  private void drawCircuitText() {
    duelSmallLeft("HOST CIRCUIT",48,177,AMBER);
    duelLeft(false,manifest.circuit().displayName(),48,155,Color.WHITE);
    manifest.circuit().venue().ifPresentOrElse(v -> {
      duelSmallLeft(v.location().label(),83,133,Color.WHITE);
      duelSmallLeft(String.format(Locale.ROOT,v.officialGrandPrix()?"REAL GP LENGTH  %.3f km":"MAPPED ROUTE  ~%.3f km",v.realLengthMetres()/1000d),
          48,106,MUTED);
      duelSmallLeft(v.character(),48,83,MUTED);
      if(!v.attribution().isBlank())duelSmallLeft(v.attribution(),48,66,MUTED);
    },()->duelSmallLeft("Venue details unavailable",48,125,MUTED));
    duelSmallRight(manifest.laps() + (manifest.laps()==1 ? " LAP" : " LAPS")
        + "  /  " + manifest.timeOfDay().name(),445,87,Color.WHITE);
  }

  private void drawDriver(int index, RaceDriver driver) {
    float y = rowY(index);
    Color color = driver.player() ? CYAN : Color.WHITE;
    duelSmallCentered(Integer.toString(index+1),538,y+50,color);
    duelLeft(false,driver.name(),581,y+55,color);
    String origin = driver.profile().origin().map(GeoLocation::label).orElse("Origin unavailable");
    duelSmallLeft(origin,539,y+32,MUTED);
    duelSmallLeft(driver.car().label(),539,y+13,Color.WHITE);
    previews.drawCar(batch,driver.car(),733,y+26,48);
  }

  @Override protected void disposePanelExtra() { previews.dispose(); }
}
