import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.VideoDisplaySettings;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.VideoSettingsScreen;
import com.davidpe.overdriverally.infrastructure.gdx.screen.WelcomeScreen;
import java.util.ArrayList;
import java.util.List;

/** Temporary OVE-32 GL evidence harness; not part of the shipped product. */
final class Ove32SettingsHarness {
  private static String outDir;
  private static Screen screen;

  public static void main(String[] args) {
    outDir = args[0];
    Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
    config.setTitle("ove32-settings-qa-temp");
    config.setWindowedMode(64, 64);
    config.setInitialVisible(false);
    config.setHdpiMode(HdpiMode.Pixels);
    new Lwjgl3Application(new ApplicationAdapter() {
      @Override public void create() {
        try {
          runScenario();
          System.out.println("OVE32_SETTINGS_QA_DONE " + outDir);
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
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);
    screen = new VideoSettingsScreen(input, request -> {},
        new VideoDisplaySettings(new SimulatedVideoSettings()));
    screen.show();
    capture("settings-4x3-800x600", 800, 600);
    capture("settings-16x9-1280x720", 1280, 720);
    capture("settings-16x10-1280x800", 1280, 800);
    for (int i = 0; i < 23; i++) press(input, keys, GameInput.KEY_DOWN);
    capture("settings-long-list-scroll-800x600", 800, 600);
    screen.dispose();

    keys = new FakeKeys();
    input = new GameInput(keys);
    screen = new WelcomeScreen(input, request -> {});
    capture("welcome-menu-800x600", 800, 600);
  }

  private static void press(GameInput input, FakeKeys keys, int key) {
    keys.edge = key;
    input.poll();
    screen.render(0.016f);
    keys.edge = -1;
    input.poll();
  }

  private static void capture(String name, int width, int height) {
    screen.resize(width, height);
    FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, true);
    fbo.begin();
    Gdx.gl.glViewport(0, 0, width, height);
    screen.render(0.016f);
    Pixmap source = Pixmap.createFromFrameBuffer(0, 0, width, height);
    fbo.end();
    Pixmap flipped = flipVertical(source);
    source.dispose();
    PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + name + ".png"), flipped);
    flipped.dispose();
    fbo.dispose();
    System.out.println("captured " + name + " " + width + "x" + height);
  }

  private static final class FakeKeys implements GameInput.KeyState {
    int edge = -1;
    public boolean pressed(int key) { return false; }
    public boolean justPressed(int key) { return edge == key; }
  }

  private static Pixmap flipVertical(Pixmap source) {
    Pixmap flipped = new Pixmap(source.getWidth(), source.getHeight(), source.getFormat());
    for (int y = 0; y < source.getHeight(); y++) {
      for (int x = 0; x < source.getWidth(); x++) {
        flipped.drawPixel(x, source.getHeight() - 1 - y, source.getPixel(x, y));
      }
    }
    return flipped;
  }

  private static final class SimulatedVideoSettings implements VideoDisplaySettings.DisplayBackend {
    private static final List<VideoDisplaySettings.VideoMode> MODES = modes();

    private static List<VideoDisplaySettings.VideoMode> modes() {
      List<VideoDisplaySettings.VideoMode> modes = new ArrayList<>();
      for (int i = 0; i < 23; i++) modes.add(
          new VideoDisplaySettings.VideoMode(800 + i * 10, 600 + i * 5, 60));
      return List.copyOf(modes);
    }

    public String monitorName() { return "Simulated monitor (OVE-32 evidence)"; }
    public List<VideoDisplaySettings.VideoMode> advertisedModes() { return MODES; }
    public VideoDisplaySettings.VideoMode currentDisplayMode() { return MODES.get(2); }
    public boolean fullscreen() { return true; }
    public int logicalWidth() { return 1920; }
    public int logicalHeight() { return 1080; }
    public int framebufferWidth() { return 1920; }
    public int framebufferHeight() { return 1080; }
    public boolean supportsDisplayModeChange() { return true; }
    public boolean setFullscreen(VideoDisplaySettings.VideoMode mode) { return true; }
    public boolean setWindowed(int width, int height) { return true; }
    public void setResizable(boolean resizable) {}
  }
}
