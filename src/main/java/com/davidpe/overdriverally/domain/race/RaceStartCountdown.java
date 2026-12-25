package com.davidpe.overdriverally.domain.race;

/** Shared simulation-time start signal. No vehicle may advance while this clock is running. */
public final class RaceStartCountdown {
  public static final double SECONDS=3.0;
  private static final double EPSILON=1e-9;
  private double remaining=SECONDS;
  public boolean starting(){return remaining>EPSILON;}
  public int number(){return (int)Math.ceil(remaining-EPSILON);}
  public void waitAtStart(double seconds){
    if(!Double.isFinite(seconds)||seconds<0)throw new IllegalArgumentException("Invalid time");
    remaining=Math.max(0,remaining-seconds);
  }
  public void reset(){remaining=SECONDS;}
}
