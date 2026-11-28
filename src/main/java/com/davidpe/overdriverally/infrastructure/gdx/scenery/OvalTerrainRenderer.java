package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.PolygonSpriteBatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Disposable;
import com.davidpe.overdriverally.domain.track.OvalTrack;
import java.util.Objects;

/** Repeating visible grass and a cached asphalt strip with world-space texture coordinates. */
public final class OvalTerrainRenderer implements Disposable {
    private static final int ARC_SEGMENTS = 128;
    private final TerrainTextures textures;
    private final SpriteBatch ground;
    private final PolygonSpriteBatch road;
    private final float[] vertices;
    private final short[] triangles;

    public OvalTerrainRenderer(OvalTrack track) {
        Objects.requireNonNull(track, "track");
        int samples = 2 * (ARC_SEGMENTS + 1);
        vertices = new float[samples * 2 * 5];
        triangles = new short[samples * 6];
        for (int i = 0; i < samples; i++) {
            boolean top = i <= ARC_SEGMENTS;
            int step = top ? i : i - ARC_SEGMENTS - 1;
            double angle = Math.PI * step / ARC_SEGMENTS + (top ? 0 : Math.PI);
            float centerY = (top ? 1f : -1f) * track.straightLength() / 2f;
            for (int side = 0; side < 2; side++) {
                float radius = track.radius() + (side == 0 ? -1f : 1f) * track.width() / 2f;
                float x = radius * (float) Math.cos(angle);
                float y = centerY + radius * (float) Math.sin(angle);
                int offset = (i * 2 + side) * 5;
                vertices[offset] = x;
                vertices[offset + 1] = y;
                vertices[offset + 2] = Color.WHITE_FLOAT_BITS;
                vertices[offset + 3] = x / TerrainTextures.TILE_SIZE;
                vertices[offset + 4] = -y / TerrainTextures.TILE_SIZE;
            }
            int a = i * 2;
            int b = ((i + 1) % samples) * 2;
            int index = i * 6;
            triangles[index] = (short) a;
            triangles[index + 1] = (short) b;
            triangles[index + 2] = (short) (a + 1);
            triangles[index + 3] = (short) (a + 1);
            triangles[index + 4] = (short) b;
            triangles[index + 5] = (short) (b + 1);
        }
        textures = new TerrainTextures();
        SpriteBatch createdGround = null;
        try {
            createdGround = new SpriteBatch();
            road = new PolygonSpriteBatch();
            ground = createdGround;
        } catch (RuntimeException | Error failure) {
            if (createdGround != null) createdGround.dispose();
            textures.dispose();
            throw failure;
        }
    }

    /** Call outside other batch begin/end blocks, after camera.update(). */
    public void render(OrthographicCamera camera) {
        // Conservative bounds also cover rotated orthographic cameras.
        float halfWidth = camera.viewportWidth * camera.zoom / 2f;
        float halfHeight = camera.viewportHeight * camera.zoom / 2f;
        float extent = (float) Math.hypot(halfWidth, halfHeight);
        float left = camera.position.x - extent;
        float bottom = camera.position.y - extent;
        float size = extent * 2f;
        float tile = TerrainTextures.TILE_SIZE;
        ground.setProjectionMatrix(camera.combined);
        ground.begin();
        ground.draw(textures.grass(), left, bottom, size, size,
                left / tile, -(bottom + size) / tile, (left + size) / tile, -bottom / tile);
        ground.end();
        road.setProjectionMatrix(camera.combined);
        road.begin();
        road.draw(textures.asphalt(), vertices, 0, vertices.length, triangles, 0, triangles.length);
        road.end();
    }

    @Override
    public void dispose() {
        road.dispose();
        ground.dispose();
        textures.dispose();
    }
}
