package com.davidpe.overdriverally.visual;

import com.davidpe.overdriverally.domain.track.CircuitScenery;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CircuitPanoramaCaptureTest {
    @Test void cameraBoundsContainAllVisualFurnitureInBothTrainingModes() {
        var circuit=TrackDefinition.FIRST_CIRCUIT;
        for(var mode: new CircuitScenery.Mode[]{CircuitScenery.Mode.FREE_TRAINING,CircuitScenery.Mode.ONE_TO_ONE}){
            var bounds=CircuitPanoramaCapture.panoramaBounds(circuit,mode);
            for(var p:circuit.scenery().placements(mode)){
                assertTrue(bounds.contains(p.bounds().minX(),p.bounds().minY()));
                assertTrue(bounds.contains(p.bounds().maxX(),p.bounds().maxY()));
            }
            for(var t:circuit.trees()){
                assertTrue(bounds.contains(t.visualBounds().minX(),t.visualBounds().minY()));
                assertTrue(bounds.contains(t.visualBounds().maxX(),t.visualBounds().maxY()));
            }
            var landscape=circuit.landscape();
            for(var ground:landscape.ground()) {
                assertTrue(bounds.contains(ground.bounds().minX(),ground.bounds().minY()));
                assertTrue(bounds.contains(ground.bounds().maxX(),ground.bounds().maxY()));
            }
            for(var tree:landscape.trees()) {
                assertTrue(bounds.contains(tree.visualBounds().minX(),tree.visualBounds().minY()));
                assertTrue(bounds.contains(tree.visualBounds().maxX(),tree.visualBounds().maxY()));
            }
            for(var item:landscape.furniture()) {
                assertTrue(bounds.contains(item.bounds().minX(),item.bounds().minY()));
                assertTrue(bounds.contains(item.bounds().maxX(),item.bounds().maxY()));
            }
            for(var obstacle:circuit.obstacles()){
                assertTrue(bounds.contains(obstacle.bounds().minX(),obstacle.bounds().minY()));
                assertTrue(bounds.contains(obstacle.bounds().maxX(),obstacle.bounds().maxY()));
            }
        }
    }
}
