package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.application.PitServiceSession;
import com.davidpe.overdriverally.application.TrackSession;
import java.util.EnumMap;

/** Top-down pixel-art pit crew and trolley, positioned from read-only resolved car snapshots. */
public final class PitServiceRenderer implements Disposable {
    private static final int CELL = 128;
    private static final String ATLAS = "assets/images/scenery/pit/pit-crew-atlas-v1.png";
    private static final float WORKER_SIZE = 24f;
    private static final float TROLLEY_WIDTH = 22f;
    private static final float TROLLEY_HEIGHT = 20f;
    private final EnumMap<TeamPalette, CrewSprites> atlases = new EnumMap<>(TeamPalette.class);
    private boolean disposed;

    public PitServiceRenderer() {
        Pixmap original = new Pixmap(com.badlogic.gdx.Gdx.files.internal(ATLAS));
        Pixmap source = new Pixmap(CELL * 2, CELL * 2, Pixmap.Format.RGBA8888);
        source.setFilter(Pixmap.Filter.NearestNeighbour);
        source.drawPixmap(original, 0, 0, original.getWidth(), original.getHeight(),
                0, 0, CELL * 2, CELL * 2);
        original.dispose();
        try {
            for (TeamPalette palette : TeamPalette.values()) {
                Pixmap pixels = recolor(source, palette);
                try {
                    Texture texture = new Texture(pixels);
                    texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
                    atlases.put(palette, regions(texture));
                } finally { pixels.dispose(); }
            }
        } finally { source.dispose(); }
    }

    public void render(SpriteBatch batch, OrthographicCamera camera,
            TrackSession.PitServiceRenderState[] states, String selectedCarArtIdentity) {
        if (disposed) throw new IllegalStateException("PitServiceRenderer already disposed");
        if (states == null || states.length == 0) return;
        batch.setProjectionMatrix(camera.combined);
        float oldColor = batch.getPackedColor();
        batch.setPackedColor(com.badlogic.gdx.graphics.Color.WHITE_FLOAT_BITS);
        batch.begin();
        try {
            for (TrackSession.PitServiceRenderState state : states) {
                if (state.state() == PitServiceSession.State.WAITING
                        || state.state() == PitServiceSession.State.RELEASED) continue;
                String carArtIdentity = state.owner() == TrackSession.PitServiceRenderState.Owner.PLAYER
                        ? selectedCarArtIdentity : AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.normalPath();
                drawCrew(batch, state, TeamPalette.forArtIdentity(carArtIdentity));
            }
        } finally {
            batch.end();
            batch.setPackedColor(oldColor);
        }
    }

    private void drawCrew(SpriteBatch batch, TrackSession.PitServiceRenderState state,
            TeamPalette palette) {
        CrewSprites sprites = atlases.get(palette);
        float heading = (float) Math.toRadians(state.stallHeadingDegrees());
        float fx = (float) Math.sin(heading), fy = (float) Math.cos(heading);
        float rx = fy, ry = -fx;
        float dx = state.x() - state.stallX(), dy = state.y() - state.stallY();
        float carAlong = dx * fx + dy * fy;
        float carAcross = dx * rx + dy * ry;
        float carAngle = (float) Math.toRadians(state.headingDegrees() - state.stallHeadingDegrees());
        float carHalfAcross = 32f * Math.abs((float) Math.sin(carAngle))
                + 17f * Math.abs((float) Math.cos(carAngle));
        float side = state.apronSideSign();
        float serviceSide = carAcross + side * (carHalfAcross + 10f);
        float retreat = switch (state.state()) {
            case APPROACHING -> 1f - state.phaseProgress();
            case RETIRING -> state.phaseProgress();
            default -> 0f;
        };
        float spread = retreat * 20f;
        float faceX = -rx * side, faceY = -ry * side;
        float faceRotation = (float) Math.toDegrees(Math.atan2(faceY, faceX)) + 90f;

        // Distinct, staggered positions keep the crew around the garage-side edge instead of
        // forming a row or occupying the circulation strip. Approach/retirement use the walking
        // pose; during service two workers use the wrench pose and one watches from the side.
        TextureRegion rearPose = state.state() == PitServiceSession.State.SERVICE
                ? sprites.working() : sprites.walking();
        TextureRegion centrePose = state.state() == PitServiceSession.State.SERVICE
                ? sprites.ready() : sprites.walking();
        TextureRegion frontPose = state.state() == PitServiceSession.State.SERVICE
                ? sprites.working() : sprites.walking();
        drawWorker(batch, rearPose, state, fx, fy, rx, ry, carAlong - 22f - spread,
                serviceSide, faceRotation, WORKER_SIZE);
        drawWorker(batch, centrePose, state, fx, fy, rx, ry, carAlong - spread * 0.35f,
                serviceSide + side * 18f, faceRotation, WORKER_SIZE * 0.94f);
        drawWorker(batch, frontPose, state, fx, fy, rx, ry, carAlong + 22f + spread,
                serviceSide, faceRotation, WORKER_SIZE);

        if (state.state() == PitServiceSession.State.SERVICE) {
            float trolleyAlong = carAlong - 40f;
            float trolleyAcross = carAcross + side * 40f;
            float x = state.stallX() + fx * trolleyAlong + rx * trolleyAcross;
            float y = state.stallY() + fy * trolleyAlong + ry * trolleyAcross;
            draw(batch, sprites.trolley(), x, y, TROLLEY_WIDTH, TROLLEY_HEIGHT,
                    -state.stallHeadingDegrees());
        }
    }

