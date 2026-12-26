package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * OVE-193 fixed-input driving regression baseline.
 *
 * <p>Pre-contact baseline (ticks 30–240) measured on unmodified main at
 * {@code 3836b8ac17aa7717b94013d5381f5fb7791830ff}. The final phase uses the logical T input
 * ({@link DrivingActions#withStabilityControl(boolean)}); this test does not verify the physical
 * keyboard binding, rendering, or a completed lap. OVE-214 deliberately changes the
 * contact response near tick 321; the post-contact rows were re-measured on the same
 * input sequence, keeping the original tolerances, gear/reverse transition and real timing
 * crossing. No pre-contact baseline value was changed.
 */
class Stage1DrivingRegressionTest {
  private static final double STEP = 1.0 / 120.0;

  private static final List<Row> BASELINE = List.of(
      new Row(30, 3425.125732421875, -4055.999755859375, 54.37995147705078,
          1, 1737.9542236328125, false, false, 0, 0.0),
      new Row(120, 3319.0283203125, -4055.999755859375, 216.237548828125,
          2, 5600.43701171875, false, false, 0, 0.0),
      new Row(180, 3189.29443359375, -4055.997802734375, 295.665771484375,
          3, 5689.419921875, false, false, 0, 0.0),
      new Row(240, 3024.82421875, -4036.72802734375, 360.1466064453125,
          4, 5251.96630859375, false, false, 0, 0.0),
      new Row(320, 2806.953125, -3942.259033203125, 100.84471893310547,
          4, 1696.310546875, false, true, 0, 0.005059945086638133),
      new Row(360, 2745.481201171875, -3949.551025390625, 51.432228088378906,
          4, 1413.6600341796875, false, true, 0, 0.3383932784199717),
      new Row(420, 2697.089599609375, -3955.916015625, -0.18622112274169922,
          2, 1000.0, false, true, 0, 0.838393278419971),
      new Row(465, 2690.42578125, -3955.90380859375, -0.010320156812667847,
          1, 1000.0, false, true, 0, 1.2133932784199697),
      new Row(480, 2689.9580078125, -3955.851806640625, -0.0047872066497802734,
          1, 1000.0, false, true, 0, 1.3383932784199692),
      new Row(540, 2688.788330078125, -3963.074462890625, -30.723209381103516,
          1, 1000.0, true, true, 0, 1.8383932784199675),
      new Row(570, 2688.79345703125, -3964.012939453125, 8.238852024078369E-5,
          1, 1000.0, true, true, 0, 2.0883932784199666),
      new Row(660, 2694.726806640625, -3937.8359375, 8.361027717590332,
          1, 3423.76904296875, false, true, 0, 2.838393278419964),
      new Row(720, 2698.701171875, -3935.837646484375, -6.237030029296875E-4,
          1, 1000.0, false, true, 0, 3.338393278419964),
      new Row(960, 2699.89501953125, -3935.87841796875, -2.5556801119819283E-10,
          1, 1000.0, false, true, 0, 5.338393278420029));

  @Test
  void fixedInputSequenceMatchesMeasuredBaselineAndRepeats() {
    Run first = simulate();
    Run second = simulate();

    assertEquals(first.rows(), second.rows(), "identical fixed-step inputs must repeat");
    assertEquals(BASELINE.size(), first.rows().size());

    for (int i = 0; i < BASELINE.size(); i++) {
      Row expected = BASELINE.get(i);
      Row actual = first.rows().get(i);
      assertEquals(expected.tick(), actual.tick());
      assertEquals(expected.gear(), actual.gear());
      assertEquals(expected.reverse(), actual.reverse());
      assertEquals(expected.timerRunning(), actual.timerRunning());
      assertEquals(expected.laps(), actual.laps());
      assertEquals(expected.x(), actual.x(), 0.01, "world x at tick " + expected.tick());
      assertEquals(expected.y(), actual.y(), 0.01, "world y at tick " + expected.tick());
      assertEquals(expected.longitudinalSpeed(), actual.longitudinalSpeed(), 0.01,
          "longitudinal speed at tick " + expected.tick());
      assertEquals(expected.rpm(), actual.rpm(), 0.1, "RPM at tick " + expected.tick());
      assertEquals(expected.lapSeconds(), actual.lapSeconds(), 0.0001,
          "simulation timer at tick " + expected.tick());
    }

    assertEquals(320, first.firstTimingTick(), "the production finish crossing arms timing");
    assertTrue(first.reverseWasEngaged(), "brake phase must engage reverse");
    assertTrue(first.forwardWasRestored(), "throttle phase must return to forward");
    assertTrue(first.rows().stream().noneMatch(row -> row.laps() != 0),
        "the sequence crosses the start/finish but does not complete a lap");
    Row beforeCrossing = first.rows().get(3);
    Row crossing = first.rows().get(4);
    assertFalse(beforeCrossing.timerRunning());
    assertTrue(crossing.timerRunning());
    assertTrue(crossing.lapSeconds() > 0.0);
  }

  private static Run simulate() {
    TrackSession session = new TrackSession(TrackDefinition.FIRST_CIRCUIT);
    List<Row> rows = new ArrayList<>();
    boolean reverseWasEngaged = false;
    boolean forwardWasRestored = false;
    int firstTimingTick = -1;

    for (int tick = 1; tick <= 960; tick++) {
      DrivingActions actions;
      if (tick <= 360) {
        actions = new DrivingActions(1f, 0f, tick < 180 ? 0f : 0.35f, false);
      } else if (tick <= 420) {
        actions = DrivingActions.neutral();
      } else if (tick <= 480) {
        actions = new DrivingActions(0f, 1f, 0f, false);
      } else if (tick <= 540) {
        actions = new DrivingActions(0f, 1f, -0.25f, false);
      } else if (tick <= 660) {
        actions = new DrivingActions(1f, 0f, 0f, false);
      } else {
        actions = new DrivingActions(0.65f, 0f, 0.2f, false).withStabilityControl(true);
      }

      session.step(actions, STEP);
      reverseWasEngaged |= session.engineSnapshot().reverse();
      if (reverseWasEngaged && !session.engineSnapshot().reverse()) {
        forwardWasRestored = true;
      }
      if (firstTimingTick < 0 && session.lapTimer().running()) {
        firstTimingTick = tick;
      }

      if (isSampleTick(tick) || firstTimingTick == tick) {
        rows.add(sample(tick, session));
      }
    }
    return new Run(List.copyOf(rows), firstTimingTick, reverseWasEngaged, forwardWasRestored);
  }

  private static boolean isSampleTick(int tick) {
    return switch (tick) {
      case 30, 120, 180, 240, 360, 420, 465, 480, 540, 570, 660, 720, 960 -> true;
      default -> false;
    };
  }

  private static Row sample(int tick, TrackSession session) {
    var car = session.astra();
    var engine = session.engineSnapshot();
    var timer = session.lapTimer();
    return new Row(tick, car.x(), car.y(), car.longitudinalSpeed(), engine.gear(),
        engine.rpm(), engine.reverse(), timer.running(), timer.completedLaps(),
        timer.currentSeconds());
  }

  private record Run(List<Row> rows, int firstTimingTick, boolean reverseWasEngaged,
      boolean forwardWasRestored) {}

  private record Row(int tick, double x, double y, double longitudinalSpeed, int gear,
      double rpm, boolean reverse, boolean timerRunning, int laps, double lapSeconds) {}
}
