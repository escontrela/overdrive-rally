package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.davidpe.overdriverally.domain.race.TimeOfDay;
import java.util.Objects;

/** Artistic coefficients for the world-only 2D light pipeline, independent of circuit and gameplay. */
public record VisualLightingProfile(float contrast, float saturation, float shadowCool,
        float highlightWarm, float foliageScatter, float contactOpacity, float atmosphere, float filmGrain, float sunShadowOpacity, float bloomIntensity) {

    private static final VisualLightingProfile DAY =
            new VisualLightingProfile(1.09f, 1.07f, .046f, .055f, .35f, .47f, 0f, .012f, .33f, .22f);
    private static final VisualLightingProfile NIGHT =
            new VisualLightingProfile(1.035f, 1.10f, .028f, .024f, .12f, .35f, .26f, .009f, 0f, .80f);

    public static VisualLightingProfile forTime(TimeOfDay time) {
        return Objects.requireNonNull(time) == TimeOfDay.NIGHT ? NIGHT : DAY;
    }
}
