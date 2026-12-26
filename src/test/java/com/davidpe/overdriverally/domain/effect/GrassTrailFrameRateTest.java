package com.davidpe.overdriverally.domain.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import org.junit.jupiter.api.Test;

/**
 * OVE-28: real TrackSession fixed-step dynamics at 30/60/120 render FPS.
 *
 * <p>Every run starts with the same Astra fixture on the authoritative FIRST_CIRCUIT geometry and
 * applies the same wall-clock action timeline: 3 s throttle straight, a throttle+left excursion
 * to leave the outer edge onto full grass, then throttle+right steering to return. Each frame calls
 * {@link TrackSession#step(DrivingActions, double)} with that frame's delta; no Astra position,
 * velocity, heading or mask is injected during the run. GrassTrail consumes the observed visual
 * snapshot and {@link TrackSession#grassMask()} from the real {@link SurfaceSampler}.
 */
class GrassTrailFrameRateTest {

  private static final float TOTAL_SECONDS = 7.0f;
  private static final float EXCURSION_START_SECONDS = 3.0f;
  private static final float RETURN_STEER_START_SECONDS = 3.6f;
  private static final float EXCURSION_STEER = 0.35f;
  private static final int MOTE_COUNT_TOLERANCE = 8;
  /** One distance sample plus a small numeric margin at contact transitions. */
  private static final float MOTE_POSITION_TOLERANCE = GrassTrail.MOTE_SPACING * 2f;
  private static final float CAR_POSITION_TOLERANCE = 3f;
  private static final float CAR_SPEED_TOLERANCE = 3f;

  @Test
  void realDrivingTimelineIsStableAt30_60_120Fps() {
    Run at30 = run(30);
    Run at60 = run(60);
    Run at120 = run(120);

    printRun(30, at30);
    printRun(60, at60);
    printRun(120, at120);

    assertTrue(at30.sawAsphalt && at30.sawPartialGrass && at30.sawFullGrass && at30.returnedToAsphalt,
        "30 FPS route must cross asphalt, partial grass, full grass and return");
    assertTrue(at60.sawAsphalt && at60.sawPartialGrass && at60.sawFullGrass && at60.returnedToAsphalt,
        "60 FPS route must cross asphalt, partial grass, full grass and return");
    assertTrue(at120.sawAsphalt && at120.sawPartialGrass && at120.sawFullGrass && at120.returnedToAsphalt,
        "120 FPS route must cross asphalt, partial grass, full grass and return");

    assertCarClose(at30, at60, "30/60");
    assertCarClose(at30, at120, "30/120");
    assertTrue(Math.abs(at30.moteCount - at60.moteCount) <= MOTE_COUNT_TOLERANCE,
        "mote count 30/60: " + at30.moteCount + " vs " + at60.moteCount);
    assertTrue(Math.abs(at30.moteCount - at120.moteCount) <= MOTE_COUNT_TOLERANCE,
        "mote count 30/120: " + at30.moteCount + " vs " + at120.moteCount);
    assertMotePositionsClose(at30, at60);
    assertMotePositionsClose(at30, at120);

    assertEquals(0, at30.particlesAfterExpiry, "30 FPS particles expire by elapsed time");
    assertEquals(0, at60.particlesAfterExpiry, "60 FPS particles expire by elapsed time");
    assertEquals(0, at120.particlesAfterExpiry, "120 FPS particles expire by elapsed time");
    assertRecentMarksSurviveExpiry(at30, "30 FPS");
    assertRecentMarksSurviveExpiry(at60, "60 FPS");
    assertRecentMarksSurviveExpiry(at120, "120 FPS");
  }

  private static void assertRecentMarksSurviveExpiry(Run run, String label) {
    assertTrue(run.oldestMoteAgeSeconds < GrassTrail.MOTE_LIFETIME_SECONDS,
        label + " oldest live mark is inside its TTL: " + run.oldestMoteAgeSeconds);
    assertTrue(run.motesAfterExpiry > 0,
        label + " recent persistent motes survive the short volatile expiry window");
    assertTrue(run.motesAfterExpiry <= run.moteCount,
        label + " TTL may release old marks but never creates marks during expiry");
    assertTrue(run.moteCount <= GrassTrail.MOTE_HIGH_WATER_MARK,
        label + " active count stays at or below the high-water mark");
  }

  private static void assertCarClose(Run expected, Run actual, String label) {
    assertEquals(expected.car.x(), actual.car.x(), CAR_POSITION_TOLERANCE, "car X " + label);
    assertEquals(expected.car.y(), actual.car.y(), CAR_POSITION_TOLERANCE, "car Y " + label);
    assertEquals(expected.car.speed(), actual.car.speed(), CAR_SPEED_TOLERANCE, "car speed " + label);
  }

