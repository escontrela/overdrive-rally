package com.davidpe.overdriverally.domain.track;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.Stage1Session;
import com.davidpe.overdriverally.domain.collision.Aabb;
import com.davidpe.overdriverally.domain.collision.ConvexPolygon;
import com.davidpe.overdriverally.domain.collision.Vec2;
import com.davidpe.overdriverally.domain.player.Astra;
import com.davidpe.overdriverally.domain.player.DrivingActions;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * OVE-160–OVE-164: twin elevated oval control towers at both ends of the start/finish straight
 * (north = first-chicane end, south = Parabolica-exit end). Their whole footprint stays on the
 * reserved-straight grass — never on asphalt/kerb, the drivable pit band, authoritative sand,
 * the guard barrier or any furniture — the glazed frontage faces the straight, the twins
 * differ only by mirroring, the solid stadium is published in the shared obstacle list without
 * changing the layout revision, and the measured asset fractions still match the PNG.
 */
class PracticeTrackControlTowersTest {

    private static final PracticeTrack TRACK = PracticeTrack.FIRST_CIRCUIT;
    private static final TrackDefinition DEFINITION = TrackDefinition.FIRST_CIRCUIT;
    private static final float EPS = 1.0e-3f;

    @Test
    void twinTowersAnchorBothEndsOfTheReservedStraightOutside() {
        List<ControlTowerPlacement> towers = DEFINITION.controlTowers();
        assertEquals(2, towers.size());
        ProgressInterval straight = PracticeTrackRunoffs.metaStraightInterval(TRACK);

        ControlTowerPlacement north = towers.get(0);
        ControlTowerPlacement south = towers.get(1);
        assertEquals(PracticeTrackControlTowers.NORTH_TOWER_ID, north.id());
        assertEquals(PracticeTrackControlTowers.SOUTH_TOWER_ID, south.id());
        assertEquals(PracticeTrackControlTowers.FIRST_CHICANE_PROGRESS, north.progress(), EPS);
        assertEquals(PracticeTrackControlTowers.PARABOLICA_EXIT_PROGRESS, south.progress(), EPS);
        assertTrue(straight.contains(north.progress()), "north anchor on the finish straight");
        assertTrue(straight.contains(south.progress()), "south anchor on the finish straight");

        for (ControlTowerPlacement tower : towers) {
            assertEquals(PracticeTrackControlTowers.LATERAL_OFFSET, tower.lateralOffset(), EPS);
            TrackPoint centre = TRACK.pointAt(tower.progress());
            TrackPoint tangent = TRACK.tangentAt(tower.progress());
            assertEquals(centre.x() - tangent.y() * tower.lateralOffset(),
                    tower.centerX(), EPS, tower.id() + " centre from progress+lateral");
            assertEquals(centre.y() + tangent.x() * tower.lateralOffset(),
                    tower.centerY(), EPS, tower.id() + " centre from progress+lateral");
            assertEquals(TrackDefinition.headingDegrees(tangent),
                    tower.headingDegrees(), EPS, tower.id() + " long axis follows the tangent");
            // Glazed frontage is the sprite local -Y side; after the sprite rotation it must
            // point from the tower back toward the centreline (opposite the left/outside side).
            double rotation = Math.toRadians(tower.spriteRotationDegrees());
            float glazeX = (float) Math.sin(rotation);
            float glazeY = (float) -Math.cos(rotation);
            float toTrackX = centre.x() - tower.centerX();
            float toTrackY = centre.y() - tower.centerY();
            assertTrue(glazeX * toTrackX + glazeY * toTrackY > 0f,
                    tower.id() + " glazed frontage faces the straight");
            assertEquals(ControlTowerVariant.OVAL_V1, tower.variant());
            assertEquals(PracticeTrackControlTowers.DRAWN_LENGTH, tower.drawnLength(), EPS);
            assertEquals(PracticeTrackControlTowers.DRAWN_LENGTH * 724f / 2172f,
                    tower.drawnDepth(), EPS);
            assertEquals(tower.drawnLength() * tower.variant().visibleWidthFraction(),
                    tower.footprintLength(), EPS);
            assertEquals(tower.drawnDepth() * tower.variant().visibleHeightFraction(),
                    tower.footprintDepth(), EPS);
        }

        // Twins share dimensions but are not exact copies: only the mirror flag differs.
        assertFalse(north.mirrored(), "north tower keeps the stair at its local right end");
        assertTrue(south.mirrored(), "south tower mirrors the stair to the opposite end");
        assertEquals(north.drawnLength(), south.drawnLength(), EPS);
        assertEquals(north.footprintLength(), south.footprintLength(), EPS);
        assertEquals(north.footprintDepth(), south.footprintDepth(), EPS);
        assertTrue(Math.abs(north.centerX() - south.centerX()) > 5000f,
                "towers stand at opposite ends of the straight");
    }

