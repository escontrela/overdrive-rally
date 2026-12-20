package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.*;

import com.davidpe.overdriverally.application.race.PracticeGhost.Lap;
import com.davidpe.overdriverally.application.race.PracticeGhost.Pose;
import com.davidpe.overdriverally.domain.race.LapTimer;
import com.davidpe.overdriverally.infrastructure.persistence.LocalPracticeGhostStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.DoubleConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class PracticeGhostTest {
  @TempDir Path temp;

  @Test void interpolationAndVisibilityFollowSimulationTime() {
    var lap = new Lap(10, List.of(new Pose(0, 0, 0, 350), new Pose(10, 10, 4, 10)));
    assertEquals(new Pose(5, 5, 2, 360), lap.at(5));
    assertNull(lap.at(11));

    var store = new LocalPracticeGhostStore(temp);
    store.save("monza-v9", "astra", lap);
    var ghost = new PracticeGhost("monza-v9", "astra", store);
    var timer = new LapTimer();
    assertNull(ghost.visiblePose(timer));
    ghost.toggleVisibility();
    assertNull(ghost.visiblePose(timer));
    timer.crossStartFinish();
    timer.advance(5);
    assertEquals(new Pose(5, 5, 2, 360), ghost.visiblePose(timer));
    assertEquals(ghost.visiblePose(timer), ghost.visiblePose(timer)); // pause: no advancement
    ghost.toggleVisibility();
    assertNull(ghost.visiblePose(timer));
  }

  @Test void onlyFasterValidLapsReplaceBestAndKeysStayIsolated() throws Exception {
    var store = new LocalPracticeGhostStore(temp);
    var ghost = new PracticeGhost("monza-v9", "astra", store);
    var timer = new LapTimer();
    step(ghost, timer, 1, dt -> { timer.crossStartFinish(); timer.advance(dt); });
    complete(ghost, timer, 3, false);
    assertNull(store.load("monza-v9", "astra"));
    complete(ghost, timer, 4, true);
    assertEquals(4, store.load("monza-v9", "astra").seconds());
    complete(ghost, timer, 5, true);
    assertEquals(4, store.load("monza-v9", "astra").seconds());
    complete(ghost, timer, 3, true);
    assertEquals(3, store.load("monza-v9", "astra").seconds());
    assertNull(store.load("monza-v8", "astra"));
    assertNull(store.load("monza-v9", "porsche"));
    Files.writeString(temp.resolve("monza-v9/astra.ghost"), "corrupt");
    assertNull(store.load("monza-v9", "astra"));
  }

  private static void complete(PracticeGhost ghost, LapTimer timer, int seconds, boolean valid) {
    for (int i = 1; i < seconds; i++) step(ghost, timer, 1, timer::advance);
    step(ghost, timer, 1, dt -> {
      timer.advance(dt);
      if (valid) timer.crossStartFinish(); else timer.invalidateLap();
    });
  }

  private static void step(PracticeGhost ghost, LapTimer timer, double dt, DoubleConsumer stepTimer) {
    double elapsed = timer.currentSeconds();
    int count = timer.completedLaps();
    boolean running = timer.running();
    stepTimer.accept(dt);
    ghost.segment(running, elapsed, count, timer, dt, 0, 0, 350, 10, 5, 10);
  }
}
