package com.davidpe.overdriverally.application.garage;

import com.davidpe.overdriverally.domain.player.DrivingTuning;
import com.davidpe.overdriverally.domain.player.EngineTransmission;
import com.davidpe.overdriverally.domain.track.TrackDistanceScale;
import java.util.Locale;

/**
 * Shared in-game performance shown on every Workshop technical sheet (OVE-173, criteria 7-8).
 *
 * <p>Both cars reuse the exact Stage 1 simulation, so these values are derived once from the
 * simulation constants instead of being duplicated per car: top speed is the HUD conversion of
 * {@link DrivingTuning#MAX_ENGINE_SPEED} (909.1 u/s at 0.22 km/h per u/s reads 200 km/h) and the
 * forward-gear count is {@link EngineTransmission#GEAR_COUNT}.
 *
 * <p><b>0-100 km/h measurement.</b> {@link #ZERO_TO_100_SECONDS} was measured with a
 * deterministic trial of the production simulation: {@code Stage1Session} on
 * {@code TrackDefinition.FIRST_CIRCUIT} at spawn (asphalt fraction 1.0 on the meta straight),
 * full throttle, straight steering, sport mode (stabilityControl off), fixed 1/120 s steps and
 * the automatic transmission inside {@code Astra}. The car reached 100/0.22 u/s at step 344,
 * i.e. 2.866667 s. The same trial through {@code Astra.advance} with asphalt defaults gives the
 * identical step. Reuse this shared value while both cars keep the current tuning; the catalog
 * test re-runs the trial and fails if tuning changes move the result.
 */
public final class GamePerformance {

  /** HUD km/h at the shared asphalt motor ceiling. */
  public static final int TOP_SPEED_KMH = Math.round(
      DrivingTuning.MAX_ENGINE_SPEED * TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND);

  /** Forward gears of the shared automatic transmission. */
  public static final int FORWARD_GEARS = EngineTransmission.GEAR_COUNT;

  /** Measured 0-100 km/h time under the documented trial conditions above. */
  public static final float ZERO_TO_100_SECONDS = 2.866667f;

  private GamePerformance() {}

  public static String topSpeedText() {
    return TOP_SPEED_KMH + " km/h";
  }

  public static String zeroTo100Text() {
    return String.format(Locale.ROOT, "%.1f s", ZERO_TO_100_SECONDS);
  }
}