    private static void drawWorker(SpriteBatch batch, TextureRegion pose,
            TrackSession.PitServiceRenderState state, float fx, float fy, float rx, float ry,
            float along, float across, float rotation, float size) {
        draw(batch, pose, state.stallX() + fx * along + rx * across,
                state.stallY() + fy * along + ry * across, size, size, rotation);
    }

    private static void draw(SpriteBatch batch, TextureRegion region, float centreX, float centreY,
            float width, float height, float rotation) {
        batch.draw(region, centreX - width / 2f, centreY - height / 2f,
                width / 2f, height / 2f, width, height, 1f, 1f, rotation);
    }

    @Override public void dispose() {
        if (disposed) return;
        for (CrewSprites sprites : atlases.values()) sprites.texture().dispose();
        atlases.clear();
        disposed = true;
    }

    private static CrewSprites regions(Texture texture) {
        TextureRegion working = cell(texture, PitCrewAtlasLayout.Pose.WORKING);
        TextureRegion trolley = cell(texture, PitCrewAtlasLayout.Pose.TROLLEY);
        TextureRegion ready = cell(texture, PitCrewAtlasLayout.Pose.READY);
        TextureRegion walking = cell(texture, PitCrewAtlasLayout.Pose.WALKING);
        return new CrewSprites(texture, ready, walking, working, trolley);
    }

    private static TextureRegion cell(Texture texture, PitCrewAtlasLayout.Pose pose) {
        PitCrewAtlasLayout.Cell cell = PitCrewAtlasLayout.cell(pose);
        return new TextureRegion(texture, cell.column() * CELL, cell.row() * CELL, CELL, CELL);
    }

    private static Pixmap recolor(Pixmap source, TeamPalette palette) {
        Pixmap result = new Pixmap(source.getWidth(), source.getHeight(), Pixmap.Format.RGBA8888);
        result.drawPixmap(source, 0, 0);
        if (palette.red == 0xD83C2B) return result;
        for (int y = 0; y < source.getHeight(); y++) for (int x = 0; x < source.getWidth(); x++) {
            int pixel = source.getPixel(x, y);
            int r = (pixel >>> 24) & 255, g = (pixel >>> 16) & 255;
            int b = (pixel >>> 8) & 255, a = pixel & 255;
            if (a == 0 || r <= g * 1.18f || r <= b * 1.18f || g > 195) continue;
            float shade = Math.min(1.2f, Math.max(0.25f, (r * .30f + g * .59f + b * .11f) / 155f));
            int nr = Math.min(255, (int)(((palette.red >>> 16) & 255) * shade));
            int ng = Math.min(255, (int)(((palette.red >>> 8) & 255) * shade));
            int nb = Math.min(255, (int)((palette.red & 255) * shade));
            result.drawPixel(x, y, (nr << 24) | (ng << 16) | (nb << 8) | a);
        }
        return result;
    }

    private record CrewSprites(Texture texture, TextureRegion ready, TextureRegion walking,
            TextureRegion working, TextureRegion trolley) {}

    private enum TeamPalette {
        ASTRA(0xD83C2B), PORSCHE(0x515A6B), AUDI(0x178DA9), MINI(0x286F43), SUBARU(0x256BD0);
        final int red;
        TeamPalette(int color) { this.red = color; }
        static TeamPalette forArtIdentity(String identity) {
            if (identity == null) return ASTRA;
            if (identity.contains("subaru-impreza")) return SUBARU;
            if (identity.contains("porsche-911")) return PORSCHE;
            if (identity.contains("audi-q3")) return AUDI;
            if (identity.contains("mini-john-cooper")) return MINI;
            return ASTRA;
        }
    }
}
