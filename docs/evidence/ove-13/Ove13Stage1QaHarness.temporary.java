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
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistanceState;
import com.davidpe.overdriverally.infrastructure.gdx.CameraFraming;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.OvalTerrainRenderer;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.util.HashSet;
import java.util.Set;

/**
 * TEMPORARY OVE-13 QA harness (not part of the shipped product; no permanent QA mode).
 * Renders the real {@link Stage1Screen} (world scenario + Astra + world camera + HUD) into an
 * offscreen FBO through the real render/resize path, driving camera levels through the real
 * {@link GameInput} edge-detection seam, and captures the full oval through
 * {@link OvalTerrainRenderer}. Saved here only as evidence; NOT compiled into src or target.
 */
public final class Ove13Stage1QaHarness {
    static String outDir;
    static Stage1Screen stage1;
    static GameInput input;
    static CameraDistanceState camState;
    static ScriptedKeys keys;

    static final class ScriptedKeys implements GameInput.KeyState {
        final Set<Integer> down = new HashSet<>();
        final Set<Integer> edge = new HashSet<>();
        void press(int key) { if (down.add(key)) edge.add(key); }
        void release(int key) { down.remove(key); edge.remove(key); }
        void clearEdges() { edge.clear(); }
        @Override public boolean pressed(int key) { return down.contains(key); }
        @Override public boolean justPressed(int key) { return edge.contains(key); }
    }

    public static void main(String[] args) {
        outDir = args[0];
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("ove13-stage1-qa-temp");
        config.setWindowedMode(64, 64);
        config.setInitialVisible(false);
        config.setHdpiMode(HdpiMode.Pixels);
        new Lwjgl3Application(new ApplicationAdapter() {
            @Override public void create() {
                try {
                    runScenario();
                    System.out.println("OVE13_STAGE1_QA_DONE " + outDir);
                } catch (Throwable t) {
                    t.printStackTrace();
                    System.exit(2);
                } finally {
                    if (stage1 != null) stage1.dispose();
                    Gdx.app.exit();
                }
            }
        }, config);
    }

    static void runScenario() {
        keys = new ScriptedKeys();
        input = new GameInput(keys);
        camState = new CameraDistanceState();
        stage1 = new Stage1Screen(input, request -> {}, camState);

        // 1) default Cercana
        capture("stage1-cercana-800x600", 800, 600);
        logLevel("cercana", CameraDistance.CERCANA);

        // 2) Page Up once -> Media (through the real input seam)
        tap(GameInput.KEY_CAMERA_ZOOM_OUT);
        capture("stage1-media-800x600", 800, 600);
        logLevel("media", CameraDistance.MEDIA);

        // 3) Page Up again -> Lejana
        tap(GameInput.KEY_CAMERA_ZOOM_OUT);
        capture("stage1-lejana-800x600", 800, 600);
        logLevel("lejana", CameraDistance.LEJANA);

        // 4) Page Up at extreme: stays Lejana (no wrap)
        tap(GameInput.KEY_CAMERA_ZOOM_OUT);
        capture("stage1-lejana-extreme-800x600", 800, 600);
        logLevel("lejana-extreme", CameraDistance.LEJANA);

        // 5) Page Down -> Media, then Cercana
        tap(GameInput.KEY_CAMERA_ZOOM_IN);
        tap(GameInput.KEY_CAMERA_ZOOM_IN);
        capture("stage1-cercana-back-800x600", 800, 600);
        logLevel("cercana-back", CameraDistance.CERCANA);

        // 6) hold semantics: a key held across frames changes once (no repeat)
        keys.press(GameInput.KEY_CAMERA_ZOOM_OUT);
        input.poll();
        stage1.render(0.016f); // -> Media
        input.poll();           // still held, no new edge
        stage1.render(0.016f); // stays Media
        input.poll();
        stage1.render(0.016f); // stays Media
        capture("stage1-media-held-no-repeat-800x600", 800, 600);
        logLevel("media-held-no-repeat", CameraDistance.MEDIA);

        // release + repress fires again -> Lejana
        keys.release(GameInput.KEY_CAMERA_ZOOM_OUT);
        input.poll();
        stage1.render(0.016f);
        keys.press(GameInput.KEY_CAMERA_ZOOM_OUT);
        input.poll();
        stage1.render(0.016f); // -> Lejana
        capture("stage1-lejana-repress-800x600", 800, 600);
        logLevel("lejana-repress", CameraDistance.LEJANA);

        // 7) resize 4:3 1024x768 (no letterbox; uniform scale 1.28)
        capture("stage1-resize-4x3-1024x768", 1024, 768);

        // 8) resize wide 1280x720 (16:9 letterbox side bars)
        capture("stage1-resize-wide-1280x720", 1280, 720);

        // 8b) numeric pixel checks: car scale/centering + letterbox bars
        measureCarAndLetterbox();

        // 9) full oval QA (renderer child; temporary, no permanent mode)
        OvalTerrainRenderer renderer = new OvalTerrainRenderer(TrackDefinition.FIRST_CIRCUIT);
        try {
            captureOval(renderer, "qa-full-oval", 0f, 0f, 3200f, 3200f, 1000, 1000);
            captureOval(renderer, "qa-junction-top-right", 450f, 900f, 220f, 220f, 600, 600);
            captureOval(renderer, "qa-junction-bottom-left", -450f, -900f, 220f, 220f, 600, 600);
            captureOval(renderer, "qa-kerb-finish-detail", 450f, 0f, 240f, 240f, 720, 720);
        } finally {
            renderer.dispose();
        }
    }

