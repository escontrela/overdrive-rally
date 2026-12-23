package com.davidpe.overdriverally.application.garage;

import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;
import com.davidpe.overdriverally.domain.player.FuelTank;
import java.util.Objects;

/**
 * Immutable product identity and technical-sheet data for one selectable car (OVE-172/173).
 *
 * <p>The stable {@code id} is what the Workshop persists; {@code label} is the tab name. Art is
 * referenced by internal path (front/side Workshop views) plus the driving {@link
 * AstraSpriteSheet.ArtSet} (the full top-down set drives Stage 1 gameplay; the Workshop shows
 * only the front and side views and never loads the driving atlas), so the catalog owns no
 * texture or other graphic state.
 *
 * <p>Dimensions are the documented baseline variant in {@code variantNote}, in millimetres. A
 * {@code null} dimension is unconfirmed and is presented as {@value #UNCONFIRMED}; wheelbase and
 * weight are optional and stay {@code null} unless a verified single value exists for the exact
 * variant (Astra K weight varies by powertrain, so it is not shown).
 */
public record CarDescriptor(String id, String label, String variantNote,
    String frontPath, String sidePath, AstraSpriteSheet.ArtSet drivingArt,
    Integer lengthMm, Integer widthMm, Integer heightMm,
    Integer wheelbaseMm, Integer weightKg, TeamLivery livery, FuelTank.Spec fuelSpec) {

  public CarDescriptor(String id, String label, String variantNote, String frontPath,
      String sidePath, AstraSpriteSheet.ArtSet drivingArt, Integer lengthMm, Integer widthMm,
      Integer heightMm, Integer wheelbaseMm, Integer weightKg) {
    this(id, label, variantNote, frontPath, sidePath, drivingArt, lengthMm, widthMm, heightMm,
        wheelbaseMm, weightKg, TeamLivery.forArt(drivingArt), FuelTank.TRAINING);
  }

  /** Display text for a mandatory model datum that has no verified value for the variant. */
  public static final String UNCONFIRMED = "To be confirmed";

  public CarDescriptor {
    requireText(id, "Car id");
    requireText(label, "Car label");
    requireText(variantNote, "Car variant note");
    requireText(frontPath, "Front view path");
    requireText(sidePath, "Side view path");
    Objects.requireNonNull(drivingArt, "drivingArt");
    Objects.requireNonNull(livery, "livery");
    Objects.requireNonNull(fuelSpec, "fuelSpec");
    requirePositiveOrNull(lengthMm, "lengthMm");
    requirePositiveOrNull(widthMm, "widthMm");
    requirePositiveOrNull(heightMm, "heightMm");
    requirePositiveOrNull(wheelbaseMm, "wheelbaseMm");
    requirePositiveOrNull(weightKg, "weightKg");
  }

  /** {@code Largo x Ancho x Alto} in mm, with {@value #UNCONFIRMED} for any missing datum. */
  public String dimensionsText() {
    return segment(lengthMm) + " x " + segment(widthMm) + " x " + segment(heightMm) + " mm";
  }

  /** True when every mandatory dimension has a verified value. */
  public boolean dimensionsComplete() {
    return lengthMm != null && widthMm != null && heightMm != null;
  }

  private static String segment(Integer value) {
    return value == null ? UNCONFIRMED : value.toString();
  }

  private static void requireText(String value, String label) {
    Objects.requireNonNull(value, label);
    if (value.isBlank()) throw new IllegalArgumentException(label + " is required");
  }

  private static void requirePositiveOrNull(Integer value, String label) {
    if (value != null && value <= 0) {
      throw new IllegalArgumentException(label + " must be positive when present");
    }
  }
}
