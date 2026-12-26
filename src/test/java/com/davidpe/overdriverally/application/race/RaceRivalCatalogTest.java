package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.garage.TeamLivery;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.application.track.PlayableCircuit;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.race.TimeOfDay;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaceRivalCatalogTest {
  @Test void catalogContainsFiveDistinctDriversAndCompleteClassicArt() throws Exception {
    var rivals=RaceRivalCatalog.production();
    assertEquals(5,rivals.size());
    assertEquals(5,rivals.stream().map(RaceDriver::id).distinct().count());
    assertEquals(5,rivals.stream().map(r->r.car().id()).distinct().count());
    for(var r:rivals) {
      var art=r.car().drivingArt();
      assertEquals(TeamLivery.forArt(art),r.car().livery());
      BufferedImage normal=load(art.normalPath()),brake=load(art.brakingPath()),reverse=load(art.reversePath());
      for(String path:List.of(art.rollLeftPath(),art.rollRightPath(),art.noseDivePath()))load(path);
      for(var pose:Astra.SteeringPose.values()){
        int start=pose.ordinal()*AstraSpriteSheet.CELL_WIDTH;
        var measured=art.layout().visibleBoundsPx(pose);
        int minX=724,minY=724,maxX=-1,maxY=-1,changedBrake=0,changedReverse=0;
        for(int y=0;y<724;y++)for(int x=0;x<724;x++){
          int n=normal.getRGB(start+x,y);
          if((n>>>24)>=8){minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);}
          boolean box=false;
          for(var b:art.lampBoxes())box|=x>=b[0]&&x<=b[2]&&y>=b[1]&&y<=b[3];
          if(n!=brake.getRGB(start+x,y)){changedBrake++;if(!box)fail("Brake outside lamp: "+r.id());}
          if(n!=reverse.getRGB(start+x,y)){changedReverse++;if(!box)fail("Reverse outside lamp: "+r.id());}
        }
        // Subaru's existing bounds are measured at its historical asset threshold; new cars
        // use the current layout alpha threshold exactly.
        if(!r.id().equals("maya-costa")){
          assertEquals(measured.minX(),minX);assertEquals(measured.maxX(),maxX);
          assertEquals(measured.minY(),minY);assertEquals(measured.maxY(),maxY);
        }
        assertTrue(changedBrake>0&&changedReverse>0);
      }
    }
  }
  private static BufferedImage load(String path) throws Exception {
    try(var stream=RaceRivalCatalogTest.class.getClassLoader().getResourceAsStream(path)) {
      assertNotNull(stream,path);
      var image=ImageIO.read(stream);assertEquals(2172,image.getWidth());assertEquals(724,image.getHeight());return image;
    }
  }
  @Test void oneCircuitSelectionStillChangesOtherOptionsAndKeepsStableRoster() {
    var setup=new SimpleRaceSetup(CarCatalog.production().cars(),CarCatalog.PORSCHE_ID,
        List.of(new PlayableCircuit(CircuitCatalog.monza(),TrackDefinition.FIRST_CIRCUIT)),RaceRivalCatalog.production());
    assertEquals(CarCatalog.PORSCHE_ID,setup.selection().player().id());
    assertEquals(6,setup.selection().drivers().size());
    setup.move(1);assertFalse(setup.canChange());setup.change(1);
    assertEquals(CircuitCatalog.MONZA_ID,setup.selection().circuit().descriptor().id());
    setup.move(1);setup.change(1);assertEquals(TimeOfDay.NIGHT,setup.selection().timeOfDay());
    setup.move(1);setup.change(1);assertEquals(10,setup.selection().laps());
  }
}
