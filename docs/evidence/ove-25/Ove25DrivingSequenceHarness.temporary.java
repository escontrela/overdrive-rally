package com.davidpe.overdriverally.application;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Screen;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionHandler;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionRequest;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import java.util.function.DoubleConsumer;

/**
 * TEMPORARY OVE-25 driving-sequence harness (outside src; no permanent QA mode, no GL).
 *
 * <p>Drives the REAL {@link OverdriveRallyGame} / {@link Stage1Session} / {@link GameInput} through
 * three Y -> drive -> Esc -> Hall -> Y cycles. The keyboard is a scripted seam, and Y/Esc are routed
 * through {@link OverdriveRallyGame#render()} (input poll -> screen -> transition/driving ->
 * endFrame) using FAKE screens that only translate the input edges into the same transitions the real
 * screens request. <b>Screen rendering and the physical window/keyboard/focus are NOT exercised</b>;
 * this is a physics/flow seam, not a visual or physical smoke.
 */
public final class Ove25DrivingSequenceHarness {

  static final class ScriptedKeys implements GameInput.KeyState {
    final Set<Integer> down = new HashSet<>();
    final Set<Integer> edge = new HashSet<>();
    void press(int... ks) { for (int k : ks) if (down.add(k)) edge.add(k); }
    void release(int... ks) { for (int k : ks) down.remove(k); }
    void clearEdges() { edge.clear(); }
    @Override public boolean pressed(int k) { return down.contains(k); }
    @Override public boolean justPressed(int k) { return edge.contains(k); }
  }

  /** Rest screen (Welcome / Hall of Fame): Y edge -> START_STAGE_ONE, like the real screens. */
  static final class RestScreen implements Screen {
    final GameInput input;
    final ScreenTransitionHandler transitions;
    RestScreen(GameInput input, ScreenTransitionHandler transitions) {
      this.input = input;
      this.transitions = transitions;
    }
    @Override public void render(float delta) {
      if (input.justPressed(GameInput.KEY_START)) {
        transitions.onTransitionRequested(ScreenTransitionRequest.START_STAGE_ONE);
      }
    }
    @Override public void show() {}
    @Override public void resize(int w, int h) {}
    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void hide() {}
    @Override public void dispose() {}
  }

  /** Stage 1 fake: Esc edge -> EXIT_STAGE_ONE (no simulation that frame), else the driving step. */
  static final class Stage1ScreenFake implements Screen {
    final GameInput input;
    final ScreenTransitionHandler transitions;
    final DoubleConsumer driving;
    Stage1ScreenFake(GameInput input, ScreenTransitionHandler transitions, DoubleConsumer driving) {
      this.input = input;
      this.transitions = transitions;
      this.driving = driving;
    }
    @Override public void render(float delta) {
      if (input.justPressed(GameInput.KEY_EXIT)) {
        transitions.onTransitionRequested(ScreenTransitionRequest.EXIT_STAGE_ONE);
      } else {
        driving.accept(delta);
      }
    }
    @Override public void show() {}
    @Override public void resize(int w, int h) {}
    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void hide() {}
    @Override public void dispose() {}
  }

  static final class FakeFactory extends ScreenFactory {
    final GameInput input;
    final ScreenTransitionHandler transitions;
    final DoubleConsumer driving;
    FakeFactory(GameInput input, ScreenTransitionHandler transitions, DoubleConsumer driving) {
      super(input, transitions, driving);
      this.input = input;
      this.transitions = transitions;
      this.driving = driving;
    }
    @Override public Screen createWelcomeScreen() { return new RestScreen(input, transitions); }
    @Override public Screen createStage1Screen(Stage1Session s) {
      return new Stage1ScreenFake(input, transitions, driving);
    }
    @Override public Screen createHallOfFameScreen() { return new RestScreen(input, transitions); }
  }

  static OverdriveRallyGame game;
  static ScriptedKeys keys;
  static GameInput input;

  public static void main(String[] args) {
    Gdx.graphics = graphicsProxy();

    keys = new ScriptedKeys();
    input = new GameInput(keys);

    OverdriveRallyGame[] ref = new OverdriveRallyGame[1];
    ScreenTransitionHandler transitions = req -> ref[0].requestTransition(req);
    DoubleConsumer driving = delta -> ref[0].advanceDriving(delta);
    ref[0] = new OverdriveRallyGame(input, new FakeFactory(input, transitions, driving));
    game = ref[0];
    game.create();

    System.out.println("OVE25_SEQUENCE_BEGIN (seam: scripted keyboard + fake screens; no GL)");
    for (int cycle = 1; cycle <= 3; cycle++) {
      System.out.println("CYCLE " + cycle + " START");
      start();
      drive();
      exit();
      System.out.println("CYCLE " + cycle + " END");
    }
    repeatability();
    System.out.println("OVE25_SEQUENCE_END");
  }

