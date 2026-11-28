package com.davidpe.overdriverally.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import com.davidpe.overdriverally.domain.player.SurfaceSampler;
import com.davidpe.overdriverally.domain.track.OvalTrack;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import org.junit.jupiter.api.Test;

/** OVE-23: suspension coordination (focus + pause reasons), neutral rearm and delta discard. */
class SessionSuspensionTest {

  private static final DrivingActions THROTTLE = new DrivingActions(1f, 0f, 0f, false);

  /** Simulated keyboard; only held state is needed (driving keys are held-only). */
  private static final class FakeKeys implements GameInput.KeyState {
    final boolean[] down = new boolean[Input.Keys.MAX_KEYCODE + 1];
    void hold(int... keys) { for (int k : keys) down[k] = true; }
    void release(int... keys) { for (int k : keys) down[k] = false; }
    @Override public boolean pressed(int key) { return down[key]; }
    @Override public boolean justPressed(int key) { return false; }
  }

  private static final class Rig {
    final FakeKeys keys = new FakeKeys();
    final GameInput input = new GameInput(keys);
    final Stage1Session session = new Stage1Session(new Astra(450f, -80f),
        new SurfaceSampler(new TrackSurface(OvalTrack.FIRST_CIRCUIT)));
    final SessionSuspension suspension =
        new SessionSuspension(() -> { input.suspend(); session.pause(); });
  }

