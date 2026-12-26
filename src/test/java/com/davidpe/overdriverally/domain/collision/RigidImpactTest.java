package com.davidpe.overdriverally.domain.collision;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.util.List;

class RigidImpactTest {
  private static final CollisionSolver.BodyShape CAR=new CollisionSolver.BodyShape(32,17);
  private static final ObstacleMaterial CAR_CONTACT=new ObstacleMaterial(.30f,.18f);
  private static final float MASS=1150;
  private static final CollisionSolver SOLVER=new CollisionSolver();
  private static RigidImpact.Body car(float x,float y,float yaw) {
    return RigidImpact.Body.rectangular(new RigidImpact.Velocity(x,y,yaw),MASS,CAR,com.davidpe.overdriverally.domain.player.DrivingTuning.VEHICLE_CONTACT_INERTIA_MULTIPLIER);
  }
  private static double energy(RigidImpact.Body b,RigidImpact.Velocity v) {
    return .5*(v.x()*v.x()+v.y()*v.y())/b.inverseMass()+.5*v.yaw()*v.yaw()/b.inverseInertia();
  }

  @Test void frontalImpactIsSymmetricAndScalesWithClosingSpeed() {
    var a=car(100,0,0); var b=car(-100,0,0);
    var hit=RigidImpact.resolve(a,b,-1,0,32,0,-32,0,CAR_CONTACT);
    assertTrue(hit.impulseApplied());
    assertEquals(-30,hit.a().x(),.001);assertEquals(30,hit.b().x(),.001);
    assertEquals(0,hit.a().yaw(),.00001);assertEquals(0,hit.b().yaw(),.00001);
    var fast=RigidImpact.resolve(car(200,0,0),car(-200,0,0),-1,0,32,0,-32,0,CAR_CONTACT);
    assertEquals(hit.normalImpulse()*2,fast.normalImpulse(),.1);
  }

  @Test void rearEndPushesSlowerCarWithoutInvertingBoth() {
    var hit=RigidImpact.resolve(car(170,0,0),car(70,0,0),-1,0,32,0,-32,0,CAR_CONTACT);
    assertEquals(105,hit.a().x(),.001);assertEquals(135,hit.b().x(),.001);
  }

  @Test void eccentricObliqueHitTransfersLinearAndAngularMomentumWithoutCreatingEnergy() {
    var a=car(180,700,.1f);var b=car(-30,730,-.1f);
    var hit=RigidImpact.resolve(a,b,-1,0,17,20,-17,-10,CAR_CONTACT);
    assertTrue(hit.impulseApplied());assertTrue(hit.a().x()<180);assertTrue(hit.b().x()>-30);
    assertNotEquals(a.velocity().yaw(),hit.a().yaw());assertNotEquals(b.velocity().yaw(),hit.b().yaw());
    assertEquals(a.velocity().x()+b.velocity().x(),hit.a().x()+hit.b().x(),.001);
    assertEquals(a.velocity().y()+b.velocity().y(),hit.a().y()+hit.b().y(),.001);
    assertTrue(energy(a,hit.a())+energy(b,hit.b())<energy(a,a.velocity())+energy(b,b.velocity()));
  }

  @Test void separatingOrRestingPairGetsNoSpuriousBounce() {
    var a=car(-20,80,0);var b=car(20,80,0);
    var separate=RigidImpact.resolve(a,b,-1,0,17,0,-17,0,CAR_CONTACT);
    assertFalse(separate.impulseApplied());assertEquals(a.velocity(),separate.a());
    var slow=RigidImpact.resolve(car(1,0,0),car(-1,0,0),-1,0,17,0,-17,0,CAR_CONTACT);
    assertEquals(0,slow.a().x(),.001);assertEquals(0,slow.b().x(),.001);
  }

  @Test void actualSweptSideContactUsesBothCandidatesAndOffsetYaw() {
    var hit=SOLVER.resolveRigidPair(new CollisionSolver.Pose(-36,18,0),new CollisionSolver.Pose(-32,24,0),
        car(480,720,0),CAR,new CollisionSolver.Pose(0,0,0),new CollisionSolver.Pose(0,6,0),
        car(0,720,0),CAR,CAR_CONTACT,false);
    assertNotNull(hit);assertTrue(hit.response().impulseApplied());
    assertTrue(hit.timeFraction()>0&&hit.timeFraction()<1);
    assertTrue(hit.response().a().x()<480&&hit.response().b().x()>0);
    assertTrue(Math.abs(hit.response().a().yaw())>.1);
    assertTrue(Math.abs(hit.response().b().yaw())>.1);
    assertFalse(SOLVER.overlaps(hit.contactA(),CAR,hit.contactB(),CAR));
  }

