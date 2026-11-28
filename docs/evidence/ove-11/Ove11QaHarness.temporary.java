import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.OvalTerrainRenderer;

/** TEMPORARY OVE-11 QA harness (not part of the shipped product; no permanent QA mode). */
public final class Ove11QaHarness {
    static String outDir;
    static OvalTerrainRenderer renderer;

    public static void main(String[] args) {
        outDir = args[0];
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("ove11-qa-temp");
        config.setWindowedMode(64, 64);
        config.setInitialVisible(false);
        new Lwjgl3Application(new ApplicationAdapter() {
            @Override public void create() {
                try {
                    renderer = new OvalTerrainRenderer(TrackDefinition.FIRST_CIRCUIT);
                    captureAll();
                    System.out.println("QA_CAPTURES_DONE " + outDir);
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

    static void captureAll() {
        // 1) full oval: both curves + four junctions + kerbs + finish
        capture("qa-full-oval", 0f, 0f, 3200f, 3200f, 1000, 1000);
        // 2) four junctions (arc ends on straights): kerb meets asphalt + straight
        capture("qa-junction-top-right", 450f, 900f, 220f, 220f, 600, 600);
        capture("qa-junction-top-left", -450f, 900f, 220f, 220f, 600, 600);
        capture("qa-junction-bottom-left", -450f, -900f, 220f, 220f, 600, 600);
        capture("qa-junction-bottom-right", 450f, -900f, 220f, 220f, 600, 600);
        // 3) kerb detail: inner + outer kerb on a curve, alternation, boundaries
        capture("qa-kerb-inner-detail", 0f, 900f + 364f, 180f, 180f, 600, 600); // inner kerb near top arc apex (mid 364)
        capture("qa-kerb-outer-detail", 0f, 900f + 536f, 180f, 180f, 600, 600);       // outer kerb near top arc apex (mid 536)
        // 4) finish detail: checkered meta centered on FinishLine (450,0)
        capture("qa-finish-detail", 450f, 0f, 240f, 240f, 720, 720);
        // 5) in-game asphalt tiling: clean left-straight asphalt (no kerb/finish), 150 wide x 1536 tall -> 3 vertical tiles
        capture("qa-asphalt-tiling-in-game", -450f, 0f, 150f, 1536f, 150, 1536);
        // 5b) raw 3x3 tiling handled offline; also capture a curve asphalt patch
        capture("qa-asphalt-curve", 0f, 900f + 450f, 150f, 150f, 300, 300);
        // also kerb in context on full curve
        capture("qa-kerb-curve", 0f, 900f, 1150f, 1150f, 800, 800);
    }

    static void capture(String name, float cx, float cy, float worldW, float worldH, int pxW, int pxH) {
        FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, pxW, pxH, true);
        OrthographicCamera cam = new OrthographicCamera();
        cam.setToOrtho(false, worldW, worldH);
        cam.position.set(cx, cy, 0f);
        cam.zoom = 1f;
        cam.update();
        fbo.begin();
        Gdx.gl.glViewport(0, 0, pxW, pxH);
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        renderer.render(cam);
        Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, pxW, pxH);
        fbo.end();
        Pixmap flipped = flipVertical(pm);
        pm.dispose();
        PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), flipped);
        flipped.dispose();
        fbo.dispose();
        System.out.println("captured " + name);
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
