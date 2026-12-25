package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.domain.player.Astra;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NightVehicleLightsTest {
  @Test void allGarageCarsAndRivalUseHeadingAndTheirMeasuredNose() {
    var car=new Astra(200,300);
    var descriptors=new java.util.ArrayList<>(CarCatalog.production().cars());
    descriptors.add(CarCatalog.trainingRival());
    for(var d:descriptors) for(float heading:new float[]{0,90,180,270}) {
      car.setHeadingDegrees(heading);
      var p=car.snapshot();
      var lamps=NightLightingRenderer.VehicleLights.from(p,d.drivingArt().layout());
      float frontX=(lamps.lampX(-1)+lamps.lampX(1))/2;
      float frontY=(lamps.lampY(-1)+lamps.lampY(1))/2;
      assertEquals(lamps.halfLength()-4,(frontX-p.x())*p.forwardX()+(frontY-p.y())*p.forwardY(),.001f);
      assertEquals(0,(frontX-p.x())*p.rightX()+(frontY-p.y())*p.rightY(),.001f);
      float backX=(lamps.tailX(-1)+lamps.tailX(1))/2;
      float backY=(lamps.tailY(-1)+lamps.tailY(1))/2;
      assertEquals(4-lamps.halfLength(),(backX-p.x())*p.forwardX()+(backY-p.y())*p.forwardY(),.001f);
    }
    assertNull(NightLightingRenderer.VehicleLights.from(null,CarCatalog.astra().drivingArt().layout()));
  }
}
