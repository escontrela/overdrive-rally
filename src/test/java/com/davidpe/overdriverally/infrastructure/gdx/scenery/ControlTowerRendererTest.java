package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.davidpe.overdriverally.domain.track.ControlTowerPlacement;
import com.davidpe.overdriverally.domain.track.PracticeTrack;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.infrastructure.gdx.CameraDistance;
import com.davidpe.overdriverally.infrastructure.gdx.HeadlessGdx;
import java.io.File;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** OVE-160–OVE-164: cached control-tower renderer, culling by visual bounds, all five camera
 * levels, and the full resource lifecycle. */
class ControlTowerRendererTest {

    private static Files previousFiles;

    @BeforeAll
    static void install() {
        HeadlessGdx.install();
        previousFiles = Gdx.files;
        Gdx.files = (Files) Proxy.newProxyInstance(
                Files.class.getClassLoader(), new Class<?>[] {Files.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("internal") && args != null && args.length == 1) {
                        return new FileHandle(new File("src/main/resources", (String) args[0]));
                    }
                    return null;
                });
    }

    @AfterAll
    static void restore() {
        Gdx.files = previousFiles;
        HeadlessGdx.restore();
    }

    @Test
    void drawsVisibleTowersAndCullsTheRest() {
        ControlTowerRenderer renderer = new ControlTowerRenderer();
        try {
            List<ControlTowerPlacement> towers = TrackDefinition.FIRST_CIRCUIT.controlTowers();
            OrthographicCamera camera = new OrthographicCamera();
            camera.setToOrtho(false, 800f, 600f);
            ControlTowerPlacement first = towers.get(0);
            camera.position.set(first.centerX(), first.centerY(), 0f);
            camera.update();
            renderer.render(camera, towers);
            assertEquals(1, renderer.visibleTowerCount(), "only the framed tower is visible");
            assertEquals(1, renderer.drawnTowerCount());

            camera.position.set(1_000_000f, 1_000_000f, 0f);
            camera.update();
            renderer.render(camera, towers);
            assertEquals(0, renderer.visibleTowerCount());
            assertEquals(0, renderer.drawnTowerCount());
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void bothTowersEnterTheViewportAtEveryCameraDistance() {
        // OVE-163/OVE-164: with the car on the centreline abreast of a tower, part of its
        // sprite (the glazed near edge) must intersect the 800x600 logical viewport at all
        // five CameraDistance levels, closer levels included.
        ControlTowerRenderer renderer = new ControlTowerRenderer();
        try {
            PracticeTrack track = PracticeTrack.FIRST_CIRCUIT;
            for (ControlTowerPlacement tower :
                    TrackDefinition.FIRST_CIRCUIT.controlTowers()) {
                TrackPoint car = track.pointAt(tower.progress());
                for (CameraDistance distance : CameraDistance.values()) {
                    OrthographicCamera camera = new OrthographicCamera();
                    camera.setToOrtho(false, 800f, 600f);
                    camera.zoom = distance.zoomFactor();
                    camera.position.set(car.x(), car.y(), 0f);
                    camera.update();
                    renderer.render(camera, List.of(tower));
                    assertEquals(1, renderer.visibleTowerCount(),
                            tower.id() + " visible at " + distance);
                    assertEquals(1, renderer.drawnTowerCount(),
                            tower.id() + " drawn at " + distance);
                }
            }
        } finally {
            renderer.dispose();
        }
    }

    @Test
    void disposeIsIdempotentAndRenderAfterDisposeFails() {
        ControlTowerRenderer renderer = new ControlTowerRenderer();
        OrthographicCamera camera = new OrthographicCamera();
        camera.setToOrtho(false, 800f, 600f);
        camera.update();
        renderer.dispose();
        renderer.dispose();
        assertThrows(IllegalStateException.class,
                () -> renderer.render(camera, TrackDefinition.FIRST_CIRCUIT.controlTowers()));
    }
}