    /** Tap a key (press -> edge -> level change -> release) through the real input seam. */
    static void tap(int key) {
        keys.press(key);
        input.poll();
        stage1.render(0.016f);
        keys.release(key);
        input.poll();
        stage1.render(0.016f);
        keys.clearEdges();
    }

    /** Numeric pixel proxy: car scale/centering in a real render + letterbox side bars. */
    static void measureCarAndLetterbox() {
        // a) render Astra alone (STRAIGHT, spawn 450,-80, Cercana framing) on magenta and find its bbox.
        AstraSpriteSheet sheet = new AstraSpriteSheet();
        try {
            OrthographicCamera cam = new OrthographicCamera();
            cam.setToOrtho(false, 800f, 600f);
            CameraFraming.apply(450f, -80f, 800f, 600f, cam, CameraDistance.CERCANA);
            FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, 800, 600, true);
            fbo.begin();
            Gdx.gl.glViewport(0, 0, 800, 600);
            Gdx.gl.glClearColor(1f, 0f, 1f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
            SpriteBatch b = new SpriteBatch();
            b.setProjectionMatrix(cam.combined);
            b.begin();
            new Astra(450f, -80f).draw(b, sheet);
            b.end();
            Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, 800, 600);
            fbo.end();
            b.dispose();
            int minX = 800, minY = 600, maxX = -1, maxY = -1, count = 0;
            for (int y = 0; y < 600; y++) {
                for (int x = 0; x < 800; x++) {
                    int p = pm.getPixel(x, y);
                    int r = (p >>> 24) & 0xff, g = (p >>> 16) & 0xff, bl = (p >>> 8) & 0xff;
                    boolean magenta = r > 200 && g < 80 && bl > 200;
                    if (!magenta) {
                        count++;
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            pm.dispose();
            fbo.dispose();
            int w = maxX - minX + 1, h = maxY - minY + 1;
            // Raw pixmap row 0 = framebuffer bottom (GL bottom-left). Car center expected (400,210).
            double cx = (minX + maxX + 1) / 2.0, cy = (minY + maxY + 1) / 2.0;
            System.out.println("CAR_ALONE bbox=" + minX + "," + minY + ".." + maxX + "," + maxY
                    + " size=" + w + "x" + h + " px center=" + cx + "," + cy
                    + " (expect ~33x64, center 400,210; 1 world unit = 1 px at Cercana zoom1)");
        } finally {
            sheet.dispose();
        }

        // b) letterbox side bars on the wide 1280x720 capture (clear color ~ (23,26,33)).
        Pixmap wide = new Pixmap(Gdx.files.absolute(outDir + "/stage1-resize-wide-1280x720.png"));
        int barL = 0, barR = 0, content = 0;
        for (int y = 0; y < wide.getHeight(); y += 4) {
            for (int x = 0; x < 160; x++) {
                int p = wide.getPixel(x, y);
                int r = (p >>> 24) & 0xff, g = (p >>> 16) & 0xff, bl = (p >>> 8) & 0xff;
                if (Math.abs(r - 23) <= 6 && Math.abs(g - 26) <= 6 && Math.abs(bl - 33) <= 6) barL++;
            }
            for (int x = 1120; x < 1280; x++) {
                int p = wide.getPixel(x, y);
                int r = (p >>> 24) & 0xff, g = (p >>> 16) & 0xff, bl = (p >>> 8) & 0xff;
                if (Math.abs(r - 23) <= 6 && Math.abs(g - 26) <= 6 && Math.abs(bl - 33) <= 6) barR++;
            }
            for (int x = 400; x < 880; x++) {
                int p = wide.getPixel(x, y);
                int r = (p >>> 24) & 0xff, g = (p >>> 16) & 0xff, bl = (p >>> 8) & 0xff;
                if (!(Math.abs(r - 23) <= 6 && Math.abs(g - 26) <= 6 && Math.abs(bl - 33) <= 6)) content++;
            }
        }
        int sampledRows = (wide.getHeight() + 3) / 4;
        wide.dispose();
        System.out.println("LETTERBOX wide: left-bar-clear=" + barL + "/" + (sampledRows * 160)
                + " right-bar-clear=" + barR + "/" + (sampledRows * 160)
                + " center-content=" + content + "/" + (sampledRows * 480)
                + " (expect left/right bars ~clear color, center has content)");
    }

    static void logLevel(String tag, CameraDistance expected) {
        CameraDistance actual = stage1.cameraDistance();
        boolean ok = actual == expected;
        System.out.println("LEVEL " + tag + " actual=" + actual + " expected=" + expected + " " + (ok ? "OK" : "FAIL"));
        if (!ok) throw new IllegalStateException("unexpected camera level: " + actual + " != " + expected);
    }

    /** Render Stage1Screen at (w,h) into an offscreen FBO and write a PNG. */
    static void capture(String name, int w, int h) {
        stage1.resize(w, h);
        input.poll();
        FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, true);
        fbo.begin();
        Gdx.gl.glViewport(0, 0, w, h);
        stage1.render(0.016f);
        Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, w, h);
        fbo.end();
        Pixmap flipped = flipVertical(pm);
        pm.dispose();
        PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), flipped);
        flipped.dispose();
        fbo.dispose();
        keys.clearEdges();
        System.out.println("captured " + name);
    }

    static void captureOval(OvalTerrainRenderer renderer, String name, float cx, float cy,
            float worldW, float worldH, int pxW, int pxH) {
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
