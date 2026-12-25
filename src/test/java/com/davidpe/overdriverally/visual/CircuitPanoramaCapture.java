package com.davidpe.overdriverally.visual;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ScreenUtils;
import com.davidpe.overdriverally.application.TrackSession;
import com.davidpe.overdriverally.application.garage.CarCatalog;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.track.CircuitScenery;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.infrastructure.gdx.scenery.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Developer evidence tool: whole-circuit north-up panoramas using the production world renderers.
 * The camera ignores gameplay zoom limits. No HUD, UI, timing or game-state mutation.
 * Any circuit may be passed to capture; only the CLI default is Monza.
 */
public final class CircuitPanoramaCapture {
    private CircuitPanoramaCapture() {}
    public static final int DEFAULT_WIDTH = 6400;

    /** Fits all authored visual placements and collision furniture, with a margin for runoff/shadows. */
    public static Aabb panoramaBounds(TrackDefinition definition, CircuitScenery.Mode mode) {
        Objects.requireNonNull(definition);
        Objects.requireNonNull(mode);
        var bounds = definition.track().bounds();
        Aabb result = new Aabb(bounds.minX(), bounds.minY(), bounds.maxX(), bounds.maxY());
        for (var obstacle : definition.obstacles()) result = result.union(obstacle.bounds());
        for (var tree : definition.trees()) result = result.union(tree.visualBounds());
        for (var cone : definition.cones()) result = result.union(cone.bounds());
        for (var placement : definition.scenery().placements(mode)) result = result.union(placement.bounds());
        var landscape = definition.landscape();
        for (var ground : landscape.ground()) result=result.union(ground.bounds());
        for (var tree : landscape.trees()) result=result.union(tree.visualBounds());
        for (var item : landscape.furniture()) result=result.union(item.bounds());
        return result.expanded(Math.max(320f, Math.max(result.width(),result.height()) * .025f));
    }

