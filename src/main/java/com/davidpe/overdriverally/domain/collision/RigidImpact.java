package com.davidpe.overdriverally.domain.collision;

/**
 * Two-dimensional rigid-body impulse at one contact point. Coordinates are world units;
 * angular velocity is clockwise radians/second, as in the driving model.
 * Infinite-mass surfaces use inverse mass/inertia zero. Position projection is deliberately
 * outside this calculation: penetration never creates kinetic energy.
 */
public final class RigidImpact {
  private RigidImpact() {}

  public record Velocity(float x, float y, float yaw) {
    public Velocity {
      if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(yaw))
        throw new IllegalArgumentException("rigid velocity must be finite");
    }
  }

  public record Body(Velocity velocity, float inverseMass, float inverseInertia) {
    public Body {
      if (velocity == null || !Float.isFinite(inverseMass) || inverseMass < 0f
          || !Float.isFinite(inverseInertia) || inverseInertia < 0f)
        throw new IllegalArgumentException("invalid rigid body");
    }
    public static Body rectangular(Velocity v, float mass, CollisionSolver.BodyShape shape,
        float inertiaMultiplier) {
      if (!Float.isFinite(mass) || !Float.isFinite(inertiaMultiplier) || !(mass > 0) || !(inertiaMultiplier > 0))
        throw new IllegalArgumentException("mass and inertia multiplier must be positive");
      float inertia = mass * (shape.halfLength() * shape.halfLength()
          + shape.halfWidth() * shape.halfWidth()) * inertiaMultiplier / 3f;
      return new Body(v, 1f / mass, 1f / inertia);
    }
    /** Constrained rotational degree of freedom: the same impulse law, with an
     * infinite yaw inertia for objects whose orientation/toppling is owned separately. */
    public static Body translational(float x, float y, float inverseMass) {
      return new Body(new Velocity(x,y,0),inverseMass,0);
    }
    public static Body fixed() { return new Body(new Velocity(0, 0, 0), 0, 0); }
  }

  public record Result(Velocity a, Velocity b, float normalImpulse) {
    public boolean impulseApplied() { return normalImpulse > 0f; }
  }

  /**
   * n points from B toward A; ra and rb are contact offsets from the centres.
   * Equal/opposite linear impulses and lever-arm moments conserve momentum during
   * the contact. Restitution acts on closing normal contact-point velocity only.
   */
  public static Result resolve(Body a, Body b, float nx, float ny,
      float rax, float ray, float rbx, float rby, ObstacleMaterial material) {
    Velocity va = a.velocity(), vb = b.velocity();
    float rnA = moment(rax, ray, nx, ny), rnB = moment(rbx, rby, nx, ny);
    float normal = relative(va, vb, rax, ray, rbx, rby, nx, ny);
    float k = a.inverseMass() + b.inverseMass()
        + rnA * rnA * a.inverseInertia() + rnB * rnB * b.inverseInertia();
    if (normal >= 0f || k <= 0f) return new Result(va, vb, 0);
    // Resting or crawling contact has a nearly inelastic response, while a genuine
    // racing-speed hit receives the authored restitution. This avoids repeated bouncing
    // when two cars are parked or gently touching while preserving a stronger impact.
    float severity = clamp((-normal - CollisionSolver.REST_NORMAL_SPEED) / (80f - CollisionSolver.REST_NORMAL_SPEED), 0f, 1f);
    float e = material.restitution() * severity * severity * (3f - 2f * severity);
    float j = -(1f + e) * normal / k;
    va = apply(a, va, rax, ray, nx * j, ny * j);
    vb = apply(b, vb, rbx, rby, -nx * j, -ny * j);

    // Normal/tangent coupling can otherwise undo separating motion at a corner.
    // Use maximum dissipative Coulomb friction and cap it so it cannot make
    // the just-resolved normal close again.
    float tx = -ny, ty = nx;
    float rtA = moment(rax, ray, tx, ty), rtB = moment(rbx, rby, tx, ty);
    float kt = a.inverseMass() + b.inverseMass()
        + rtA * rtA * a.inverseInertia() + rtB * rtB * b.inverseInertia();
    if (kt > 0f) {
      float tangent = relative(va, vb, rax, ray, rbx, rby, tx, ty);
      float jt = clamp(-tangent / kt, -material.friction() * j, material.friction() * j);
      float coupling = rnA * rtA * a.inverseInertia() + rnB * rtB * b.inverseInertia();
      float separating = Math.max(0, relative(va, vb, rax, ray, rbx, rby, nx, ny));
      if (coupling * jt < -separating) jt = -separating / coupling;
      va = apply(a, va, rax, ray, tx * jt, ty * jt);
      vb = apply(b, vb, rbx, rby, -tx * jt, -ty * jt);
    }
    return new Result(va, vb, j);
  }

  private static float moment(float rx, float ry, float x, float y) {
    return ry * x - rx * y;
  }
  private static float relative(Velocity a, Velocity b, float rax, float ray, float rbx,
      float rby, float x, float y) {
    return (a.x() + a.yaw() * ray - b.x() - b.yaw() * rby) * x
        + (a.y() - a.yaw() * rax - b.y() + b.yaw() * rbx) * y;
  }
  private static Velocity apply(Body body, Velocity v, float rx, float ry, float jx, float jy) {
    return new Velocity(v.x() + jx * body.inverseMass(), v.y() + jy * body.inverseMass(),
        v.yaw() + moment(rx, ry, jx, jy) * body.inverseInertia());
  }
  private static float clamp(float x, float min, float max) {
    return Math.max(min, Math.min(max, x));
  }
}
