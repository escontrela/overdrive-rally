package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.*;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.PracticeTrackCenterlineCones;
import com.davidpe.overdriverally.domain.track.ConePlacement;
import com.davidpe.overdriverally.domain.track.DuelConeLayout;
import org.junit.jupiter.api.Test;

class DuelConeLayoutTest {
  @Test void onlyDuelMovesTheCentreRowToTheRoadsideAndResetKeepsItThere(){
    var definition=TrackDefinition.FIRST_CIRCUIT;
    var free=new TrackSession(definition);
    var duel=new TrackSession(definition);
    duel.configureDuel(2);
    assertEquals(definition.cones().size(),duel.cones().size());
    int relocated=0;
    for(int i=0;i<definition.cones().size();i++) {
      var original=definition.cones().get(i);
      var other=duel.cones().get(i).placement();
      assertEquals(original,free.cones().get(i).placement());
      if (original.groupId().equals(PracticeTrackCenterlineCones.GROUP_ID)) {
        relocated++;
        assertEquals(0,original.lateralOffset());
        assertEquals(original.id(),other.id());
        assertEquals(original.progress(),other.progress());
        assertTrue(Math.abs(other.lateralOffset())-ConePlacement.HALF_EXTENT>definition.track().halfWidth());
        assertFalse(definition.track().isAsphalt(other.centerX(),other.centerY()));
      } else assertEquals(original,other);
    }
    assertEquals(PracticeTrackCenterlineCones.CONE_COUNT,relocated);
    var moved=DuelConeLayout.placements(definition);
    duel.reset();
    assertEquals(moved,duel.cones().stream().map(c->c.placement()).toList());
    assertTrue(Double.isNaN(duel.duelGapSeconds()));
  }
}
