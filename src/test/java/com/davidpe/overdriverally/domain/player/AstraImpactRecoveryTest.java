package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class AstraImpactRecoveryTest {
  private static final float H=1f/120;
  @Test void stabilityControlDoesNotErasePostImpactSlideAndRotation() {
    for(boolean assisted:new boolean[]{true,false}) {
      var car=new Astra(0,0);
      car.setVelocity(0,650);
      car.applyRigidImpact(170,610,2.4f);
      var inputs=new DrivingActions(.4f,0,0,false,assisted);
      car.advance(inputs,H);
      assertTrue(car.x()>1,"lateral displacement on first physics tick");
      assertTrue(car.y()>4,"inertia persists longitudinally");
      assertTrue(car.yawRateRadPerSecond()>1.5,"actual yaw remains in both driving modes");
      assertTrue(car.headingDegrees()>.5);
      assertFalse(car.reverseEngaged());
      for(int i=0;i<30;i++)car.advance(inputs,H);
      assertTrue(car.x()>10,"slide persists across multiple ticks");
      assertTrue(car.headingDegrees()>3,"impact rotates actual pose");
      assertTrue(Float.isFinite(car.speed()));
      car.resetDynamics();
      assertEquals(0,car.yawRateRadPerSecond());
    }
  }

  @Test void strongImpactRotatesChassisEvenWithOppositeFullSteering() {
    for (boolean assisted : new boolean[]{true,false}) {
      float neutralHeading = 0f;
      for (float steering : new float[]{0f,-1f,1f}) {
        var car = new Astra(0,0);
        car.setVelocity(0,650);
        // Same initial resolved world velocity and angular speed as a hard oblique impact.
        car.applyRigidImpact(170,610,4.9f);
        var actions = new DrivingActions(.4f,0,steering,false,assisted);
        for (int i=0;i<30;i++) car.advance(actions,H);
        assertTrue(car.headingDegrees()>60, "chassis rotates over 60 degrees in 250 ms");
        assertTrue(car.yawRateRadPerSecond()>3.8, "wheel alignment must not absorb the impact");
        assertTrue(car.yawRateRadPerSecond()<4.9, "angular response dissipates rather than injecting energy");
        if (steering == 0) neutralHeading = car.headingDegrees();
        else assertEquals(neutralHeading,car.headingDegrees(),2.0,
            "steering has little authority during the initial ballistic slide");
      }
    }
  }

  @Test void resetClearsImpactRecoveryWithoutChangingNormalDriving() {
    var a=new Astra(0,0);var b=new Astra(0,0);
    a.applyRigidImpact(150,0,2);a.resetDynamics();a.setVelocity(0,0);
    var inputs=new DrivingActions(.7f,0,.2f,false,true);
    for(int i=0;i<240;i++){a.advance(inputs,H);b.advance(inputs,H);}
    assertEquals(a.snapshot(),b.snapshot());
  }
}
