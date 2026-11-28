package com.davidpe.overdriverally.application;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import com.davidpe.overdriverally.application.OverdriveRallyGame;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.ScreenFactory;
import com.davidpe.overdriverally.infrastructure.gdx.input.GameInput;
import com.davidpe.overdriverally.infrastructure.gdx.screen.ScreenTransitionHandler;
import com.davidpe.overdriverally.infrastructure.gdx.screen.Stage1Screen;
import java.util.HashSet;
import java.util.Set;

/**
 * TEMPORARY OVE-13 flow smoke harness (not part of the shipped product; no permanent QA mode).
 * Drives the REAL {@link OverdriveRallyGame} + {@link ScreenFactory} + {@link Stage1Screen} through
 * the real render loop (Y -> Stage1 -> Esc -> Hall -> Y), with camera keys, a >10s idle in Stage1,
 * and several entries/exits. Keyboard is scripted through the documented {@link GameInput.KeyState}
 * seam (the same seam the unit tests use); rendering is real GL. Saved here only as evidence; NOT
 * compiled into src or target.
 */
public final class Ove13FlowSmokeHarness {
    static String outDir;
    static OverdriveRallyGame game;
    static ScriptedKeys keys;
    static CountingFactory factory;

    static int frame = 0;
    static int idleFramesLeft = 0;
    static boolean done = false;
    static String captureName = null;
    static String expectLevel = null;

    static final class ScriptedKeys implements GameInput.KeyState {
        final Set<Integer> down = new HashSet<>();
        final Set<Integer> edge = new HashSet<>();
        void press(int key) { if (down.add(key)) edge.add(key); }
        void release(int key) { down.remove(key); edge.remove(key); }
        @Override public boolean pressed(int key) { return down.contains(key); }
        @Override public boolean justPressed(int key) { return edge.contains(key); }
    }

    static final class CountingFactory extends ScreenFactory {
        int stage1Created = 0;
        CountingFactory(GameInput input, ScreenTransitionHandler h) { super(input, h); }
        @Override public Screen createStage1Screen() {
            stage1Created++;
            System.out.println("SCREEN createStage1Screen #" + stage1Created);
            return super.createStage1Screen();
        }
    }

    public static void main(String[] args) {
        outDir = args[0];
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("ove13-flow-smoke-temp");
        config.setWindowedMode(800, 600);
        config.setInitialVisible(false);
        config.setHdpiMode(HdpiMode.Pixels);
        config.useVsync(true);
        config.setForegroundFPS(60);
        new Lwjgl3Application(new ApplicationAdapter() {
            @Override public void create() {
                try {
                    keys = new ScriptedKeys();
                    GameInput input = new GameInput(keys);
                    // Forward transitions to the composition root (package-private requestTransition).
                    factory = new CountingFactory(input, request -> game.requestTransition(request));
                    game = new OverdriveRallyGame(input, factory);
                    game.create();
                    System.out.println("SCREEN initial=" + screenName());
                } catch (Throwable t) {
                    t.printStackTrace();
                    System.exit(2);
                }
            }
            @Override public void render() {
                if (done) return;
                try {
                    frame++;
                    plan();          // decide keys / capture / expectation for this frame
                    if (done) return;
                    if (captureName != null) {
                        capture();   // binds FBO, calls game.render() once, reads back
                    } else {
                        game.render();
                    }
                    assertLevel();
                } catch (Throwable t) {
                    t.printStackTrace();
                    System.exit(2);
                }
            }
        }, config);
    }

    static String screenName() {
        Screen s = game.getScreen();
        return s == null ? "null" : s.getClass().getSimpleName();
    }

    static Stage1Screen stage1() {
        return (Stage1Screen) game.getScreen();
    }

