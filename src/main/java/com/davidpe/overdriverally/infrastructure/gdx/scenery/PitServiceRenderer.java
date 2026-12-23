package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.PitServiceSession;
import com.davidpe.overdriverally.application.TrackSession;

/** Small cached-resource-free top-down crew and service-cart drawing for active pit stalls. */
public final class PitServiceRenderer {
    private PitServiceRenderer() {}

    public static void render(ShapeRenderer shapes, OrthographicCamera camera,
            TrackSession.PitServiceRenderState[] states) {
        if (states == null || states.length == 0) return;
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (var state : states) {
            if (state.state() == PitServiceSession.State.WAITING
                    || state.state() == PitServiceSession.State.RELEASED) continue;
            float approach = switch (state.state()) {
                case APPROACHING -> 1f - state.phaseProgress();
                case RETIRING -> state.phaseProgress();
                default -> 0f;
            };
            float heading = (float) Math.toRadians(state.headingDegrees());
            float fx = (float) Math.sin(heading), fy = (float) Math.cos(heading);
            float rx = fy, ry = -fx;
            float distance = 37f + approach * 48f;
            mechanic(shapes, state.x() + fx * 10f + rx * distance,
                    state.y() + fy * 10f + ry * distance, new Color(0.96f, 0.39f, 0.08f, 1f));
            mechanic(shapes, state.x() - fx * 10f - rx * distance,
                    state.y() - fy * 10f - ry * distance, new Color(0.08f, 0.67f, 0.78f, 1f));
            mechanic(shapes, state.x() - fx * distance + rx * 22f,
                    state.y() - fy * distance + ry * 22f, new Color(0.94f, 0.78f, 0.14f, 1f));
            if (state.state() == PitServiceSession.State.SERVICE) {
                // Low wheeled tool trolley/jack sits outside the car footprint.
                float cartX = state.x() - fx * (distance + 17f);
                float cartY = state.y() - fy * (distance + 17f);
                shapes.setColor(0.19f, 0.22f, 0.25f, 1f);
                shapes.rect(cartX - 15f, cartY - 8f, 30f, 16f);
                shapes.setColor(0.86f, 0.87f, 0.82f, 1f);
                shapes.rect(cartX - 3f, cartY - 6f, 6f, 12f);
                shapes.setColor(0.06f, 0.07f, 0.08f, 1f);
                shapes.circle(cartX - 11f, cartY - 9f, 3f);
                shapes.circle(cartX + 11f, cartY - 9f, 3f);
            }
        }
        shapes.end();
    }

    private static void mechanic(ShapeRenderer shapes, float x, float y, Color suit) {
        // A high-contrast top-down worker silhouette: suit, boots, and bright safety helmet.
        shapes.setColor(0.09f, 0.1f, 0.12f, 1f);
        shapes.circle(x, y - 4f, 8f);
        shapes.setColor(suit);
        shapes.rect(x - 6f, y - 8f, 12f, 16f);
        shapes.setColor(0.96f, 0.86f, 0.63f, 1f);
        shapes.circle(x, y + 9f, 6f);
        shapes.setColor(0.97f, 0.72f, 0.08f, 1f);
        shapes.rect(x - 6f, y + 10f, 12f, 3f);
        shapes.setColor(Color.WHITE);
        shapes.circle(x, y + 3f, 1.6f);
    }
}
