package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.PitServiceSession;
import com.davidpe.overdriverally.application.TrackSession;

/** Pixel-block top-down pit crew; positions are read-only and remain on the painted apron side. */
public final class PitServiceRenderer {
    private static final float VEHICLE_HALF_LENGTH = 32f;
    private static final float VEHICLE_HALF_WIDTH = 17f;

    private PitServiceRenderer() {}

    public static void render(ShapeRenderer shapes, OrthographicCamera camera,
            TrackSession.PitServiceRenderState[] states) {
        if (states == null || states.length == 0) return;
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (var state : states) {
            if (state.state() == PitServiceSession.State.WAITING
                    || state.state() == PitServiceSession.State.RELEASED) continue;
            drawCrew(shapes, state);
        }
        shapes.end();
    }

    private static void drawCrew(ShapeRenderer shapes,
            TrackSession.PitServiceRenderState state) {
        float stallHeading = (float) Math.toRadians(state.stallHeadingDegrees());
        float fx = (float) Math.sin(stallHeading), fy = (float) Math.cos(stallHeading);
        float rx = fy, ry = -fx;
        float dx = state.x() - state.stallX(), dy = state.y() - state.stallY();
        float carAlong = dx * fx + dy * fy;
        float carAcross = dx * rx + dy * ry;
        float carAngle = (float) Math.toRadians(state.headingDegrees() - state.stallHeadingDegrees());
        float carHalfAcross = VEHICLE_HALF_LENGTH * Math.abs((float) Math.sin(carAngle))
                + VEHICLE_HALF_WIDTH * Math.abs((float) Math.cos(carAngle));
        float workerAcross = carAcross + state.apronSideSign() * (carHalfAcross + 6f);
        float retreat = switch (state.state()) {
            case APPROACHING -> 1f - state.phaseProgress();
            case RETIRING -> state.phaseProgress();
            default -> 0f;
        };
        float spread = retreat * 32f;
        float work = state.state() == PitServiceSession.State.SERVICE ? 1f : 0f;
        float faceX = -rx * state.apronSideSign(), faceY = -ry * state.apronSideSign();

        // All three staff poses sit on the garage/apron flank; none steps into circulation or
        // the car's departure line. Their arm direction points at the resolved car body.
        worker(shapes, state, fx, fy, rx, ry, carAlong - 25f - spread, workerAcross,
                faceX, faceY, work, 0.94f, 0.28f, 0.08f);
        worker(shapes, state, fx, fy, rx, ry, carAlong + spread, workerAcross,
                faceX, faceY, work, 0.08f, 0.46f, 0.70f);
        worker(shapes, state, fx, fy, rx, ry, carAlong + 25f + spread, workerAcross,
                faceX, faceY, work, 0.78f, 0.62f, 0.08f);
        if (work > 0.5f) {
            // Trolley is parked longitudinally beside the car, still inside the apron footprint.
            trolley(shapes, state.stallX() + fx * (carAlong - 58f)
                            + rx * (carAcross + state.apronSideSign() * 10f),
                    state.stallY() + fy * (carAlong - 58f)
                            + ry * (carAcross + state.apronSideSign() * 10f),
                    fx, fy, rx, ry);
        }
    }

    private static void worker(ShapeRenderer shapes, TrackSession.PitServiceRenderState state,
            float fx, float fy, float rx, float ry, float along, float across,
            float faceX, float faceY, float working, float suitR, float suitG, float suitB) {
        float x = state.stallX() + fx * along + rx * across;
        float y = state.stallY() + fy * along + ry * across;
        float sideX = -faceY, sideY = faceX;
        float angle = (float) Math.toDegrees(Math.atan2(faceY, faceX));
        // Blocky boots, high-contrast jacket, helmet and posed arms read as pixel art at game zoom.
        shapes.setColor(0.05f, 0.06f, 0.07f, 1f);
        orientedRect(shapes, x - faceX * 6f - sideX * 5f, y - faceY * 6f - sideY * 5f,
                5f, 5f, angle);
        orientedRect(shapes, x - faceX * 6f + sideX, y - faceY * 6f + sideY, 5f, 5f, angle);
        shapes.setColor(0.04f, 0.05f, 0.06f, 1f);
        orientedRect(shapes, x - 5f, y - 4f, 10f, 13f, angle);
        shapes.setColor(suitR, suitG, suitB, 1f);
        orientedRect(shapes, x - 4f, y - 3f, 8f, 11f, angle);
        shapes.setColor(0.88f, 0.70f, 0.48f, 1f);
        shapes.circle(x + faceX * 7f, y + faceY * 7f, 4.2f);
        shapes.setColor(0.98f, 0.72f, 0.08f, 1f);
        orientedRect(shapes, x + faceX * 7f - 4f, y + faceY * 7f - 2f, 8f, 4f, angle);

        float reach = working > 0.5f ? 14f : 7f;
        float shoulder = 3.6f;
        shapes.setColor(0.06f, 0.07f, 0.08f, 1f);
        shapes.rectLine(x + sideX * shoulder, y + sideY * shoulder,
                x + faceX * reach + sideX * 4f, y + faceY * reach + sideY * 4f, 3.2f);
        shapes.rectLine(x - sideX * shoulder, y - sideY * shoulder,
                x + faceX * reach - sideX * 4f, y + faceY * reach - sideY * 4f, 3.2f);
        shapes.setColor(suitR, suitG, suitB, 1f);
        shapes.rectLine(x + sideX * shoulder, y + sideY * shoulder,
                x + faceX * reach + sideX * 4f, y + faceY * reach + sideY * 4f, 2f);
        shapes.rectLine(x - sideX * shoulder, y - sideY * shoulder,
                x + faceX * reach - sideX * 4f, y + faceY * reach - sideY * 4f, 2f);
        shapes.setColor(0.91f, 0.75f, 0.53f, 1f);
        shapes.circle(x + faceX * reach, y + faceY * reach, 2.4f);
    }

    private static void trolley(ShapeRenderer shapes, float x, float y,
            float fx, float fy, float rx, float ry) {
        float angle = (float) Math.toDegrees(Math.atan2(fy, fx));
        shapes.setColor(0.05f, 0.06f, 0.07f, 1f);
        orientedRect(shapes, x - 17f, y - 10f, 34f, 20f, angle);
        shapes.setColor(0.82f, 0.12f, 0.08f, 1f);
        orientedRect(shapes, x - 13f, y - 7f, 26f, 14f, angle);
        shapes.setColor(0.98f, 0.73f, 0.08f, 1f);
        orientedRect(shapes, x - 5f, y - 6f, 10f, 12f, angle);
        shapes.setColor(0.03f, 0.04f, 0.05f, 1f);
        shapes.circle(x + rx * 12f, y + ry * 12f, 3f);
        shapes.circle(x - rx * 12f, y - ry * 12f, 3f);
        shapes.setColor(0.82f, 0.83f, 0.80f, 1f);
        shapes.rectLine(x - fx * 12f, y - fy * 12f, x - fx * 23f, y - fy * 23f, 3f);
    }

    private static void orientedRect(ShapeRenderer shapes, float x, float y,
            float width, float height, float rotationDegrees) {
        shapes.rect(x, y, width / 2f, height / 2f, width, height, 1f, 1f, rotationDegrees);
    }
}
