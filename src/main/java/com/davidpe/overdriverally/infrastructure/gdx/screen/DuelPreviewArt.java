package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.application.garage.CarDescriptor;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.util.HashMap;
import java.util.Map;

/** Cached thumbnails from the actual driving sprite and the authoritative circuit geometry. */
final class DuelPreviewArt {
  private final Map<String, TextureRegion> cars = new HashMap<>();

  void drawCar(SpriteBatch batch, CarDescriptor car, float cx, float cy) {
    drawCar(batch, car, cx, cy, 106f);
  }

  void drawCar(SpriteBatch batch, CarDescriptor car, float cx, float cy, float length) {
    TextureRegion region = cars.computeIfAbsent(car.id(), ignored -> load(car));
    float height = length;
    float width = height * region.getRegionWidth() / region.getRegionHeight();
    batch.setColor(Color.WHITE);
    batch.draw(region, cx - width / 2f, cy - height / 2f, width / 2f, height / 2f,
        width, height, 1f, 1f, 90f);
  }

  private static TextureRegion load(CarDescriptor car) {
    var bounds = car.drivingArt().layout().visibleBoundsPx(Astra.SteeringPose.STRAIGHT);
    // Straight is cell zero. Downsample only the measured visible vehicle, not its atlas margins.
    int h = 192;
    int w = Math.round(h * bounds.widthPx() / (float) bounds.heightPx());
    Pixmap atlas = new Pixmap(Gdx.files.internal(car.drivingArt().normalPath()));
    Pixmap thumb = new Pixmap(w, h, Pixmap.Format.RGBA8888);
    try {
      thumb.setBlending(Pixmap.Blending.None);
      thumb.setFilter(Pixmap.Filter.BiLinear);
      thumb.drawPixmap(atlas, bounds.minX(), bounds.minY(), bounds.widthPx(), bounds.heightPx(),
          0, 0, w, h);
      Texture texture = new Texture(thumb);
      texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
      return new TextureRegion(texture);
    } finally {
      thumb.dispose();
      atlas.dispose();
    }
  }

  /** Draw the actual closed track centerline, aspect-fitted with an amber finish marker. */
  static void drawCircuit(ShapeRenderer shapes, TrackDefinition definition, float cx, float cy) {
    var track = definition.track();
    var bounds = track.bounds();
    float scale = Math.min(140f / bounds.width(), 61f / bounds.height());
    float ox = cx - bounds.center().x() * scale;
    float oy = cy - bounds.center().y() * scale;
    shapes.setColor(Color.valueOf("d2e8ee"));
    int count = track.sampleCount();
    for (int i = 0; i < count; i++) {
      int next = (i + 1) % count;
      shapes.rectLine(ox + track.centerlineXAt(i) * scale, oy + track.centerlineYAt(i) * scale,
          ox + track.centerlineXAt(next) * scale, oy + track.centerlineYAt(next) * scale, 2.2f);
    }
    var finish = definition.finishLine().center();
    shapes.setColor(Color.valueOf("f4bb63"));
    shapes.circle(ox + finish.x() * scale, oy + finish.y() * scale, 3f, 16);
  }

  void dispose() {
    for (var region : cars.values()) region.getTexture().dispose();
    cars.clear();
  }
}
