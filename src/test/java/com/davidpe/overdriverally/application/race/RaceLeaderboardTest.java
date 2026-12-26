package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.domain.race.RaceScore;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaceLeaderboardTest {
  @Test void sixInitialsFollowLiveOvertakesAndPlayerIsIdentifiable() {
    var drivers = new ArrayList<RaceDriver>();
    drivers.add(new RaceDriver("player", "PLAYER", CarCatalog.astra()));
    drivers.addAll(RaceRivalCatalog.production());
    var ids = drivers.stream().map(RaceDriver::id).toList();
    var score = new RaceScore(RaceScore.Phase.RACE, ids, 5);
    assertEquals(List.of("YOU", "MC", "LM", "AV", "NF", "HV"),
        RaceLeaderboard.from(score.standings(), drivers).stream().map(RaceLeaderboard.Entry::code).toList());
    score.waitAtStart(3);
    var positions = new ArrayList<RaceScore.Observation>();
    for (int i = 0; i < ids.size(); i++) {
      positions.add(new RaceScore.Observation(ids.get(i), 0, Double.NaN, i * 10, Double.NaN, List.of()));
    }
    score.observe(positions, 1);
    var live = RaceLeaderboard.from(score.standings(), drivers);
    assertEquals(List.of("HV", "NF", "AV", "LM", "MC", "YOU"), live.stream().map(RaceLeaderboard.Entry::code).toList());
    assertEquals(List.of(1,2,3,4,5,6), live.stream().map(RaceLeaderboard.Entry::position).toList());
    assertTrue(live.getLast().player());
  }
}
