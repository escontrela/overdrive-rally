package com.davidpe.overdriverally.infrastructure.gdx.scenery;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class PitCrewAtlasLayoutTest {
    @Test void authoredCellsMapToTheirNamedPosesFromTheTopLeft() {
        assertEquals(new PitCrewAtlasLayout.Cell(0, 0),
                PitCrewAtlasLayout.cell(PitCrewAtlasLayout.Pose.READY));
        assertEquals(new PitCrewAtlasLayout.Cell(1, 0),
                PitCrewAtlasLayout.cell(PitCrewAtlasLayout.Pose.WALKING));
        assertEquals(new PitCrewAtlasLayout.Cell(0, 1),
                PitCrewAtlasLayout.cell(PitCrewAtlasLayout.Pose.WORKING));
        assertEquals(new PitCrewAtlasLayout.Cell(1, 1),
                PitCrewAtlasLayout.cell(PitCrewAtlasLayout.Pose.TROLLEY));
    }

    @Test void everyPoseUsesAnIndependentAtlasCell() {
        Set<PitCrewAtlasLayout.Cell> cells = new HashSet<>();
        for (PitCrewAtlasLayout.Pose pose : PitCrewAtlasLayout.Pose.values()) {
            cells.add(PitCrewAtlasLayout.cell(pose));
        }
        assertEquals(4, cells.size());
    }
}
