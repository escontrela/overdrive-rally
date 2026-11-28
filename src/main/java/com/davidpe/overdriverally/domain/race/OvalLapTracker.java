package com.davidpe.overdriverally.domain.race;

import com.davidpe.overdriverally.domain.track.TrackDefinition;

/** Validates directional sectors of the oval in order, including excursions off the asphalt. */
public final class OvalLapTracker {
  private final TrackDefinition definition;
  private final LapTimer timer = new LapTimer();
  private int gate;

  public OvalLapTracker(TrackDefinition definition) { this.definition = definition; }
  public LapTimer timer() { return timer; }

  public void step(float x0, float y0, float x1, float y1, double seconds) {
    float finishY = definition.finishLine().start().y();
    boolean finish = y0 < finishY && y1 >= finishY
        && between(intersection(x0, x1, y0, y1, finishY),
            definition.finishLine().start().x(), definition.finishLine().end().x());
    if (finish && (!timer.running() || gate == 3)) {
      double fraction = (finishY - y0) / (y1 - y0);
      timer.advance(seconds * fraction);
      timer.crossStartFinish();
      timer.advance(seconds * (1 - fraction));
      gate = 0;
      return;
    }
    timer.advance(seconds);
    if (!timer.running()) return;
    if (gate == 0 && x0 > 0 && x1 <= 0
        && intersection(y0, y1, x0, x1, 0) > 0) gate = 1;
    else if (gate == 1 && y0 > 0 && y1 <= 0
        && intersection(x0, x1, y0, y1, 0) < 0) gate = 2;
    else if (gate == 2 && x0 < 0 && x1 >= 0
        && intersection(y0, y1, x0, x1, 0) < 0) gate = 3;
  }

  private static boolean between(float value, float min, float max) { return value >= min && value <= max; }
  private static float intersection(float a0, float a1, float b0, float b1, float gate) {
    return a0 + (a1 - a0) * ((gate - b0) / (b1 - b0));
  }
}