    static void plan() {
        captureName = null;
        expectLevel = null;

        if (frame == 1) {
            captureName = "flow-01-welcome";
            System.out.println("FRAME " + frame + " screen=" + screenName());
        } else if (frame == 2) {
            keys.press(GameInput.KEY_START); // Y -> Stage1 (applied at end of this frame)
        } else if (frame == 3) {
            captureName = "flow-02-stage1-cercana";
            expectLevel = "CERCANA";
            System.out.println("FRAME " + frame + " screen=" + screenName());
        } else if (frame == 4) {
            keys.press(GameInput.KEY_CAMERA_ZOOM_OUT); // PageUp -> Media
        } else if (frame == 5) {
            captureName = "flow-03-stage1-media";
            expectLevel = "MEDIA";
            keys.release(GameInput.KEY_CAMERA_ZOOM_OUT); // release before re-press
            System.out.println("FRAME " + frame + " screen=" + screenName());
        } else if (frame == 6) {
            keys.press(GameInput.KEY_CAMERA_ZOOM_OUT); // PageUp -> Lejana
        } else if (frame == 7) {
            captureName = "flow-04-stage1-lejana";
            expectLevel = "LEJANA";
            keys.release(GameInput.KEY_CAMERA_ZOOM_OUT);
            System.out.println("FRAME " + frame + " screen=" + screenName());
        } else if (frame == 8) {
            keys.press(GameInput.KEY_CAMERA_ZOOM_OUT); // PageUp at extreme: stays Lejana
        } else if (frame == 9) {
            expectLevel = "LEJANA";
            System.out.println("FRAME " + frame + " screen=" + screenName() + " (PageUp at extreme, stays Lejana)");
            idleFramesLeft = 660; // >10s at ~60fps inside Stage1; no rotation expected
            keys.release(GameInput.KEY_CAMERA_ZOOM_OUT);
        } else if (idleFramesLeft > 0) {
            idleFramesLeft--;
            if (idleFramesLeft == 0) {
                System.out.println("IDLE done: " + (frame - 9) + " frames (>10s) in Stage1; screen="
                        + screenName() + " (must stay Stage1; no rotation)");
            }
        } else if (frame == 670) {
            keys.release(GameInput.KEY_START); // Y no longer held
            keys.press(GameInput.KEY_EXIT);    // Esc -> Hall (cycle 1 exit)
        } else if (frame == 671) {
            captureName = "flow-05-hall-of-fame";
            System.out.println("FRAME " + frame + " screen=" + screenName());
        } else if (frame == 672) {
            keys.release(GameInput.KEY_EXIT);  // release Esc before pressing Y again
            keys.press(GameInput.KEY_START);   // Y again -> Stage1 (zoom preserved)
        } else if (frame == 673) {
            captureName = "flow-06-stage1-reenter-lejana";
            expectLevel = "LEJANA";
            System.out.println("FRAME " + frame + " screen=" + screenName() + " (re-enter, zoom preserved)");
        } else if (frame == 674) {
            keys.release(GameInput.KEY_START);
            keys.press(GameInput.KEY_EXIT); // Esc -> Hall (cycle 2 exit)
        } else if (frame == 675) {
            System.out.println("FRAME " + frame + " screen=" + screenName() + " (cycle 2 exit)");
        } else if (frame == 676) {
            keys.release(GameInput.KEY_EXIT);  // release Esc before pressing Y again
            keys.press(GameInput.KEY_START);   // Y (cycle 3 entry)
        } else if (frame == 677) {
            System.out.println("FRAME " + frame + " screen=" + screenName() + " (cycle 3 entry)");
        } else if (frame == 678) {
            keys.release(GameInput.KEY_START);
            keys.press(GameInput.KEY_EXIT); // Esc (cycle 3 exit)
        } else if (frame == 679) {
            System.out.println("FRAME " + frame + " screen=" + screenName() + " (cycle 3 exit)");
        } else if (frame == 680) {
            System.out.println("SCREEN totalStage1Created=" + factory.stage1Created);
            System.out.println("SCREEN final=" + screenName());
            game.dispose();
            done = true;
            System.out.println("OVE13_FLOW_SMOKE_DONE clean close (no exceptions)");
            Gdx.app.exit();
        }
    }

    static void assertLevel() {
        if (expectLevel == null) return;
        CameraDistance actual = stage1().cameraDistance();
        boolean ok = actual.name().equals(expectLevel);
        System.out.println("LEVEL expected=" + expectLevel + " actual=" + actual + " " + (ok ? "OK" : "FAIL"));
        if (!ok) throw new IllegalStateException("expected " + expectLevel + " got " + actual);
    }

    static void capture() {
        FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, 800, 600, true);
        fbo.begin();
        Gdx.gl.glViewport(0, 0, 800, 600);
        game.render(); // render the active screen once into the FBO
        Pixmap pm = Pixmap.createFromFrameBuffer(0, 0, 800, 600);
        fbo.end();
        Pixmap flipped = flipVertical(pm);
        pm.dispose();
        PixmapIO.writePNG(Gdx.files.absolute(outDir + "/" + captureName + ".png"), flipped);
        flipped.dispose();
        fbo.dispose();
        System.out.println("captured " + captureName);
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
