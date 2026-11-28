import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.player.Heading;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.OvalTrack;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.OvalTerrainRenderer;

/**
 * TEMPORARY OVE-19 QA harness (not part of the shipped product; no permanent QA mode).
 * Renders the real terrain and overlays the four wheel sample points (green = asphalt/kerb,
 * red = grass) computed by {@link SurfaceSampler#wheelSamples} and classified by
 * {@link TrackSurface}. Saved here only as evidence; NOT compiled into src or target.
 */
public final class Ove19SurfaceSamplesHarness {

  static String outDir;
  static OvalTerrainRenderer renderer;
  static TrackSurface surface;
  static ShapeRenderer shapes;

  public static void main(String[] args) {
    outDir = args[0];
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove19-surface-samples-temp");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          run();
          System.out.println("OVE19_SURFACE_SAMPLES_DONE " + outDir);
        } catch (Throwable t) {
          t.printStackTrace();
          System.exit(2);
        } finally {
          if (renderer != null) renderer.dispose();
          if (shapes != null) shapes.dispose();
          Gdx.app.exit();
        }
      }
    }, config);
  }

  static void run() {
    OvalTrack track = OvalTrack.FIRST_CIRCUIT;
    renderer = new OvalTerrainRenderer(track);
    surface = new TrackSurface(track);
    shapes = new ShapeRenderer();

    // 1) fully on asphalt (spawn), heading 0 -> 4 green
    capture("ove19-samples-asphalt", 450f, -80f, 0f, 320f, 240f);
    // 2) straddling the outer edge of the right straight -> 2 green, 2 red
    capture("ove19-samples-edge", 530f, 0f, 0f, 320f, 240f);
    // 3) top curve with front wheels on the outer kerb -> all 4 green (kerb = asphalt)
    capture("ove19-samples-kerb", 0f, 1416f, 0f, 320f, 240f);
  }

  static void capture(String name, float cx, float cy, float headingDegrees, float worldW, float worldH) {
    OrthographicCamera cam = new OrthographicCamera();
    cam.setToOrtho(false, worldW, worldH);
    cam.position.set(cx, cy, 0f);
    cam.update();

    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, 900, 675, true);
    fbo.begin();
    Gdx.gl.glViewport(0, 0, 900, 675);
    Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
    Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

    renderer.render(cam);

    shapes.setProjectionMatrix(cam.combined);
    shapes.begin(ShapeRenderer.ShapeType.Filled);
    TrackPoint[] samples = SurfaceSampler.wheelSamples(cx, cy, headingDegrees);
    for (TrackPoint p : samples) {
      boolean asphalt = surface.isAsphaltLike(p.x(), p.y());
      shapes.setColor(asphalt ? 0.1f : 1f, asphalt ? 1f : 0.1f, 0.1f, 1f);
      shapes.rect(p.x() - 4f, p.y() - 4f, 8f, 8f);
    }
    shapes.setColor(1f, 1f, 1f, 1f);
    shapes.rect(cx - 3f, cy - 3f, 6f, 6f);
    shapes.end();

    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(1f, 1f, 1f, 1f);
    Heading h = new Heading(headingDegrees);
    shapes.line(cx, cy, cx + h.forwardX() * 25f, cy + h.forwardY() * 25f);
    shapes.end();

    Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, 900, 675);
    fbo.end();
    Pixmap flipped = flipVertical(pm);
    pm.dispose();
    PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), flipped);
    flipped.dispose();
    fbo.dispose();
    System.out.println("captured " + name + ".png");
  }

  static Pixmap flipVertical(Pixmap src) {
    int w = src.getWidth(), h = src.getHeight();
    Pixmap dst = new Pixmap(w, h, src.getFormat());
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        dst.drawPixel(x, h - 1 - y, src.getPixel(x, y));
      }
    }
    return dst;
  }
}
