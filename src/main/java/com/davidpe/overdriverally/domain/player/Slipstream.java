package com.davidpe.overdriverally.domain.player;

import com.davidpe.overdriverally.domain.track.TrackDistanceScale;
import java.util.List;
import java.util.Objects;

/**
 * Per-participant aerodynamic assistance. A session supplies the simultaneous, read-only vehicle
 * observations; the controller owns only wake geometry and a time-based charge, not driver
 * actions, position, velocity, collision, gear, or timing. Any number of other vehicles can be
 * considered, but overlapping wakes never stack.
 */
public final class Slipstream {
  public static final float MAX_BONUS_KMH = 10f;
  public static final float MAX_BONUS_WORLD = MAX_BONUS_KMH / TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND;
  /** Arcade approximation of reduced high-speed aero resistance: modest extra motor demand. */
  public static final float MAX_FORWARD_FORCE_ASSIST = .18f;

  public record Config(float minCentreDistanceMetres, float maxCentreDistanceMetres,
      float lateralToleranceMetres, float minimumSpeedKmh, float buildSeconds, float releaseSeconds) {
    public static final Config STANDARD = new Config(4.8f,18f,1.6f,60f,1.8f,12f);
    public Config {
      if (!positive(minCentreDistanceMetres)||!positive(maxCentreDistanceMetres)
          ||maxCentreDistanceMetres<=minCentreDistanceMetres||!positive(lateralToleranceMetres)
          ||!positive(minimumSpeedKmh)||!positive(buildSeconds)||!positive(releaseSeconds))
        throw new IllegalArgumentException("Invalid slipstream configuration");
    }
    private static boolean positive(float f) {return Float.isFinite(f)&&f>0;}
  }

  /** No ghost, pit-waiting car or other ineligible participant may be offered as a lead. */
  public record Vehicle(Astra.Snapshot pose, boolean mainRoadEligible) {
    public Vehicle { Objects.requireNonNull(pose); }
  }
  public record Snapshot(float charge, boolean inWake) {
    public static final Snapshot NONE = new Snapshot(0f,false);
    public Snapshot {
      requireCharge(charge);
    }
    /** Available additional forward speed ceiling, not a velocity injection. */
    public float bonusKmh() { return charge * MAX_BONUS_KMH; }
    public float bonusWorldSpeed() { return charge * MAX_BONUS_WORLD; }
  }

  private static final float HEADING_ALIGNMENT=(float)Math.cos(Math.toRadians(20));
  private static final float MAX_CLOSING_SPEED=35f/TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND;
  private final Config config;
  private final float minDistance,maxDistance,maxLateral,minSpeed;
  private float charge;
  private boolean inWake;

  public Slipstream() { this(Config.STANDARD); }
  public Slipstream(Config config) {
    this.config=Objects.requireNonNull(config);
    minDistance=TrackDistanceScale.metresToWorldUnits(config.minCentreDistanceMetres());
    maxDistance=TrackDistanceScale.metresToWorldUnits(config.maxCentreDistanceMetres());
    maxLateral=TrackDistanceScale.metresToWorldUnits(config.lateralToleranceMetres());
    minSpeed=config.minimumSpeedKmh()/TrackDistanceScale.KMH_PER_WORLD_UNIT_PER_SECOND;
  }

  public Snapshot snapshot() { return charge==0&&!inWake?Snapshot.NONE:new Snapshot(charge,inWake); }
  public float charge() { return charge; }
  public void reset() { charge=0; inWake=false; }

  public void step(Vehicle follower, List<Vehicle> others, float seconds) {
    Objects.requireNonNull(follower);
    Objects.requireNonNull(others);
    if(!Float.isFinite(seconds)||seconds<0) throw new IllegalArgumentException("Invalid slipstream delta");
    if(seconds==0) return;
    if(!eligible(follower)) {
      // No assist on grass, in boxes, at rest, in R, or while sliding/handbraking.
      reset();
      return;
    }
    inWake=false;
    for(var lead:others) {
      if(lead!=follower && inWake(follower,lead)) {inWake=true;break;}
    }
    // Linear simulated-time accumulation and smooth release allow the driver to pull out and pass.
    charge=inWake?Math.min(1f,charge+seconds/config.buildSeconds()):
        Math.max(0f,charge-seconds/config.releaseSeconds());
  }

  private boolean eligible(Vehicle vehicle) {
    var p=vehicle.pose();
    return vehicle.mainRoadEligible()&&!p.reverseEngaged()&&!p.handbrakeHeld()
        &&p.longitudinalSpeed()>=minSpeed
        &&Math.abs(p.lateralSpeed())<=p.longitudinalSpeed()*.28f;
  }

  private boolean inWake(Vehicle follower,Vehicle lead) {
    if(!eligible(lead))return false;
    var a=follower.pose();var b=lead.pose();
    if(a.forwardX()*b.forwardX()+a.forwardY()*b.forwardY()<HEADING_ALIGNMENT)return false;
    float dx=b.x()-a.x(),dy=b.y()-a.y();
    float ahead=dx*a.forwardX()+dy*a.forwardY();
    float lateral=dx*a.rightX()+dy*a.rightY();
    float leadAxis=dx*b.forwardX()+dy*b.forwardY();
    float leadSide=dx*b.rightX()+dy*b.rightY();
    return ahead>=minDistance&&ahead<=maxDistance&&leadAxis>=minDistance&&leadAxis<=maxDistance
        &&Math.abs(lateral)<=maxLateral&&Math.abs(leadSide)<=maxLateral
        &&a.longitudinalSpeed()-b.longitudinalSpeed()<=MAX_CLOSING_SPEED;
  }

  /** Shared powertrain input validation; original surface ceilings still own grass and sand. */
  static void requireCharge(float value) {
    if(!Float.isFinite(value)||value<0||value>1)throw new IllegalArgumentException("slipstream charge must be in [0,1]");
  }

  static float effectiveCeiling(float surfaceCeiling,float charge) {
    return surfaceCeiling + charge*MAX_BONUS_WORLD;
  }

  static float forwardForceMultiplier(float charge) {
    return 1f + charge*MAX_FORWARD_FORCE_ASSIST;
  }
}