  @Test void eccentricWallHitUsesSameRigidImpulseAndKeepsTangentialTravel() {
    var wall=StaticObstacle.rectangle("wall",new ObstacleMaterial(.24f,.1f),0,0,0,500,2);
    var a=car(500,500,0);
    var start=new CollisionSolver.Pose(-40,-20,35);
    var end=new CollisionSolver.Pose(-30,-10,35);
    var hit=SOLVER.resolveRigidStatics(start,end,CAR,a,CAR_CONTACT,List.of(wall),.02f);
    assertTrue(hit.motion().collided());assertTrue(hit.impulseApplied());
    assertTrue(hit.motion().velocityX()<500);
    assertTrue(Math.abs(hit.yaw())>.1);
    var v=new RigidImpact.Velocity(hit.motion().velocityX(),hit.motion().velocityY(),hit.yaw());
    assertTrue(energy(a,v)<energy(a,a.velocity()));
    assertFalse(SOLVER.overlaps(hit.motion().pose(),CAR,wall));
  }

  @Test void rotationAloneCanProduceWallContactWithoutPenetration() {
    var wall=StaticObstacle.rectangle("wall",new ObstacleMaterial(.20f,.2f),0,0,0,500,2);
    var a=car(0,0,16);
    var start=new CollisionSolver.Pose(-25,0,0);
    var end=new CollisionSolver.Pose(-25,0,35);
    var hit=SOLVER.resolveRigidStatics(start,end,CAR,a,CAR_CONTACT,List.of(wall),.04f);
    assertTrue(hit.motion().collided());assertTrue(hit.impulseApplied());
    assertTrue(Math.abs(hit.yaw())<Math.abs(a.velocity().yaw()));
    assertFalse(SOLVER.overlaps(hit.motion().pose(),CAR,wall));
  }

  @Test void randomizedContactImpulsesConserveLinearMomentumAndDoNotCreateEnergy() {
    var rng=new java.util.SplittableRandom(214);
    for(int i=0;i<1000;i++) {
      var a=car(rng.nextFloat()*1500-750,rng.nextFloat()*1500-750,rng.nextFloat()*6-3);
      var b=car(rng.nextFloat()*1500-750,rng.nextFloat()*1500-750,rng.nextFloat()*6-3);
      float angle=rng.nextFloat()*6.283185f,nx=(float)Math.cos(angle),ny=(float)Math.sin(angle);
      var hit=RigidImpact.resolve(a,b,nx,ny,rng.nextFloat()*40-20,rng.nextFloat()*60-30,
          rng.nextFloat()*40-20,rng.nextFloat()*60-30,CAR_CONTACT);
      assertEquals(a.velocity().x()+b.velocity().x(),hit.a().x()+hit.b().x(),.001);
      assertEquals(a.velocity().y()+b.velocity().y(),hit.a().y()+hit.b().y(),.001);
      double before=energy(a,a.velocity())+energy(b,b.velocity());
      double after=energy(a,hit.a())+energy(b,hit.b());
      assertTrue(after<=before+before*1e-6+1,"energy growth at case "+i);
    }
  }

  @Test void allProductionSolidMaterialsReflectAHighSpeedCentreContact() {
    var roadMaterials=List.of(
        com.davidpe.overdriverally.domain.track.GuardBarrier.MATERIAL,
        com.davidpe.overdriverally.domain.track.PitBuilding.MATERIAL,
        com.davidpe.overdriverally.domain.track.PracticeTrackGrandstands.MATERIAL,
        com.davidpe.overdriverally.domain.track.PitSeparationBlock.MATERIAL,
        com.davidpe.overdriverally.domain.track.TreePlacement.MATERIAL,
        com.davidpe.overdriverally.domain.track.ControlTowerPlacement.MATERIAL);
    var chassis = new ObstacleMaterial(
        com.davidpe.overdriverally.domain.player.DrivingTuning.VEHICLE_CONTACT_RESTITUTION,
        com.davidpe.overdriverally.domain.player.DrivingTuning.VEHICLE_CONTACT_FRICTION);
    for(var actual:roadMaterials) {
      // The material comes from real track obstacles; a controlled centred wall isolates
      // material physics from curved/chunked geometry, which integration tests cover.
      var wall=StaticObstacle.rectangle("solid",actual,0,0,0,500,2);
      var start=new CollisionSolver.Pose(-44,0,90);
      var end=new CollisionSolver.Pose(-28,0,90);
      var hit=SOLVER.resolveRigidStatics(start,end,CAR,car(800,0,0),chassis,List.of(wall),.02f);
      assertTrue(hit.impulseApplied());
      assertEquals(-800*chassis.mixedWith(actual).restitution(),hit.motion().velocityX(),.05);
      assertEquals(0,hit.yaw(),.001,"centred hit must not invent yaw");
      assertFalse(SOLVER.overlaps(hit.motion().pose(),CAR,wall));
      assertTrue(hit.motion().pose().x()< -33.01f);
    }
  }
}
