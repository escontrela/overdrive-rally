package com.davidpe.overdriverally.domain.collision;

import java.util.List;

/**
 * Static obstacle contract consumed by the generic collision solver: a stable id, a surface
 * material and one or more convex world-space pieces. It knows nothing about grandstands, the
 * circuit or rendering; any rectangular or polygonal static object can implement it.
 */
public interface TrackObstacle {

    String id();

    ObstacleMaterial material();

    /** Immutable world-space convex pieces; adjacent pieces may share edges but must not gap. */
    List<ConvexPolygon> pieces();

    /** Cached world-space bounds of every piece. */
    Aabb bounds();

    /** Smallest piece thickness, used to bound continuous-collision substeps. */
    default float minimumThickness() {
        float minimum = Float.MAX_VALUE;
        for (ConvexPolygon piece : pieces()) {
            minimum = Math.min(minimum, piece.minimumWidth());
        }
        return minimum;
    }
}
