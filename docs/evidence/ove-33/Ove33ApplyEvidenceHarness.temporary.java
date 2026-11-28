import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Temporary OVE-33 offscreen evidence harness; it never changes the system monitor. */
final class Ove33ApplyEvidenceHarness {
  private static String outDir;
  private static VideoSettingsScreen screen;

  public static void main(String[] args) {
    outDir = args[0];
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove33-settings-apply-qa-temp");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          runScenario();
          System.out.println("OVE33_APPLY_QA_DONE " + outDir);
        } catch (Throwable failure) {
          failure.printStackTrace();
          System.exit(2);
        } finally {
          if (screen != null) screen.dispose();
          Gdx.app.exit();
        }
      }
    }, config);
  }

  private static void runScenario() {
    ScriptedKeys keys = new ScriptedKeys();
    GameInput input = new GameInput(keys);
    screen = new VideoSettingsScreen(input, request -> {},
        new VideoDisplaySettings(new ApplyingBackend()));
    screen.show();
    tap(keys, input, GameInput.KEY_DOWN); // Windowed row
    tap(keys, input, GameInput.KEY_DOWN); // Fullscreen row
    tap(keys, input, GameInput.KEY_CONFIRM); // choose Fullscreen
    tap(keys, input, GameInput.KEY_DOWN); // Apply row
    tap(keys, input, GameInput.KEY_CONFIRM); // apply successfully
    capture("settings-apply-4x3-800x600", 800, 600);
  }

  private static void tap(ScriptedKeys keys, GameInput input, int key) {
    keys.press(key);
    input.poll();
    screen.render(0.016f);
    keys.release(key);
    input.poll();
    screen.render(0.016f);
  }

  private static void capture(String name, int width, int height) {
    screen.resize(width, height);
    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, true);
    fbo.begin();
    Gdx.gl.glViewport(0, 0, width, height);
    screen.render(0.016f);
    Pixmap source = Pixmap.createFromFrameBuffer(0, 0, width, height);
    fbo.end();
    Pixmap output = new Pixmap(width, height, source.getFormat());
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) output.drawPixel(x, height - 1 - y, source.getPixel(x, y));
    }
    source.dispose();
    PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), output);
    output.dispose();
    fbo.dispose();
    System.out.println("captured " + name + " " + width + "x" + height);
  }

  private static final class ScriptedKeys implements GameInput.KeyState {
    private final Set<Integer> down = new HashSet<>();
    private final Set<Integer> edges = new HashSet<>();
    void press(int key) { if (down.add(key)) edges.add(key); }
    void release(int key) { down.remove(key); edges.remove(key); }
    public boolean pressed(int key) { return down.contains(key); }
    public boolean justPressed(int key) { return edges.contains(key); }
  }

  private static final class ApplyingBackend implements VideoDisplaySettings.DisplayBackend {
    private final List<VideoDisplaySettings.VideoMode> modes = List.of(
        new VideoDisplaySettings.VideoMode(1280, 720, 60),
        new VideoDisplaySettings.VideoMode(1440, 900, 60),
        new VideoDisplaySettings.VideoMode(1920, 1080, 144));
    private boolean fullscreen = true;
    private VideoDisplaySettings.VideoMode current = modes.get(2);
    public String monitorName() { return "Simulated monitor (OVE-33 apply)"; }
    public List<VideoDisplaySettings.VideoMode> advertisedModes() { return modes; }
    public VideoDisplaySettings.VideoMode currentDisplayMode() { return current; }
    public boolean fullscreen() { return fullscreen; }
    public int logicalWidth() { return fullscreen ? current.width() : 800; }
    public int logicalHeight() { return fullscreen ? current.height() : 600; }
    public int framebufferWidth() { return logicalWidth(); }
    public int framebufferHeight() { return logicalHeight(); }
    public boolean supportsDisplayModeChange() { return true; }
    public boolean setFullscreen(VideoDisplaySettings.VideoMode mode) {
      fullscreen = true;
      current = mode;
      return true;
    }
    public boolean setWindowed(int width, int height) { fullscreen = false; return true; }
    public void setResizable(boolean resizable) {}
  }
}