    @Test
    void everyFootprintSampleStaysOffAsphaltPitSandAndBarrier() {
        TrackSurface surface = new TrackSurface(TRACK, DEFINITION.runoff().sand(),
                DEFINITION.pitLane());
        float forbidden = TRACK.halfWidth() + TrackSurface.KERB_WIDTH
                + PracticeTrackControlTowers.MIN_TRACK_CLEARANCE;
        for (ControlTowerPlacement tower : DEFINITION.controlTowers()) {
            ConvexPolygon piece = tower.pieces().get(0);
            for (int i = 0; i < piece.vertices().size(); i++) {
                Vec2 first = piece.vertex(i);
                Vec2 second = piece.vertex((i + 1) % piece.vertices().size());
                assertSampleClear(surface, forbidden, tower,
                        first.x(), first.y());
                assertSampleClear(surface, forbidden, tower,
                        (first.x() + second.x()) * 0.5f, (first.y() + second.y()) * 0.5f);
            }
            assertSampleClear(surface, forbidden, tower,
                    piece.centroid().x(), piece.centroid().y());
            assertSampleClear(surface, forbidden, tower, tower.centerX(), tower.centerY());
            // The full drawn sprite rectangle (padding included) also stays off the route.
            Aabb visual = tower.visualBounds();
            for (float[] corner : new float[][] {
                    {visual.minX(), visual.minY()}, {visual.minX(), visual.maxY()},
                    {visual.maxX(), visual.minY()}, {visual.maxX(), visual.maxY()}}) {
                assertFalse(surface.isAsphaltLike(corner[0], corner[1]),
                        tower.id() + " sprite corner on asphalt/kerb");
                assertFalse(DEFINITION.pitLane().isDrivable(corner[0], corner[1]),
                        tower.id() + " sprite corner in the pit band");
                assertFalse(surface.isSand(corner[0], corner[1]),
                        tower.id() + " sprite corner on sand");
            }
        }
    }

    @Test
    void footprintsClearFurniturePanelsGatesSpawnAndFinish() {
        for (ControlTowerPlacement tower : DEFINITION.controlTowers()) {
            for (var obstacle : DEFINITION.obstacles()) {
                if (obstacle.id().equals(tower.id())) {
                    continue;
                }
                float gap = aabbGap(tower.bounds(), obstacle.bounds());
                assertTrue(gap >= 250f,
                        tower.id() + " clears " + obstacle.id() + ": gap " + gap);
            }
            for (BrakingPanel panel : DEFINITION.planBrakingPanels().panels()) {
                float distance = (float) Math.hypot(
                        tower.centerX() - panel.position().x(),
                        tower.centerY() - panel.position().y());
                assertTrue(distance >= 320f,
                        tower.id() + " clears braking panel " + panel.zoneId()
                                + " " + panel.metres() + "m: " + distance);
            }
            for (TrackGate gate : TRACK.checkpoints()) {
                float distance = segmentDistance(tower.centerX(), tower.centerY(),
                        gate.start(), gate.end());
                assertTrue(distance >= 600f,
                        tower.id() + " clears gate " + gate.id() + ": " + distance);
            }
            float spawnDistance = (float) Math.hypot(tower.centerX()
                    - DEFINITION.spawn().position().x(), tower.centerY()
                    - DEFINITION.spawn().position().y());
            assertTrue(spawnDistance >= 2000f, tower.id() + " clears the spawn");
            float finishDistance = segmentDistance(tower.centerX(), tower.centerY(),
                    DEFINITION.finishLine().start(), DEFINITION.finishLine().end());
            assertTrue(finishDistance >= 2000f, tower.id() + " clears the finish line");
        }
    }

