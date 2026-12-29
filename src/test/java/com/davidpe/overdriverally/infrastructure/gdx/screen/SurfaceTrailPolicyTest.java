package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.effect.GroundMarkPool;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.track.CircuitLandscape.GroundTheme;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceTrailPolicyTest {
  @Test void onlyUrbanPavementReinterpretsOffTrackContacts() {
    var urban=SurfaceTrailPolicy.forTheme(GroundTheme.URBAN);
    for(var theme:new GroundTheme[]{GroundTheme.GRASS,GroundTheme.PAVED}) {
      var natural=SurfaceTrailPolicy.forTheme(theme);
      assertEquals(0b0100,natural.grassContacts(0b1100,0b1000));
      assertEquals(0,natural.rubberContacts(false,0b1100,0b1000));
      assertEquals(0b0011,natural.rubberContacts(true,0b1100,0b1000));
    }
    assertEquals(0,urban.grassContacts(0b1100,0b1000));
    assertEquals(0b0100,urban.rubberContacts(false,0b1100,0b1000));
    assertEquals(0b0111,urban.rubberContacts(true,0b1100,0b1000));
    assertEquals(0,urban.rubberContacts(false,0,0)); // ordinary driving on track
  }

  @Test void movingPlayerLeavesRubberOnPavedShoulderButNoGrassOrStationaryMarks() {
    var urban=SurfaceTrailPolicy.URBAN;
    var grass=new AstraGrassEffect();
    var rubber=new AstraTireRubberEffect();
    var vehicle=new Astra(0,0);
    grass.update(.02f,urban.grassContacts(15,0),vehicle.snapshot());
    rubber.update(.02f,urban.rubberContacts(false,15,0),vehicle.snapshot());
    assertEquals(0,rubber.particleCount());
    vehicle.setVelocity(0,300);
    grass.update(.02f,urban.grassContacts(15,0),vehicle.snapshot());
    rubber.update(.02f,urban.rubberContacts(false,15,0),vehicle.snapshot());
    assertEquals(0,grass.moteCount());assertEquals(0,grass.particleCount());
    assertEquals(2,rubber.particleCount());
    assertEquals(GroundMarkPool.Kind.RUBBER,rubber.particle(0).kind());
  }
}
