package com.davidpe.overdriverally.domain.track;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Immutable, renderer-independent night lighting plan. No light is a collision obstacle. */
public final class CircuitLighting {
  public enum Kind { ROAD, PIT, VISITOR, BUILDING }

  /** Light pool center and fixture position are distinct (a projecting floodlight, for example). */
  public record Light(Kind kind, TrackPoint center, TrackPoint emitter, TrackPoint poleBase,
      float radius) {
    public Light {
      Objects.requireNonNull(kind);
      Objects.requireNonNull(center);
      Objects.requireNonNull(emitter);
      Objects.requireNonNull(poleBase);
      if (!Float.isFinite(radius) || radius <= 0) throw new IllegalArgumentException("Invalid light radius");
    }
    public boolean hasPole() { return !poleBase.equals(emitter); }
  }

  /** Tunable per layout, independent from day/night selection and from competition rules. */
  public record Profile(float poleSpacing, float roadRadius, float pitRadius,
      float visitorRadius, boolean visitorPrecincts) {
    public Profile(float poleSpacing,float roadRadius,float pitRadius,float visitorRadius) {
      this(poleSpacing,roadRadius,pitRadius,visitorRadius,false);
    }
    public static final Profile STANDARD = new Profile(330f, 275f, 245f, 145f);
    public Profile {
      if (!positive(poleSpacing)||!positive(roadRadius)||!positive(pitRadius)||!positive(visitorRadius))
        throw new IllegalArgumentException("Invalid lighting profile");
    }
    private static boolean positive(float value) { return Float.isFinite(value)&&value>0; }
  }

  private CircuitLighting() {}

  public static List<Light> plan(TrackDefinition circuit, List<CircuitScenery.Zone> zones,
      List<SceneryPlacement> furniture) {
    return plan(circuit, zones, furniture, circuit.lightingProfile());
  }

  public static List<Light> plan(TrackDefinition circuit, List<CircuitScenery.Zone> zones,
      List<SceneryPlacement> furniture, Profile profile) {
    Objects.requireNonNull(circuit);
    Objects.requireNonNull(profile);
    var track=circuit.track();
    var surface=new TrackSurface(track,circuit.runoff().sand(),circuit.pitLane());
    List<Light> result=new ArrayList<>();
    int count=Math.max(2,(int)Math.ceil(track.centerlineLength()/profile.poleSpacing()));
    for(int i=0;i<count;i++) {
      float progress=(i+.5f)*track.centerlineLength()/count;
      TrackPoint center=track.pointAt(progress), tangent=track.tangentAt(progress);
      float side=i%2==0?1f:-1f;
      // Pole bases must be outside asphalt/kerbs/pit lane. Prefer the alternating side, but
      // switch when a parallel pit lane occupies the shoulder. Pool remains centered on road.
      for(int attempt=0;attempt<2;attempt++,side=-side) {
        float lateral=side*(track.halfWidth()+32);
        var pole=offset(center,tangent,lateral);
        var emitter=offset(center,tangent,lateral-side*29);
        if(surface.isAsphaltLike(pole.x(),pole.y())||surface.isPitLane(pole.x(),pole.y())) continue;
        result.add(new Light(Kind.ROAD,center,emitter,pole,profile.roadRadius()));
        break;
      }
    }
    // Light the actual apron/circulation from the building positions; no pit lane means no pit lamps.
    var lane=circuit.pitLane();
    for(var building:lane.buildings()) {
      int nearest=0;
      float best=Float.POSITIVE_INFINITY;
      for(int i=0;i<lane.sampleCount();i++) {
        float distance=(float)Math.hypot(lane.centreXAt(i)-building.centerX(),lane.centreYAt(i)-building.centerY());
        if(distance<best) { best=distance; nearest=i; }
      }
      var center=new TrackPoint(lane.centreXAt(nearest),lane.centreYAt(nearest));
      var emitter=new TrackPoint((center.x()+building.centerX())*.5f,(center.y()+building.centerY())*.5f);
      result.add(new Light(Kind.PIT,center,emitter,emitter,profile.pitRadius()));
    }
    // Sparse training occupancy doesn't affect the fixtures. A future competition may reuse them.
    for(var zone:zones) {
      int lamps=zone.kind()==CircuitScenery.ZoneKind.PARKING?2:1;
      for(int i=0;i<lamps;i++) {
        float along=lamps==1?0:(i==0?-.3f:.3f)*zone.width();
        TrackPoint base=zone.point(along,-zone.height()/2+12);
        TrackPoint center=zone.point(along,0);
        result.add(new Light(Kind.VISITOR,center,base,base,profile.visitorRadius()));
      }
    }
    for(var item:furniture) if(item.kind()==SceneryPlacement.Kind.BUILDING || item.kind()==SceneryPlacement.Kind.INDUSTRIAL_HALL || item.kind()==SceneryPlacement.Kind.URBAN_HOUSE || item.kind()==SceneryPlacement.Kind.URBAN_LANDMARK || item.kind()==SceneryPlacement.Kind.URBAN_COMMERCIAL || item.kind()==SceneryPlacement.Kind.URBAN_INDUSTRIAL_CUSTOM || item.kind()==SceneryPlacement.Kind.URBAN_CORNER
        ||item.kind()==SceneryPlacement.Kind.GRANDSTAND) {
      var p=new TrackPoint(item.center().x(),item.center().y()-item.height()/2);
      result.add(new Light(Kind.BUILDING,item.center(),p,p,profile.visitorRadius()*1.25f));
    }
    if (profile.visitorPrecincts()) {
      // Public concourses and roof-side lighting are visual and independent of occupancy.
      for (var stand : circuit.grandstands()) if (stand instanceof StraightGrandstand s) {
        double heading=Math.toRadians(s.headingDegrees());
        float fx=(float)Math.sin(heading), fy=(float)Math.cos(heading);
        for (float fraction : new float[]{-.33f,0,.33f}) {
          var p=new TrackPoint(s.centerX()+fx*s.length()*fraction,s.centerY()+fy*s.length()*fraction);
          result.add(new Light(Kind.VISITOR,p,p,p,profile.visitorRadius()*1.25f));
        }
      }
      for (var ground:circuit.sceneryConfiguration().landscape().ground()) {
        if (ground.kind()==CircuitLandscape.GroundKind.ACCESS) {
          for (int i=1;i<ground.points().size();i++) {
            var a=ground.points().get(i-1);var b=ground.points().get(i);
            int steps=Math.max(1,(int)Math.ceil(Math.hypot(b.x()-a.x(),b.y()-a.y())/380));
            for(int j=0;j<steps;j++) {
              float f=(j+.5f)/steps;
              var p=new TrackPoint(a.x()+(b.x()-a.x())*f,a.y()+(b.y()-a.y())*f);
              result.add(new Light(Kind.VISITOR,p,p,p,profile.visitorRadius()*.65f));
            }
          }
        } else if (ground.kind()==CircuitLandscape.GroundKind.PARK) {
          var box=ground.bounds();
          var p=new TrackPoint(box.centerX(),box.centerY());
          result.add(new Light(Kind.VISITOR,p,p,p,profile.visitorRadius()*1.35f));
        }
      }
    }
    return List.copyOf(result);
  }

  private static TrackPoint offset(TrackPoint p,TrackPoint tangent,float lateral) {
    return new TrackPoint(p.x()+tangent.y()*lateral,p.y()-tangent.x()*lateral);
  }
}
