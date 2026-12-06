package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.TrackObstacle;

/**
 * Reusable empty grandstand module. The collision footprint and the renderer are derived from the
 * same authoritative dimensions: rows and aisles only describe how the stand is divided, never an
 * independent size.
 *
 * <p>Both variants expose a stable id, a surface material, the number of stepped rows and aisles
 * and the module depth. They are immutable and independent from LibGDX, the camera and the screen.
 */
public sealed interface Grandstand extends TrackObstacle
        permits StraightGrandstand, CurvedGrandstand {

    GrandstandKind kind();

    int rows();

    int aisles();

    /** Depth of the stand footprint from its inner edge to its outer edge, world units. */
    float depth();

    /** Clearance between the outer kerb edge and the inner footprint edge, world units. */
    float clearanceFromKerb();

    /** Track arc progress used to place this module, world units. */
    float progress();
}
