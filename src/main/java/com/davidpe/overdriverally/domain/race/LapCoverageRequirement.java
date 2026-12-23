package com.davidpe.overdriverally.domain.race;

/** Minimum percentage of the canonical circuit covered in the correct direction on track. */
public record LapCoverageRequirement(int minimumPercent) {
    public static final LapCoverageRequirement TRAINING_DEFAULT = new LapCoverageRequirement(85);

    public LapCoverageRequirement {
        if (minimumPercent < 1 || minimumPercent > 100) {
            throw new IllegalArgumentException("Minimum coverage must be between 1 and 100 percent");
        }
    }

    /** Integer arithmetic makes equality at the configured boundary unambiguous. */
    public boolean accepts(int coveredCells, int totalCells) {
        if (totalCells <= 0 || coveredCells < 0 || coveredCells > totalCells) {
            throw new IllegalArgumentException("Invalid coverage cell counts");
        }
        return 100L * coveredCells >= (long) minimumPercent * totalCells;
    }
}
