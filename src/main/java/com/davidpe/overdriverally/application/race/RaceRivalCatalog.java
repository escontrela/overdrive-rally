package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.application.garage.TeamLivery;
import com.davidpe.overdriverally.domain.geography.Country;
import com.davidpe.overdriverally.domain.geography.GeoLocation;
import com.davidpe.overdriverally.domain.race.DriverProfile;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.FuelTank;
import java.util.List;

/** One stable fictional roster shared by Simple Race and Training One to One. */
public final class RaceRivalCatalog {
  private RaceRivalCatalog() {}

  private static final List<RaceDriver> DRIVERS = List.of(
      new RaceDriver(profile("maya-costa", "Maya Costa", Country.PORTUGAL, "Lisbon", 38.72, -9.14),
          CarCatalog.trainingRival()),
      classic(profile("luca-moretti", "Luca Moretti", Country.ITALY, "Rome", 41.90, 12.50),
          "lancia-delta-integrale", "Lancia Delta Integrale", AstraSpriteSheet.LANCIA_DELTA, TeamLivery.LANCIA),
      classic(profile("alex-vega", "Alex Vega", Country.MEXICO, "Mexico City", 19.43, -99.13),
          "ford-escort-rs-cosworth", "Ford Escort RS Cosworth", AstraSpriteSheet.FORD_ESCORT, TeamLivery.FORD),
      classic(profile("nina-falk", "Nina Falk", Country.GERMANY, "Berlin", 52.52, 13.41),
          "peugeot-205-t16", "Peugeot 205 T16", AstraSpriteSheet.PEUGEOT_205, TeamLivery.PEUGEOT),
      classic(profile("hector-vidal", "Hector Vidal", Country.CHILE, "Santiago", -33.45, -70.67),
          "toyota-celica-gt-four", "Toyota Celica GT-Four", AstraSpriteSheet.TOYOTA_CELICA, TeamLivery.TOYOTA));

  public static List<RaceDriver> production() { return DRIVERS; }

  private static DriverProfile profile(String id, String name, Country country, String city,
      double latitude, double longitude) {
    return new DriverProfile(id, name, new GeoLocation(country, city, latitude, longitude));
  }

  private static RaceDriver classic(DriverProfile profile, String id, String label,
      AstraSpriteSheet.ArtSet art, TeamLivery livery) {
    return new RaceDriver(profile, new CarDescriptor(id, label, "Classic rally rival", art.normalPath(),
        art.normalPath(), art, null, null, null, null, null, livery, FuelTank.TRAINING));
  }
}
