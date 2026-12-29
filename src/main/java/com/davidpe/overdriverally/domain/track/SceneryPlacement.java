package com.davidpe.overdriverally.domain.track;

import com.davidpe.overdriverally.domain.collision.Aabb;
import java.util.Objects;

/** Immutable visual-only world furniture. Deliberately not a TrackObstacle. */
public record SceneryPlacement(Kind kind, TrackPoint center, float rotationDegrees, float width,
        float height, int variant) {
    public enum Kind {
        PARKING, CARAVAN, VAN, AWNING, CAR, SUV, SPECTATOR, TABLE,
        TERRACE, BAR_KIOSK, PARASOL, PATIO_TABLE, BUILDING, GRANDSTAND, INDUSTRIAL_HALL, URBAN_HOUSE, URBAN_LANDMARK, TRUCK, URBAN_COMMERCIAL, URBAN_INDUSTRIAL_CUSTOM, URBAN_CORNER
    }

    public SceneryPlacement {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(center);
        if (!Float.isFinite(rotationDegrees) || !Float.isFinite(width)
                || !Float.isFinite(height) || width <= 0 || height <= 0 || variant < 0 || variant > 3) {
            throw new IllegalArgumentException("Invalid scenery placement");
        }
    }

    /** Conservative rotated sprite bounds (including its baked shadow), used for culling. */
    public Aabb bounds() {
        double angle = Math.toRadians(rotationDegrees);
        float x = (float) (Math.abs(Math.cos(angle)) * width + Math.abs(Math.sin(angle)) * height) / 2f;
        float y = (float) (Math.abs(Math.sin(angle)) * width + Math.abs(Math.cos(angle)) * height) / 2f;
        return new Aabb(center.x() - x, center.y() - y, center.x() + x, center.y() + y);
    }
}