  static void start() {
    keys.press(GameInput.KEY_START);
    render(); // Y edge -> RestScreen -> START_STAGE_ONE -> endFrame -> fresh session
    keys.release(GameInput.KEY_START);
    keys.clearEdges();
    render(); // neutral sample re-arms the driving controls
    Stage1Session s = game.session();
    System.out.println("START session=" + System.identityHashCode(s)
        + " pos=(" + f(s.astra().x()) + "," + f(s.astra().y()) + ")"
        + " v=(" + f(s.astra().velocityX()) + "," + f(s.astra().velocityY()) + ")"
        + " heading=" + f(s.astra().headingDegrees()) + " wheel=" + f(s.astra().wheelAngleDegrees()));
  }

  static void drive() {
    keys.press(GameInput.KEY_ACCELERATE_W);
    for (int i = 0; i < 480; i++) render();
    float vLong = game.session().astra().longitudinalSpeed();
    System.out.println("ACCEL maxVLong=" + f(vLong) + " (ceiling=650)");

    keys.release(GameInput.KEY_ACCELERATE_W);
    float vBeforeCoast = game.session().astra().longitudinalSpeed();
    for (int i = 0; i < 60; i++) render();
    float vAfterCoast = game.session().astra().longitudinalSpeed();
    System.out.println("COAST vLong " + f(vBeforeCoast) + " -> " + f(vAfterCoast));

    keys.press(GameInput.KEY_BRAKE_S);
    for (int i = 0; i < 240; i++) render();
    float vRest = game.session().astra().longitudinalSpeed();
    keys.release(GameInput.KEY_BRAKE_S);
    System.out.println("BRAKE vLong=" + f(vRest) + " (must be 0, no reverse)");

    keys.press(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    float heading0 = game.session().astra().headingDegrees();
    for (int i = 0; i < 360; i++) render();
    float heading1 = game.session().astra().headingDegrees();
    keys.release(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    System.out.println("TURN heading " + f(heading0) + " -> " + f(heading1)
        + " slip=" + f(game.session().astra().slipAngle())
        + " pos=(" + f(game.session().astra().x()) + "," + f(game.session().astra().y()) + ")");
  }

  static void exit() {
    keys.press(GameInput.KEY_EXIT);
    render(); // Esc edge -> Stage1ScreenFake -> EXIT_STAGE_ONE; no driving.accept -> no sim this frame
    keys.release(GameInput.KEY_EXIT);
    keys.clearEdges();
    render();
    System.out.println("EXIT -> Hall of Fame");
  }

  /** One frame through the real {@link OverdriveRallyGame#render()}. */
  static void render() {
    game.render();
  }

  static void repeatability() {
    float[] a = runConstantSequence();
    float[] b = runConstantSequence();
    boolean same = true;
    for (int i = 0; i < a.length; i++) {
      if (Math.abs(a[i] - b[i]) > 1e-3f) same = false;
    }
    System.out.println("REPEATABILITY(120Hz) same=" + same
        + " finalHeading=" + f(a[0]) + " pos=(" + f(a[1]) + "," + f(a[2]) + ")"
        + " (30/60/120 FPS determinism is covered by Stage1SessionTest)");
  }

  static float[] runConstantSequence() {
    start();
    keys.press(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    for (int i = 0; i < 240; i++) render();
    keys.release(GameInput.KEY_ACCELERATE_W, GameInput.KEY_STEER_RIGHT_D);
    float h = game.session().astra().headingDegrees();
    float x = game.session().astra().x();
    float y = game.session().astra().y();
    exit();
    return new float[] {h, x, y};
  }

  static Graphics graphicsProxy() {
    return (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
        new Class<?>[] {Graphics.class},
        (proxy, method, args) -> {
          if ("getDeltaTime".equals(method.getName())) {
            return 1f / 120f; // fixed 120 Hz frame delta
          }
          return def(method.getReturnType());
        });
  }

  static String f(float v) { return String.format("%.3f", v); }

  static Object def(Class<?> t) {
    if (!t.isPrimitive()) return null;
    if (t == boolean.class) return false;
    if (t == void.class) return null;
    if (t == char.class) return '\0';
    if (t == byte.class) return (byte) 0;
    if (t == short.class) return (short) 0;
    if (t == int.class) return 0;
    if (t == long.class) return 0L;
    if (t == float.class) return 0f;
    return 0.0;
  }
}
