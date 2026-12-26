package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.TeamLivery;
import com.davidpe.overdriverally.application.race.RaceDriver;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.AstraSuspensionSheet;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.NightLightingRenderer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Owns each rival's art and suspension presentation state, never physical state. */
final class RaceFieldArt implements AutoCloseable {
  private static final class Art {
    final RaceDriver driver; final AstraSpriteSheet sprites; final AstraSuspensionSheet suspension;
    AstraSuspensionSheet.FrameSet lastPose;
    Art(RaceDriver driver) {
      this.driver=driver; sprites=new AstraSpriteSheet(driver.car().drivingArt());
      try { suspension=AstraSuspensionSheet.tryLoad(driver.car().drivingArt()); }
      catch (RuntimeException | Error failure) { sprites.dispose();throw failure; }
    }
    void dispose(){try {if(suspension!=null)suspension.dispose();}finally{sprites.dispose();}}
  }
  private final Map<String,Art> art=new LinkedHashMap<>();
  RaceFieldArt(List<RaceDriver> drivers) {
    try {for(var driver:drivers)if(!driver.player())art.put(driver.id(),new Art(driver));}
    catch(RuntimeException | Error failure){close();throw failure;}
  }
  void draw(SpriteBatch batch,List<TrackSession.RivalView> views) {
    for(var view:views){var a=art.get(view.id());a.lastPose=view.pose().draw(batch,a.sprites,a.suspension,a.lastPose);}
  }
  List<NightLightingRenderer.VehicleLights> lights(List<TrackSession.RivalView> views) {
    var lights=new ArrayList<NightLightingRenderer.VehicleLights>();
    for(var view:views)lights.add(NightLightingRenderer.VehicleLights.from(view.pose(),art.get(view.id()).sprites.layout()));
    return lights;
  }
  com.davidpe.overdriverally.domain.player.AstraSpriteLayout layout(String driverId) { return art.get(driverId).sprites.layout(); }
  TeamLivery livery(String driverId){return art.get(driverId).driver.car().livery();}
  @Override public void close(){for(var a:art.values())a.dispose();art.clear();}
}
