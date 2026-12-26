package com.badlogic.gdx.backends.lwjgl3;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.application.race.*;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.race.*;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.*;
import java.nio.file.*;
public class HeadlessRearGridStartEvidence extends HeadlessSimpleRaceEvidence {
  public static void main(String[] args) throws Exception {
    output=args[0];Files.createDirectories(Path.of(output));
    long[] egl=initializeGraphics();
    try {
      var def=TrackDefinition.FIRST_CIRCUIT;
      var drivers=new ArrayList<RaceDriver>();drivers.add(new RaceDriver("player","Player",CarCatalog.astra()));drivers.addAll(RaceRivalCatalog.production());
      for(var time:TimeOfDay.values()){
        for(int pos:new int[]{0,5}){
          var grid=new ArrayList<>(drivers.stream().map(RaceDriver::id).toList());grid.remove("player");grid.add(pos,"player");
          var session=new TrackSession(def);session.configureRace(RaceScore.Phase.RACE,drivers,grid,3,time,true);
          var centre=def.startGrid().orElseThrow().gantry().centre();
          System.out.printf("%s P%d player=%s,%s gantry=%s%n",time,pos+1,session.astra().x(),session.astra().y(),centre);
          for(int tick=1;tick<=480;tick++){
            session.step(DrivingActions.neutral(),1d/120);
            if(tick%120==0)capture(session,CarCatalog.astra(),time+"-P"+(pos+1)+"-"+session.startLightSignal().aspect()+"-"+tick,session.astra().snapshot());
          }
        }
      }
    } finally {closeGraphics(egl);}
  }
}