    @Test
    void stadiumsAreSharedObstaclesAndThePlanIsDeterministicAndOffRoute() {
        List<ControlTowerPlacement> towers = DEFINITION.controlTowers();
        List<String> obstacleIds = DEFINITION.obstacles().stream()
                .map(obstacle -> obstacle.id()).toList();
        for (ControlTowerPlacement tower : towers) {
            assertTrue(obstacleIds.contains(tower.id()),
                    "tower obstacle published for " + tower.id());
            assertEquals(1, tower.pieces().size());
            assertEquals(tower.footprintDepth(), tower.minimumThickness(), EPS);
            assertTrue(tower.bounds().contains(tower.centerX(), tower.centerY()),
                    "stadium is centred on the placement: " + tower.id());
            assertTrue(tower.material().restitution() >= 0f
                    && tower.material().restitution() <= 1f);
            assertTrue(tower.material().friction() >= 0f && tower.material().friction() <= 1f);
            // Solid furniture off the valid route, like the OVE-138 trees: no revision bump.
            assertEquals("practice-track-monza-v9", DEFINITION.id());
        }
        List<ControlTowerPlacement> again = PracticeTrackControlTowers.create(TRACK,
                DEFINITION.pitLane());
        assertEquals(towers, again);
    }

    @Test
    void drivingIntoATowerStopsAgainstTheStadiumFootprint() {
        ControlTowerPlacement target = DEFINITION.controlTowers().get(0);
        Stage1Session session = new Stage1Session(DEFINITION);
        Astra astra = session.astra();
        astra.setPosition(target.centerX() - 420f, target.centerY());
        astra.setHeadingDegrees(90f);
        astra.setVelocity(0f, 0f);
        DrivingActions throttle = new DrivingActions(1f, 0f, 0f, false);
        float minimumCentreDistance = Float.MAX_VALUE;
        for (int frame = 0; frame < 600; frame++) {
            session.step(throttle, 1f / 60f);
            minimumCentreDistance = Math.min(minimumCentreDistance,
                    (float) Math.hypot(astra.x() - target.centerX(),
                            astra.y() - target.centerY()));
            assertTrue(Float.isFinite(astra.x()) && Float.isFinite(astra.y()),
                    "car stays finite against the tower at frame " + frame);
        }
        assertTrue(minimumCentreDistance >= target.footprintLength() / 2f,
                "car centre never enters the stadium: " + minimumCentreDistance);
        assertTrue(minimumCentreDistance < 420f, "the car actually reached the tower");
    }

