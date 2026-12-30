package com.davidpe.overdriverally.domain.track;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.davidpe.overdriverally.domain.track.CircuitScenery.Mode.*;

class CircuitSceneryTest {
    private static final TrackDefinition MONZA = TrackDefinition.FIRST_CIRCUIT;
    private static final CircuitScenery SCENERY = MONZA.scenery();

    @Test void monzaHasSeparatedCampAndParkingZonesAndSparsePeople() {
        var zones = SCENERY.zones();
        assertEquals(22, zones.size(), zones.toString());
        assertEquals(4, zones.stream().filter(z -> z.kind() == CircuitScenery.ZoneKind.CAMP).count());
        assertEquals(10, zones.stream().filter(z -> z.kind() == CircuitScenery.ZoneKind.PARKING).count());
        assertEquals(8, zones.stream().filter(z -> z.kind() == CircuitScenery.ZoneKind.BAR).count());
        var free = SCENERY.placements(FREE_TRAINING);
        assertEquals(free, SCENERY.placements(ONE_TO_ONE));
        assertEquals(free, MONZA.scenery().placements(FREE_TRAINING));
        assertEquals(24, count(free, SceneryPlacement.Kind.SPECTATOR));
        assertEquals(8, count(free, SceneryPlacement.Kind.TERRACE));
        assertEquals(8, count(free, SceneryPlacement.Kind.BAR_KIOSK));
        assertEquals(24, count(free, SceneryPlacement.Kind.PARASOL));
        assertEquals(16, count(free, SceneryPlacement.Kind.PATIO_TABLE));
        assertEquals(40, count(free, SceneryPlacement.Kind.CAR) + count(free, SceneryPlacement.Kind.SUV));
        assertEquals(10, count(free, SceneryPlacement.Kind.PARKING));
        var future = SCENERY.placements(COMPETITION);
        assertEquals(72, count(future, SceneryPlacement.Kind.SPECTATOR));
        assertEquals(220, count(future, SceneryPlacement.Kind.CAR) + count(future, SceneryPlacement.Kind.SUV));
        assertThrows(UnsupportedOperationException.class, () -> free.clear());
    }

    @Test void wholeZoneFootprintsRemainOnGrassBehindFenceAndClearOfFurniture() {
        var surface = new TrackSurface(MONZA.track(), MONZA.runoff().sand(), MONZA.pitLane());
        for (var zone : SCENERY.zones()) {
            for (float x = -zone.width()/2; x <= zone.width()/2; x += 8)
                for (float y = -zone.height()/2; y <= zone.height()/2; y += 8) {
                    var p = zone.point(x,y);
                    assertFalse(surface.isAsphaltLike(p.x(),p.y()));
                    assertFalse(surface.isSand(p.x(),p.y()));
                    assertFalse(surface.isPitLane(p.x(),p.y()));
                }
            for (var obstacle : MONZA.obstacles()) {
                if (obstacle instanceof TreePlacement tree) {
                    assertFalse(zone.bounds().intersects(tree.visualBounds()), tree.id());
                } else for (var polygon : obstacle.pieces()) {
                    assertFalse(zone.bounds().intersects(polygon.bounds()), obstacle.id());
                }
            }
            double fenceDistance = MONZA.runoff().barrier().runs().stream().flatMap(r -> r.points().stream())
                    .mapToDouble(p -> Math.hypot(p.x()-zone.center().x(),p.y()-zone.center().y()))
                    .min().orElseThrow();
            if (zone.kind() == CircuitScenery.ZoneKind.CAMP)
                assertTrue(fenceDistance < 500, "Camp too far from the barrier: " + zone);
        }
        for (int i=0; i<SCENERY.zones().size(); i++) for (int j=i+1; j<SCENERY.zones().size(); j++)
            assertFalse(SCENERY.zones().get(i).bounds().intersects(SCENERY.zones().get(j).bounds()));
    }

