package com.davidpe.overdriverally.visual;

import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;

/**
 * OVE-87 evidence helper: measures the rendered track band across the centreline in the
 * before/after PNGs. Both runs use the same camera, car and zoom (1.25), so one pixel is 1.25
 * world units. The sample line is perpendicular to the authoritative tangent 250 world units ahead
 * of the car, which avoids the car sprite and works on straights and curves alike. The reported
 * width includes the non-grass edge lines/kerb; their width is unchanged, so the before/after
 * difference is the real asphalt widening.
 */
public final class Ove87WidthMeasure {

    private static final float ZOOM = 1.25f;
    private static final float SAMPLE_AHEAD = 250f;
    private static final float MAX_HALF_SAMPLE = 260f;
    private static final float SAMPLE_STEP = 0.5f;
    private static final Scene[] SCENES = {
            new Scene("straight", 0.052f),
            new Scene("chicane", 0.112f),
            new Scene("curve", 0.349f)
    };
    private static final int[][] RESOLUTIONS = {{800, 600}, {1280, 720}};

    private Ove87WidthMeasure() {
    }

    public static void main(String[] args) throws IOException {
        String directory = args.length > 0 ? args[0] : "docs/evidence/ove-87";
        PracticeTrack track = TrackDefinition.FIRST_CIRCUIT.track();
        System.out.printf("OVE-87 WIDTH MEASURE zoom=%.2f (1 px = %.2f world units)%n", ZOOM, ZOOM);
        System.out.printf("Authoritative asphalt width: %.1f world units (half %.1f)%n",
                track.width(), track.halfWidth());
        for (Scene scene : SCENES) {
            for (int[] resolution : RESOLUTIONS) {
                float before = measure(track, scene, directory + "/width-before-" + scene.name + "-"
                        + resolution[0] + "x" + resolution[1] + ".png", resolution[0], resolution[1]);
                float after = measure(track, scene, directory + "/width-after-" + scene.name + "-"
                        + resolution[0] + "x" + resolution[1] + ".png", resolution[0], resolution[1]);
                System.out.printf(
                        "scene=%-8s %dx%d beforeWorld=%.1f afterWorld=%.1f deltaWorld=%.1f%n",
                        scene.name, resolution[0], resolution[1], before, after, after - before);
            }
        }
    }

    private static float measure(PracticeTrack track, Scene scene, String path, int width, int height)
            throws IOException {
        BufferedImage image = ImageIO.read(new File(path));
        if (image == null) {
            throw new IOException("Could not read " + path);
        }
        float length = track.centerlineLength();
        float carProgress = length * scene.progressFraction;
        TrackPoint car = track.pointAt(carProgress);
        float sampleProgress = carProgress + SAMPLE_AHEAD;
        TrackPoint centre = track.pointAt(sampleProgress);
        TrackPoint tangent = track.tangentAt(sampleProgress);
        float normalX = -tangent.y();
        float normalY = tangent.x();

        float start = 0f;
        while (start > -MAX_HALF_SAMPLE && trackPixel(image, car, centre, normalX, normalY,
                start - SAMPLE_STEP, width, height)) {
            start -= SAMPLE_STEP;
        }
        float end = 0f;
        while (end < MAX_HALF_SAMPLE && trackPixel(image, car, centre, normalX, normalY,
                end + SAMPLE_STEP, width, height)) {
            end += SAMPLE_STEP;
        }
        return end - start;
    }

    private static boolean trackPixel(BufferedImage image, TrackPoint camera, TrackPoint centre,
            float normalX, float normalY, float offset, int width, int height) {
        float worldX = centre.x() + normalX * offset;
        float worldY = centre.y() + normalY * offset;
        float screenX = (worldX - camera.x()) / ZOOM + width / 2f;
        float screenY = (worldY - camera.y()) / ZOOM + height / 2f;
        int x = Math.round(screenX);
        int y = height - 1 - Math.round(screenY);
        if (x < 0 || x >= width || y < 0 || y >= height) {
            return false;
        }
        int rgb = image.getRGB(x, y);
        int r = (rgb >> 16) & 0xff;
        int g = (rgb >> 8) & 0xff;
        int b = rgb & 0xff;
        boolean grass = g > r + 12 && g > b + 12;
        return !grass;
    }

    private record Scene(String name, float progressFraction) {
    }
}
