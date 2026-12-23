package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.*;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.TeamLivery;
import java.util.ArrayList;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class PitCrewLiveryTest {
  @Test void allGarageCarsAndRivalOwnDistinctCompleteCrewSets() {
    GdxNativesLoader.load();
    var cars = new ArrayList<>(CarCatalog.production().cars());
    cars.add(CarCatalog.trainingRival());
    var palettes = new HashSet<TeamLivery>();
    Pixmap base = new Pixmap(4, 4, Pixmap.Format.RGBA8888);
    try {
      base.setColor(1f, 0.1f, 0.05f, 1f);
      base.fill();
      base.drawPixel(1,1,0xFFFFFFFF);
      for (var car : cars) {
        assertTrue(palettes.add(car.livery()));
        assertEquals(TeamLivery.forArt(car.drivingArt()), car.livery());
        Pixmap atlas = PitServiceRenderer.recolor(base, car.livery());
        try {
          int tinted = atlas.getPixel(0,0);
          assertNotEquals(base.getPixel(0,0), tinted);
          // Every pose cell is recoloured, not just the first (including trolley).
          assertEquals(tinted, atlas.getPixel(2,0));
          assertEquals(tinted, atlas.getPixel(0,2));
          assertEquals(tinted, atlas.getPixel(2,2));
          assertEquals(0xFFFFFFFF, atlas.getPixel(1,1), "neutral helmet/shadow details retained");
        } finally { atlas.dispose(); }
      }
      assertEquals(5, palettes.size());
    } finally { base.dispose(); }
  }
}