    /** Caller owns the returned Pixmap. A current LibGDX GL context is required. */
    public static Pixmap capture(TrackDefinition definition, CircuitScenery.Mode mode, int width) {
        if (width < 256 || width > 8192) throw new IllegalArgumentException("Panorama width must be 256..8192");
        Aabb bounds = panoramaBounds(definition, mode);
        int height = Math.max(256,(int)Math.ceil(width * bounds.height()/bounds.width()));
        if (height > 8192) throw new IllegalArgumentException("Panorama height exceeds 8192");
        var camera = new OrthographicCamera();
        float worldWidth = Math.max(bounds.width(), bounds.height() * width / height);
        float worldHeight = worldWidth * height / width;
        camera.setToOrtho(false, worldWidth, worldHeight);
        camera.position.set(bounds.centerX(),bounds.centerY(),0);
        camera.update();
        var landscape = definition.landscape();
        var placements = new ArrayList<>(definition.scenery().placements(mode));
        placements.addAll(landscape.furniture());
        var allTrees = java.util.stream.Stream.concat(definition.trees().stream(),landscape.trees().stream()).toList();
        var landscapeRenderer = new CircuitLandscapeRenderer(landscape);
        var session = new TrackSession(definition);
        if (mode == CircuitScenery.Mode.ONE_TO_ONE) session.configureDuel(3);
        List<Disposable> resources = new ArrayList<>();
        try {
            var terrain = own(resources,new PracticeTrackTerrainRenderer(definition,TerrainMaterial.RALLY_FINE));
            var pit = own(resources,new PitLaneRenderer(definition.pitLane(),TerrainMaterial.RALLY_FINE));
            var panels = own(resources,new BrakingPanelRenderer(definition.planBrakingPanels().panels()));
            var stands = own(resources,new GrandstandRenderer(definition.grandstands()));
            var guard = own(resources,new GuardBarrierRenderer(definition.runoff().barrier()));
            var scenery = own(resources,new CircuitSceneryRenderer(placements));
            var towers = own(resources,new ControlTowerRenderer());
            var cones = own(resources,new ConeRenderer());
            var trees = own(resources,new TreeRenderer());
            var birds = own(resources,new BirdRenderer());
            var grid = new StartGridRenderer(definition.startGrid());
            var batch = own(resources,new SpriteBatch());
            var shapes = own(resources,new ShapeRenderer());
            var sprites = own(resources,new AstraSpriteSheet(CarCatalog.astra().drivingArt()));
            var rivalSprites = mode == CircuitScenery.Mode.ONE_TO_ONE
                    ? own(resources,new AstraSpriteSheet(CarCatalog.trainingRival().drivingArt())) : null;
            var frame = own(resources,new FrameBuffer(Pixmap.Format.RGBA8888,width,height,false));
            frame.begin();
            try {
                ScreenUtils.clear(.09f,.10f,.13f,1f);
                terrain.render(camera);
                landscapeRenderer.render(shapes,camera);
                pit.render(camera);
                grid.drawGround(shapes,camera);
                panels.render(camera);
                stands.render(camera);
                guard.render(camera);
                scenery.render(batch,camera);
                towers.render(camera,definition.controlTowers());
                cones.render(camera,session.coneRenderStates());
                var bird = session.birdRenderState();
                birds.renderShadow(camera,bird);
                batch.setProjectionMatrix(camera.combined);
                batch.setColor(Color.WHITE);
                batch.begin();
                try {
                    session.visualSnapshot().draw(batch,sprites);
                    if (rivalSprites != null && session.trainingRivalSnapshot() != null)
                        session.trainingRivalSnapshot().draw(batch,rivalSprites);
                } finally { batch.end(); }
                grid.drawOverhead(shapes,camera,session.startLightSignal());
                trees.render(camera,allTrees);
                birds.renderSprite(camera,bird);
                if (scenery.visibleCount()!=placements.size() || trees.visibleTreeCount()!=allTrees.size()
                        || towers.visibleTowerCount()!=definition.controlTowers().size()) {
                    throw new IllegalStateException("Panorama clipped authored scenery");
                }
                Pixmap pixels = new Pixmap(width,height,Pixmap.Format.RGBA8888);
                pixels.getPixels().put(ScreenUtils.getFrameBufferPixels(0,0,width,height,true));
                pixels.getPixels().position(0);
                System.out.printf("Panorama %dx%d; %d decorations, %d trees, %d towers; world %s%n",
                        width,height,scenery.visibleCount(),trees.visibleTreeCount(),
                        towers.visibleTowerCount(),bounds);
                return pixels;
            } finally { frame.end(); }
        } finally {
            for (int i=resources.size()-1;i>=0;i--) resources.get(i).dispose();
        }
    }

    private static <T extends Disposable> T own(List<Disposable> disposables,T item) {
        disposables.add(item); return item;
    }

    /** Desktop launcher for local use: output PNG, width and mode are optional CLI arguments. */
    public static void main(String[] args) {
        String output = args.length>0 ? args[0] : "monza-panorama.png";
        int width = args.length>1 ? Integer.parseInt(args[1]) : DEFAULT_WIDTH;
        var mode = args.length>2 ? CircuitScenery.Mode.valueOf(args[2]) : CircuitScenery.Mode.FREE_TRAINING;
        var config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Overdrive Rally panorama capture");
        config.setWindowedMode(640,480);
        config.setInitialVisible(false);
        config.disableAudio(true);
        new Lwjgl3Application(new ApplicationAdapter() {
            @Override public void create() {
                try {
                    Pixmap pixmap = capture(TrackDefinition.FIRST_CIRCUIT,mode,width);
                    try {
                        FileHandle file = new FileHandle(output);
                        file.parent().mkdirs();
                        PixmapIO.writePNG(file,pixmap);
                    } finally { pixmap.dispose(); }
                } finally { Gdx.app.exit(); }
            }
        },config);
    }
}
