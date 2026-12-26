package com.davidpe.overdriverally.domain.race;

/** Shared simulation-time start signal. No vehicle may advance while this clock is running. */
public final class RaceStartCountdown {
  public static final double SECONDS=3.0;
  private static final double EPSILON=1e-9;
  private double remaining=SECONDS;
  public boolean starting(){return remaining>EPSILON;}
  public int number(){return (int)Math.ceil(remaining-EPSILON);}
  /** The three audible beats remain at 2, 1, GO. Before the first beat,
   * three red lamps hold the grid; all five illuminate with the red cue.
   * The last second is amber; only a completed countdown is green. */
  public StartLightSignal signal() {
    return switch(number()) {
      case 3 -> new StartLightSignal(StartLightSignal.Aspect.RED, 3);
      case 2 -> new StartLightSignal(StartLightSignal.Aspect.RED, StartLightSignal.LAMP_COUNT);
      case 1 -> new StartLightSignal(StartLightSignal.Aspect.AMBER, StartLightSignal.LAMP_COUNT);
      default -> new StartLightSignal(StartLightSignal.Aspect.GREEN, StartLightSignal.LAMP_COUNT);
    };
  }
  public void waitAtStart(double seconds){
    if(!Double.isFinite(seconds)||seconds<0)throw new IllegalArgumentException("Invalid time");
    remaining=Math.max(0,remaining-seconds);
  }
  public void reset(){remaining=SECONDS;}
}
