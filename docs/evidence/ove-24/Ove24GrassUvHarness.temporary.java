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
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.OvalTerrainRenderer;

/**
 * TEMPORARY OVE-24 grass-UV evidence harness (outside src; no permanent QA mode). Renders the real
 * terrain offscreen at two camera positions so the Tech Lead can verify the grass stays world-fixed
 * (no vertical scroll) relative to the asphalt. Offscreen GL only; not a physical/visual smoke.
 */
public final class Ove24GrassUvHarness {
  static String outDir;
  static OvalTerrainRenderer renderer;

  public static void main(String[] args) {
    outDir = args[0];
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove24-grass-uv-temp");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          renderer = new OvalTerrainRenderer(TrackDefinition.FIRST_CIRCUIT);
          capture("grass-uv-cam-a", 0f, 0f);
          capture("grass-uv-cam-b", 512f, 0f); // one tile shift in +x: repeating grass looks identical
          System.out.println("OVE24_GRASS_UV_DONE " + outDir);
        } catch (Throwable t) {
          t.printStackTrace();
          System.exit(2);
        } finally {
          if (renderer != null) renderer.dispose();
          Gdx.app.exit();
        }
      }
    }, config);
  }

  static void capture(String name, float cx, float cy) {
    OrthographicCamera cam = new OrthographicCamera();
    cam.setToOrtho(false, 512f, 384f);
    cam.position.set(cx, cy, 0f);
    cam.update();

    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, 1024, 768, true);
    fbo.begin();
    Gdx.gl.glViewport(0, 0, 1024, 768);
    Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
    Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
    renderer.render(cam);
    Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, 1024, 768);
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
