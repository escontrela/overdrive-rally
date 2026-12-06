package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** OVE-110: pure projection math shared by every elevated object's ground shadow. */
class ProjectedShadowStyleTest {

    private static final ProjectedShadowStyle STYLE = new ProjectedShadowStyle(
            0.8f, 0.1f, 8f, 1f, -2f, 0.2f, -0.1f, 0.4f, 1f / 200f, 0.6f,
            0.02f, 0.03f, 0.04f);

    @Test
    void sizeGrowsWithHeightAndIsCapped() {
        float ground = STYLE.sizeFor(20f, 0f);
        float low = STYLE.sizeFor(20f, 20f);
        float high = STYLE.sizeFor(20f, 60f);
        float capped = STYLE.sizeFor(20f, 500f);
        assertEquals(16f, ground, 1e-5f);
        assertTrue(low > ground);
        assertTrue(high > low);
        assertEquals(ground + 8f, capped, 1e-5f, "growth stops at maxSizeGrowth");
    }

    @Test
    void alphaFadesWithHeightAndStaysPositive() {
        assertEquals(0.4f, STYLE.alphaFor(0f), 1e-6f);
        assertTrue(STYLE.alphaFor(50f) < STYLE.alphaFor(0f));
        assertEquals(0.4f * 0.4f, STYLE.alphaFor(10_000f), 1e-6f,
                "maxAlphaLoss bounds the fade");
    }

    @Test
    void offsetMovesAlongTheFixedLightDirectionWithHeight() {
        assertEquals(1f, STYLE.offsetXFor(0f), 1e-6f);
        assertEquals(-2f, STYLE.offsetYFor(0f), 1e-6f);
        assertEquals(1f + 0.2f * 50f, STYLE.offsetXFor(50f), 1e-6f);
        assertEquals(-2f - 0.1f * 50f, STYLE.offsetYFor(50f), 1e-6f);
    }

    @Test
    void invalidParametersAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectedShadowStyle(1f, 0f, 0f, 0f, 0f, 0f, 0f,
                        1.2f, 0f, 0f, 0f, 0f, 0f));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectedShadowStyle(-1f, 0f, 0f, 0f, 0f, 0f, 0f,
                        0.5f, 0f, 0f, 0f, 0f, 0f));
        assertThrows(IllegalArgumentException.class,
                () -> new ProjectedShadowStyle(1f, 0f, 0f, 0f, 0f, 0f, 0f,
                        0.5f, 0f, 1.5f, 0f, 0f, 0f));
    }
}