    @Test void anotherConfigurationUsesSamePlannerWithoutMonzaIdentity() {
        var config = new CircuitScenery.Configuration(List.of(new CircuitScenery.ZoneRequest(
                CircuitScenery.ZoneKind.PARKING, .24f, TrackSide.LEFT_OF_TRAVEL, 3)),
                new CircuitScenery.Density(1,0), new CircuitScenery.Density(0,0),
                new CircuitScenery.Density(CircuitScenery.PARKING_CAPACITY,6));
        var distinct = new TrackDefinition("alternate-config", MONZA.track(), MONZA.spawn(),
                MONZA.finishLine(), MONZA.brakingZones(), MONZA.obstacles(), MONZA.cones(),
                MONZA.runoff(), MONZA.pitLane(), config);
        var scenery = distinct.scenery();
        assertEquals(1, scenery.zones().size());
        assertEquals(2, scenery.placements(FREE_TRAINING).size());
        assertEquals(1, scenery.placements(ONE_TO_ONE).size());
        assertEquals(25, scenery.placements(COMPETITION).size());
        var lot = scenery.zones().getFirst();
        assertEquals(680f, lot.width());
        assertEquals(272f, lot.height());
        var parked = scenery.placements(COMPETITION).stream()
                .filter(p -> p.kind() != SceneryPlacement.Kind.PARKING).toList();
        assertEquals(24, parked.stream().map(SceneryPlacement::center).distinct().count());
        for (int i=0; i<parked.size(); i++) for (int j=i+1; j<parked.size(); j++) {
            var a=parked.get(i).center(); var b=parked.get(j).center();
            assertTrue(Math.hypot(a.x()-b.x(),a.y()-b.y()) >= 51.9f);
        }
        assertThrows(IllegalArgumentException.class, () -> new CircuitScenery.Density(25,0));
        assertEquals(MONZA.obstacles(), distinct.obstacles());
        assertEquals(MONZA.cones(), distinct.cones());
        var old = new TrackDefinition("no-decor", MONZA.track(), MONZA.spawn(), MONZA.finishLine());
        assertTrue(old.scenery().placements(FREE_TRAINING).isEmpty());
    }

    @Test void barLayoutIsReusableAndModeOnlyChangesItsSpectators() {
        var config = new CircuitScenery.Configuration(List.of(new CircuitScenery.ZoneRequest(
                CircuitScenery.ZoneKind.BAR, .32f, TrackSide.RIGHT_OF_TRAVEL, 1)),
                new CircuitScenery.Density(0,2), new CircuitScenery.Density(0,0),
                new CircuitScenery.Density(0,6));
        var alternate = new TrackDefinition("alternate-bar", MONZA.track(), MONZA.spawn(),
                MONZA.finishLine(), MONZA.brakingZones(), MONZA.obstacles(), MONZA.cones(),
                MONZA.runoff(), MONZA.pitLane(), config);
        var plan = alternate.scenery();
        assertEquals(1, plan.zones().size());
        var base = plan.placements(ONE_TO_ONE);
        var free = plan.placements(FREE_TRAINING);
        var future = plan.placements(COMPETITION);
        assertEquals(7, base.size());
        assertEquals(2, count(free, SceneryPlacement.Kind.SPECTATOR));
        assertEquals(6, count(future, SceneryPlacement.Kind.SPECTATOR));
        assertEquals(base, future.stream().filter(p -> p.kind() != SceneryPlacement.Kind.SPECTATOR).toList());
        var bounds = plan.zones().getFirst().bounds();
        for (var item : future) {
            var b = item.bounds();
            assertTrue(bounds.contains(b.minX(), b.minY()) && bounds.contains(b.maxX(), b.maxY()),
                    "Furniture extends outside the terrace zone: " + item);
        }
    }

    @Test void assetCatalogHasAllVariantCellsAndTransparentGutters() throws Exception {
        try (var stream = getClass().getResourceAsStream("/assets/images/scenery/circuit/circuit-scenery.png")) {
            assertNotNull(stream);
            var image = javax.imageio.ImageIO.read(stream);
            assertEquals(SceneryPlacement.Kind.INDUSTRIAL_HALL.ordinal()*256, image.getWidth());
            assertEquals(4*256, image.getHeight());
            for (int k=0;k<SceneryPlacement.Kind.INDUSTRIAL_HALL.ordinal();k++) for(int v=0;v<4;v++) {
                assertEquals(0, image.getRGB(k*256,v*256) >>> 24);
                assertTrue((image.getRGB(k*256+128,v*256+128) >>> 24) > 0);
            }
        }
    }

    @Test void industrialAtlasIsSeparateAndHasFourOriginalRoofVariants() throws Exception {
        try(var stream=getClass().getResourceAsStream("/assets/images/scenery/circuit/industrial-halls.png")){
            assertNotNull(stream);var image=javax.imageio.ImageIO.read(stream);
            assertEquals(256,image.getWidth());assertEquals(1024,image.getHeight());
            for(int v=0;v<4;v++){assertEquals(0,image.getRGB(0,v*256)>>>24);assertTrue(image.getRGB(128,v*256+128)>>>24>0);}
        }
    }

    private static long count(List<SceneryPlacement> p, SceneryPlacement.Kind kind) {
        return p.stream().filter(e -> e.kind() == kind).count();
    }
}
