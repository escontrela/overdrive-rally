package com.davidpe.overdriverally.infrastructure.gdx.scenery;

/** Top-left pixel cells in the authored 2x2 pit crew atlas. */
public final class PitCrewAtlasLayout {
    public enum Pose { READY, WALKING, WORKING, TROLLEY }
    public record Cell(int column, int row) {}

    private PitCrewAtlasLayout() {}

    public static Cell cell(Pose pose) {
        return switch (pose) {
            case READY -> new Cell(0, 0);
            case WALKING -> new Cell(1, 0);
            case WORKING -> new Cell(0, 1);
            case TROLLEY -> new Cell(1, 1);
        };
    }
}