    @Test
    void variantFractionsCoverTheMeasuredSilhouetteAndMatteIsClean() throws Exception {
        for (ControlTowerVariant variant : ControlTowerVariant.values()) {
            BufferedImage image = load(variant.texturePath());
            assertEquals(variant.imageWidthPx(), image.getWidth(), variant.id());
            assertEquals(variant.imageHeightPx(), image.getHeight(), variant.id());
            assertTrue(image.getColorModel().hasAlpha(), variant.id() + " carries alpha");
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = -1;
            int maxY = -1;
            int saturatedStrays = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int argb = image.getRGB(x, y);
                    int alpha = (argb >>> 24) & 0xff;
                    int red = (argb >>> 16) & 0xff;
                    int green = (argb >>> 8) & 0xff;
                    int blue = argb & 0xff;
                    if (alpha > 10) {
                        minX = Math.min(minX, x);
                        maxX = Math.max(maxX, x);
                        minY = Math.min(minY, y);
                        maxY = Math.max(maxY, y);
                    } else if (alpha > 0) {
                        int saturation = Math.max(red, Math.max(green, blue))
                                - Math.min(red, Math.min(green, blue));
                        if (saturation > 110) {
                            saturatedStrays++;
                        }
                    }
                }
            }
            assertEquals(0, saturatedStrays,
                    variant.id() + " low-alpha matte carries no coloured strays (OVE-160 "
                            + "prepare script zeroes their RGB)");
            float measuredWidth = (maxX - minX + 1f) / variant.imageWidthPx();
            float measuredHeight = (maxY - minY + 1f) / variant.imageHeightPx();
            assertEquals(variant.visibleWidthFraction(), measuredWidth, 0.002f,
                    variant.id() + " visible width fraction matches the silhouette");
            assertEquals(variant.visibleHeightFraction(), measuredHeight, 0.002f,
                    variant.id() + " visible height fraction matches the silhouette");
        }
    }

    @Test
    void placementRejectsInvalidData() {
        assertThrows(IllegalArgumentException.class, () -> new ControlTowerPlacement(" ",
                ControlTowerVariant.OVAL_V1, 0f, 300f, 0f, 0f, 270f, 180f, false, 440f, 146.7f));
        assertThrows(NullPointerException.class, () -> new ControlTowerPlacement("CT-1",
                null, 0f, 300f, 0f, 0f, 270f, 180f, false, 440f, 146.7f));
        assertThrows(IllegalArgumentException.class, () -> new ControlTowerPlacement("CT-1",
                ControlTowerVariant.OVAL_V1, Float.NaN, 300f, 0f, 0f, 270f, 180f, false,
                440f, 146.7f));
        assertThrows(IllegalArgumentException.class, () -> new ControlTowerPlacement("CT-1",
                ControlTowerVariant.OVAL_V1, 0f, 300f, 0f, 0f, 270f, 180f, false, 0f, 146.7f));
        assertThrows(IllegalArgumentException.class, () -> new ControlTowerPlacement("CT-1",
                ControlTowerVariant.OVAL_V1, 0f, 300f, 0f, 0f, 270f, 180f, false, 440f, 100f));
        ControlTowerPlacement synthetic = new ControlTowerPlacement("CT-1",
                ControlTowerVariant.OVAL_V1, 2400f, 300f, 408f, -4356f, 270f, 180f, false,
                440f, 440f * 724f / 2172f);
        assertEquals(440f * ControlTowerVariant.OVAL_V1.visibleWidthFraction(),
                synthetic.footprintLength(), EPS);
        assertEquals(1, synthetic.pieces().size());
    }

    private static void assertSampleClear(TrackSurface surface, float forbidden,
            ControlTowerPlacement tower, float x, float y) {
        assertFalse(surface.isAsphaltLike(x, y),
                tower.id() + " footprint on asphalt/kerb at " + x + "," + y);
        assertTrue(Math.abs(TRACK.lateralDistanceAt(x, y)) >= forbidden,
                tower.id() + " footprint inside the clearance band at " + x + "," + y);
        assertFalse(DEFINITION.pitLane().isDrivable(x, y),
                tower.id() + " footprint in the pit band at " + x + "," + y);
        assertFalse(surface.isSand(x, y),
                tower.id() + " footprint on sand at " + x + "," + y);
    }

    private static float aabbGap(Aabb a, Aabb b) {
        float dx = Math.max(b.minX() - a.maxX(), Math.max(0f, a.minX() - b.maxX()));
        float dy = Math.max(b.minY() - a.maxY(), Math.max(0f, a.minY() - b.maxY()));
        return (float) Math.hypot(dx, dy);
    }

    private static float segmentDistance(float x, float y, TrackPoint a, TrackPoint b) {
        float dx = b.x() - a.x();
        float dy = b.y() - a.y();
        float lengthSquared = dx * dx + dy * dy;
        float t = lengthSquared <= 0f ? 0f
                : ((x - a.x()) * dx + (y - a.y()) * dy) / lengthSquared;
        t = Math.max(0f, Math.min(1f, t));
        return (float) Math.hypot(x - (a.x() + dx * t), y - (a.y() + dy * t));
    }

    private static BufferedImage load(String resource) throws Exception {
        try (InputStream input = PracticeTrackControlTowersTest.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("missing resource " + resource);
            }
            return ImageIO.read(input);
        }
    }
}