  @Test
  void focusLostSuspendsAndNeutralizesDriving() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_HANDBRAKE);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());
    assertTrue(rig.input.drivingActions().handbrake());

    rig.suspension.focusLost();
    assertTrue(rig.suspension.isSuspended());
    assertTrue(rig.suspension.isFocusLost());
    assertFalse(rig.suspension.isPaused());

    rig.input.poll();
    assertEquals(0f, rig.input.drivingActions().throttle(), "actions released");
    assertFalse(rig.input.drivingActions().handbrake());
    assertTrue(rig.input.neutralRequired());
  }

  @Test
  void suspendEmptiesSessionAccumulator() {
    Rig rig = new Rig();
    rig.session.step(THROTTLE, 1.0 / 240.0); // partial step -> leftover accumulator
    assertTrue(rig.session.alpha() > 0f);

    rig.suspension.focusLost();
    assertEquals(0f, rig.session.alpha(), 0f, "accumulator emptied on suspend");
  }

  @Test
  void regainWithHeldKeyDoesNotRearm() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_ACCELERATE_W);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());

    rig.suspension.focusLost();
    rig.suspension.focusGained();
    assertFalse(rig.suspension.isSuspended());

    rig.input.poll();
    assertEquals(0f, rig.input.drivingActions().throttle(), "still neutralized");
    assertTrue(rig.input.neutralRequired(), "W still held -> not neutral");
  }

  @Test
  void releasingOneAliasIsNotNeutralThenNeutralSampleRearms() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_ACCELERATE_W, GameInput.KEY_ACCELERATE_UP);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());

    rig.suspension.focusLost();

    // release W while UP is still held: NOT a neutral sample
    rig.keys.release(GameInput.KEY_ACCELERATE_W);
    rig.input.poll();
    assertTrue(rig.input.neutralRequired(), "UP still held -> not neutral");

    // release UP: neutral sample -> rearm
    rig.keys.release(GameInput.KEY_ACCELERATE_UP);
    rig.input.poll();
    assertFalse(rig.input.neutralRequired());

    // fresh press drives again
    rig.keys.hold(GameInput.KEY_ACCELERATE_W);
    rig.input.poll();
    assertEquals(1f, rig.input.drivingActions().throttle());
  }

  @Test
  void pauseAndFocusInterleaveWithoutPrematureResume() {
    Rig rig = new Rig();
    rig.suspension.pause();
    assertTrue(rig.suspension.isSuspended());

    rig.suspension.focusLost();
    assertTrue(rig.suspension.isSuspended());

    rig.suspension.focusGained();
    assertTrue(rig.suspension.isSuspended(), "still paused");

    rig.suspension.resume();
    assertFalse(rig.suspension.isSuspended());
    assertTrue(rig.suspension.discardNextDelta(), "resume flags delta discard");
  }

  @Test
  void firstLongDeltaAfterResumeIsDiscarded() {
    Rig rig = new Rig();
    rig.suspension.pause();
    rig.suspension.resume();
    assertTrue(rig.suspension.discardNextDelta());

    float before = rig.session.astra().y();
    // simulate the render loop consuming the discard flag
    rig.input.poll();
    double delta = 5.0;
    if (rig.suspension.discardNextDelta()) {
      rig.suspension.clearDiscardNextDelta();
      delta = 0.0;
    }
    if (!rig.suspension.isSuspended()) {
      rig.session.step(rig.input.drivingActions(), delta);
    }
    assertEquals(before, rig.session.astra().y(), 0f, "inactive time not simulated");
    assertFalse(rig.suspension.discardNextDelta());
  }

  @Test
  void escKeepsPriorityDuringSuspension() {
    Rig rig = new Rig();
    rig.keys.hold(GameInput.KEY_EXIT);
    rig.input.poll();
    assertTrue(rig.input.justPressed(GameInput.KEY_EXIT));

    rig.suspension.focusLost(); // suspend neutralizes driving, not edge keys
    assertTrue(rig.input.justPressed(GameInput.KEY_EXIT), "Esc edge survives suspension");
  }

  @Test
  void gameRoutesFocusAndPauseToSuspension() {
    OverdriveRallyGame game = new OverdriveRallyGame(new GameInput(new FakeKeys()));
    game.focusLost();
    assertTrue(game.isSuspended());
    game.focusGained();
    assertFalse(game.isSuspended());
    game.pause();
    assertTrue(game.isSuspended());
    game.resume();
    assertFalse(game.isSuspended());
  }

  /** Simulates the production render loop's driving part (OVE-24 will do the same). */
  private static void renderFrame(GameInput input, OverdriveRallyGame game, double delta) {
    input.poll();
    if (game.discardNextDelta()) {
      game.clearDiscardNextDelta();
      delta = 0.0;
    }
    if (!game.isSuspended()) {
      game.session().step(input.drivingActions(), delta);
    }
  }

  @Test
  void productionPathNeutralizesAndEmptiesAccumulatorOnFocusLost() {
    GameInput input = new GameInput(new FakeKeys());
    OverdriveRallyGame game = new OverdriveRallyGame(input);

    game.session().step(THROTTLE, 1.0 / 240.0); // partial step -> leftover accumulator
    assertTrue(game.session().alpha() > 0f);

    game.focusLost();
    assertTrue(game.isSuspended());
    assertTrue(input.neutralRequired(), "controls neutralized on focus loss");
    assertEquals(0f, game.session().alpha(), 0f, "accumulator emptied on focus loss");
  }

  @Test
  void productionPathDiscardsFirstDeltaAndSkipsStepsWhileSuspended() {
    FakeKeys keys = new FakeKeys();
    GameInput input = new GameInput(keys);
    OverdriveRallyGame game = new OverdriveRallyGame(input);
    keys.hold(GameInput.KEY_ACCELERATE_W);

    game.focusLost();
    game.focusGained();
    assertTrue(game.discardNextDelta(), "resume flags delta discard");
    assertTrue(input.neutralRequired(), "W still held -> not neutral");

    // while suspended, the render loop must not simulate steps
    game.focusLost();
    float before = game.session().astra().y();
    renderFrame(input, game, 1.0 / 60.0);
    assertEquals(before, game.session().astra().y(), 0f, "no steps while suspended");

    // resume: first long frame's delta is discarded, so no time jump
    game.focusGained();
    float beforeResume = game.session().astra().y();
    renderFrame(input, game, 5.0);
    assertEquals(beforeResume, game.session().astra().y(), 0f, "inactive time not simulated");

    // neutral sample then a fresh press -> driving resumes
    keys.release(GameInput.KEY_ACCELERATE_W);
    renderFrame(input, game, 1.0 / 60.0);
    assertFalse(input.neutralRequired());
    keys.hold(GameInput.KEY_ACCELERATE_W);
    float beforeDrive = game.session().astra().y();
    renderFrame(input, game, 1.0 / 60.0);
    assertTrue(game.session().astra().y() > beforeDrive, "drives again after neutral rearm");
  }
}
