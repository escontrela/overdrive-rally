package com.davidpe.overdriverally.domain.track;

/**
 * Tunable widths and clearances for the sand runoff bands and the guard barrier (OVE-132).
 *
 * <p>All widths are world units <b>beyond the outer kerb edge</b> unless a name says otherwise;
 * the single metric input is {@link #barrierDistanceMetres()}, converted with
 * {@link TrackDistanceScale} so the barrier separation stays coherent with the HUD metre scale
 * and with the car footprint (the visible Astra is about 33.4 units wide, roughly two metres).
 * Nothing in this record depends on LibGDX: a circuit or a test can supply its own instance
 * without touching the planner.
 *
 * <p>Defaults (documented tuning for the active Practice Track):
 * <ul>
 *   <li>sand 95 units beyond the kerb on straights, widening to 225 on the outside of tight
 *       curves (about 13.8 m) and narrowing to 75 on curve insides;</li>
 *   <li>a deterministic organic ripple of up to ±30 % so no uniform yellow band appears;</li>
 *   <li>a 700-unit smooth taper where the reserved pit straight begins and ends;</li>
 *   <li>the barrier rail centre 5 m beyond the kerb (81.8 world units, about 2.45 car widths of
 *       runoff), 7 units thick, with posts every 80 units (about 4.9 m); on the inside of a
 *       curve tight enough that the offset radius would fall below 120 units the rail is
 *       omitted instead of folding back on itself.</li>
 * </ul>
 */
public record RunoffConfig(
        float sampleStep,
        float straightWidthBeyondKerb,
        float interiorWidthBeyondKerb,
        float maxExteriorWidthBeyondKerb,
        float minWidthBeyondKerb,
        float curvatureWindow,
        float curvatureFullTurnDegrees,
        float organicAmplitude,
        float pitTransitionLength,
        float barrierDistanceMetres,
        float barrierThickness,
        float barrierPostSpacing,
        float neighborClearanceBeyondKerb,
        float grandstandSandMargin,
        float grandstandBarrierClearance,
        float localExclusionArc,
        float minInteriorBarrierRadius) {

    /** Active Practice Track tuning described in the class documentation. */
    public static final RunoffConfig DEFAULT = new RunoffConfig(
            40f, 95f, 75f, 225f, 45f, 200f, 14f, 0.30f, 700f,
            5f, 7f, 80f, 30f, 14f, 45f, 600f, 120f);

    public RunoffConfig {
        requirePositiveFinite(sampleStep, "sampleStep");
        requirePositiveFinite(straightWidthBeyondKerb, "straightWidthBeyondKerb");
        requirePositiveFinite(interiorWidthBeyondKerb, "interiorWidthBeyondKerb");
        requirePositiveFinite(maxExteriorWidthBeyondKerb, "maxExteriorWidthBeyondKerb");
        requirePositiveFinite(minWidthBeyondKerb, "minWidthBeyondKerb");
        requirePositiveFinite(curvatureWindow, "curvatureWindow");
        requirePositiveFinite(curvatureFullTurnDegrees, "curvatureFullTurnDegrees");
        requirePositiveFinite(pitTransitionLength, "pitTransitionLength");
        requirePositiveFinite(barrierDistanceMetres, "barrierDistanceMetres");
        requirePositiveFinite(barrierThickness, "barrierThickness");
        requirePositiveFinite(barrierPostSpacing, "barrierPostSpacing");
        requirePositiveFinite(neighborClearanceBeyondKerb, "neighborClearanceBeyondKerb");
        requirePositiveFinite(grandstandSandMargin, "grandstandSandMargin");
        requirePositiveFinite(grandstandBarrierClearance, "grandstandBarrierClearance");
        requirePositiveFinite(localExclusionArc, "localExclusionArc");
        requirePositiveFinite(minInteriorBarrierRadius, "minInteriorBarrierRadius");
        if (!Float.isFinite(organicAmplitude) || organicAmplitude < 0f || organicAmplitude > 0.9f) {
            throw new IllegalArgumentException("organicAmplitude must be in [0, 0.9]");
        }
        if (minWidthBeyondKerb > interiorWidthBeyondKerb
                || interiorWidthBeyondKerb > straightWidthBeyondKerb
                || straightWidthBeyondKerb > maxExteriorWidthBeyondKerb) {
            throw new IllegalArgumentException(
                    "widths must satisfy min <= interior <= straight <= maxExterior");
        }
    }

    /** The active Practice Track tuning. */
    public static RunoffConfig defaults() {
        return DEFAULT;
    }

    /** Copy with a different barrier clearance in metres (converted by the planner). */
    public RunoffConfig withBarrierDistanceMetres(float metres) {
        return new RunoffConfig(sampleStep, straightWidthBeyondKerb, interiorWidthBeyondKerb,
                maxExteriorWidthBeyondKerb, minWidthBeyondKerb, curvatureWindow,
                curvatureFullTurnDegrees, organicAmplitude, pitTransitionLength, metres,
                barrierThickness, barrierPostSpacing, neighborClearanceBeyondKerb,
                grandstandSandMargin, grandstandBarrierClearance, localExclusionArc,
                minInteriorBarrierRadius);
    }

    /** Copy with a different maximum curve-exterior sand width beyond the kerb. */
    public RunoffConfig withMaxExteriorWidthBeyondKerb(float widthBeyondKerb) {
        return new RunoffConfig(sampleStep, straightWidthBeyondKerb, interiorWidthBeyondKerb,
                widthBeyondKerb, minWidthBeyondKerb, curvatureWindow,
                curvatureFullTurnDegrees, organicAmplitude, pitTransitionLength,
                barrierDistanceMetres, barrierThickness, barrierPostSpacing,
                neighborClearanceBeyondKerb, grandstandSandMargin, grandstandBarrierClearance,
                localExclusionArc, minInteriorBarrierRadius);
    }

    private static void requirePositiveFinite(float value, String name) {
        if (!Float.isFinite(value) || value <= 0f) {
            throw new IllegalArgumentException(name + " must be positive finite: " + value);
        }
    }
}