  private static void assertMotePositionsClose(Run expected, Run actual) {
    boolean[] used = new boolean[actual.moteCount];
    int unmatched = 0;
    for (int i = 0; i < expected.moteCount; i++) {
      int closest = -1;
      float closestDistance = Float.POSITIVE_INFINITY;
      for (int j = 0; j < actual.moteCount; j++) {
        if (used[j]) continue;
        float dx = expected.moteXs[i] - actual.moteXs[j];
        float dy = expected.moteYs[i] - actual.moteYs[j];
        float distance = (float) Math.hypot(dx, dy);
        if (distance < closestDistance) {
          closestDistance = distance;
          closest = j;
        }
      }
      if (closest >= 0 && closestDistance <= MOTE_POSITION_TOLERANCE) {
        used[closest] = true;
      } else {
        unmatched++;
      }
    }
    assertTrue(unmatched <= MOTE_COUNT_TOLERANCE,
        "unmatched mote positions: " + unmatched + " of " + expected.moteCount);
  }

  private static Run run(int fps) {
    TrackPoint spawn = TrackDefinition.FIRST_CIRCUIT.spawn().position();
    Astra car = new Astra(spawn.x(), spawn.y());
    car.setHeadingDegrees(270f); // bottom straight, westbound from the spawn
    TrackSession session = new TrackSession(car,
        new SurfaceSampler(new TrackSurface(PracticeTrack.FIRST_CIRCUIT)));
    GrassTrail trail = new GrassTrail();
    float dt = 1f / fps;
    int frames = Math.round(TOTAL_SECONDS * fps);
    boolean sawAsphalt = false;
    boolean sawPartialGrass = false;
    boolean sawFullGrass = false;
    boolean returnedToAsphalt = false;
    for (int frame = 0; frame < frames; frame++) {
      float elapsed = frame * dt;
      session.step(actionsAt(elapsed), dt);
      Astra.Snapshot snapshot = session.visualSnapshot();
      int mask = session.grassMask();
      sawAsphalt |= mask == 0;
      sawPartialGrass |= sawAsphalt && mask != 0 && mask != 0b1111;
      sawFullGrass |= sawPartialGrass && mask == 0b1111;
      returnedToAsphalt |= sawFullGrass && mask == 0;
      trail.update(dt, mask, snapshot.x(), snapshot.y(), snapshot.headingDegrees(), snapshot.speed());
      if (frame == Math.round(3f * fps) - 1 || frame == Math.round(4f * fps) - 1) {
        System.out.printf("OVE28_TRACE fps=%d t=%.2f x=%.2f y=%.2f speed=%.2f heading=%.2f gear=%d rpm=%.0f mask=%d%n",
            fps, (frame + 1) * dt, snapshot.x(), snapshot.y(), snapshot.speed(),
            snapshot.headingDegrees(), session.engineSnapshot().gear(), session.engineSnapshot().rpm(), mask);
      }
    }

    Astra.Snapshot finalCar = session.astra().snapshot();
    int moteCount = trail.moteCount();
    float[] xs = new float[moteCount];
    float[] ys = new float[moteCount];
    float oldestMoteAgeSeconds = 0f;
    for (int i = 0; i < moteCount; i++) {
      xs[i] = trail.mote(i).x();
      ys[i] = trail.mote(i).y();
      if (i == 0) oldestMoteAgeSeconds = trail.mote(i).ageSeconds();
    }

    int expiryFrames = Math.max(1,
        (int) Math.ceil((GrassTrail.PARTICLE_LIFETIME_SECONDS + 0.2f) * fps));
    for (int i = 0; i < expiryFrames; i++) {
      trail.update(dt, 0, finalCar.x(), finalCar.y(), finalCar.headingDegrees(), 0f);
    }
    return new Run(finalCar, moteCount, xs, ys, oldestMoteAgeSeconds, trail.moteCount(),
        trail.particleCount(), sawAsphalt, sawPartialGrass, sawFullGrass, returnedToAsphalt);
  }

  private static DrivingActions actionsAt(float time) {
    // A gentler excursion avoids the newly modelled rigid barrier and leaves the track without too much yaw to rejoin
    // within the original seven-second window. Keep the same timing at every render rate.
    if (time < EXCURSION_START_SECONDS) return new DrivingActions(1f, 0f, 0f, false);
    float steer = time < RETURN_STEER_START_SECONDS ? -EXCURSION_STEER : EXCURSION_STEER;
    return new DrivingActions(1f, 0f, steer, false);
  }

  private static void printRun(int fps, Run run) {
    System.out.printf("OVE28_FPS fps=%d car=(%.2f,%.2f) speed=%.2f motes=%d oldestAge=%.3f particlesAfterExpiry=%d motesAfterExpiry=%d asphalt=%s partial=%s full=%s return=%s%n",
        fps, run.car.x(), run.car.y(), run.car.speed(), run.moteCount,
        run.oldestMoteAgeSeconds, run.particlesAfterExpiry, run.motesAfterExpiry,
        run.sawAsphalt, run.sawPartialGrass, run.sawFullGrass, run.returnedToAsphalt);
  }

  private record Run(Astra.Snapshot car, int moteCount, float[] moteXs, float[] moteYs,
      float oldestMoteAgeSeconds, int motesAfterExpiry, int particlesAfterExpiry,
      boolean sawAsphalt, boolean sawPartialGrass, boolean sawFullGrass,
      boolean returnedToAsphalt) {}
}
