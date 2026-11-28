import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;

/**
 * TEMPORARY OVE-18 QA harness (not part of the shipped product; no permanent QA mode).
 * Renders the three steering poses of Astra rotated over a pivot cross, using the real
 * {@link Astra#drawPose} static path (same scale/pivot as {@link AstraSpriteSheet}, OVE-10), into
 * offscreen FBOs and writes PNGs. Saved here only as evidence; NOT compiled into src or target.
 */
public final class Ove18PivotRotationHarness {

  static String outDir;
  static AstraSpriteSheet sheet;
  static SpriteBatch batch;
  static ShapeRenderer shapes;

  public static void main(String[] args) {
    outDir = args[0];
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove18-pivot-rotation-temp");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          run();
          System.out.println("OVE18_PIVOT_ROTATION_DONE " + outDir);
        } catch (Throwable t) {
          t.printStackTrace();
          System.exit(2);
        } finally {
          if (sheet != null) sheet.dispose();
          if (batch != null) batch.dispose();
          if (shapes != null) shapes.dispose();
          Gdx.app.exit();
        }
      }
    }, config);
  }

  static void run() {
    sheet = new AstraSpriteSheet();
    batch = new SpriteBatch();
    shapes = new ShapeRenderer();

    capture("ove18-poses-rotated-45deg", new float[] {-170f, 0f, 170f},
        new Astra.SteeringPose[] {Astra.SteeringPose.STRAIGHT, Astra.SteeringPose.LEFT, Astra.SteeringPose.RIGHT},
        new float[] {-45f, -45f, -45f});

    capture("ove18-straight-rotations", new float[] {-170f, 0f, 170f},
        new Astra.SteeringPose[] {Astra.SteeringPose.STRAIGHT, Astra.SteeringPose.STRAIGHT, Astra.SteeringPose.STRAIGHT},
        new float[] {0f, -45f, -90f});
  }

  static void capture(String name, float[] xs, Astra.SteeringPose[] poses, float[] rotations) {
    OrthographicCamera cam = new OrthographicCamera();
    cam.setToOrtho(false, 520f, 160f);
    cam.position.set(0f, 0f, 0f);
    cam.zoom = 1f;
    cam.update();

    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, 1560, 480, true);
    fbo.begin();
    Gdx.gl.glViewport(0, 0, 1560, 480);
    Gdx.gl.glClearColor(0.10f, 0.11f, 0.13f, 1f);
    Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

    batch.setProjectionMatrix(cam.combined);
    batch.begin();
    for (int i = 0; i < xs.length; i++) {
      Astra.drawPose(batch, sheet, poses[i], xs[i], 0f, rotations[i]);
    }
    batch.end();

    Gdx.gl.glLineWidth(2f);
    shapes.setProjectionMatrix(cam.combined);
    shapes.begin(ShapeRenderer.ShapeType.Line);
    shapes.setColor(1f, 0.9f, 0f, 1f);
    for (float cx : xs) {
      shapes.line(cx - 40f, 0f, cx + 40f, 0f);
      shapes.line(cx, -40f, cx, 40f);
    }
    shapes.end();
    Gdx.gl.glLineWidth(1f);

    Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, 1560, 480);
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
