package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.application.garage.TeamLivery;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.FuelTank;
import java.util.List;

/** Stable fictional driver roster. The player selects a garage car; rivals own distinct art. */
public final class RaceRivalCatalog {
  private RaceRivalCatalog() {}
  public static List<RaceDriver> production() {
    return List.of(
        new RaceDriver("maya-costa", "Maya Costa", CarCatalog.trainingRival()),
        classic("luca-moretti", "Luca Moretti", "lancia-delta-integrale", "Lancia Delta Integrale", AstraSpriteSheet.LANCIA_DELTA, TeamLivery.LANCIA),
        classic("alex-vega", "Alex Vega", "ford-escort-rs-cosworth", "Ford Escort RS Cosworth", AstraSpriteSheet.FORD_ESCORT, TeamLivery.FORD),
        classic("nina-falk", "Nina Falk", "peugeot-205-t16", "Peugeot 205 T16", AstraSpriteSheet.PEUGEOT_205, TeamLivery.PEUGEOT),
        classic("hector-vidal", "Hector Vidal", "toyota-celica-gt-four", "Toyota Celica GT-Four", AstraSpriteSheet.TOYOTA_CELICA, TeamLivery.TOYOTA));
  }
  private static RaceDriver classic(String driverId,String name,String id,String label,
      AstraSpriteSheet.ArtSet art,TeamLivery livery) {
    return new RaceDriver(driverId,name,new CarDescriptor(id,label,"Classic rally rival",art.normalPath(),
        art.normalPath(),art,null,null,null,null,null,livery,FuelTank.TRAINING));
  }
}
