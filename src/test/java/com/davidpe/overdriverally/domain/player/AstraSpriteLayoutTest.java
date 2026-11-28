package com.davidpe.overdriverally.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.domain.player.Astra.SteeringPose;
import com.davidpe.overdriverally.domain.player.AstraSpriteLayout.VisibleBoundsPx;
import org.junit.jupiter.api.Test;

/**
 * Pure JUnit tests for offline-measured scale / offset / pivot math. No GL, no per-frame scan,
 * no visual-only assertions.
 */
class AstraSpriteLayoutTest {

  private static final float EPS = 1e-4f;
  private static final int CELL = 724;
  // Offline-measured visible bounds at alpha >= 8 (PNG px, inclusive, PNG space y-down).
  private static final VisibleBoundsPx STRAIGHT_PX = new VisibleBoundsPx(200, 48, 523, 668);
  private static final VisibleBoundsPx LEFT_PX = new VisibleBoundsPx(187, 48, 533, 668);
  private static final VisibleBoundsPx RIGHT_PX = new VisibleBoundsPx(191, 48, 535, 668);

  private final AstraSpriteLayout layout = AstraSpriteLayout.measured();

  // ---- scale ----

  @Test
  void scaleIsDerivedFromStraightVisibleLength() {
    assertEquals(621, STRAIGHT_PX.heightPx());
    float expected = AstraSpriteLayout.TARGET_VISIBLE_LENGTH_WORLD / 621f;
    assertEquals(expected, layout.scaleWorldPerPixel(), EPS);
    assertEquals(64.0f / 621.0f, layout.scaleWorldPerPixel(), EPS);
  }

  @Test
  void straightVisibleLengthBecomesTargetWorldLength() {
    assertEquals(AstraSpriteLayout.TARGET_VISIBLE_LENGTH_WORLD,
        layout.visibleLengthWorld(SteeringPose.STRAIGHT), EPS);
    assertEquals(64.0f, layout.visibleLengthWorld(SteeringPose.STRAIGHT), EPS);
  }

  @Test
  void scaleIsUniformXAndYAndSharedAcrossPoses() {
    // One factor for X and Y; identical for every pose. Proportion preserved, not separate X/Y.
    for (SteeringPose pose : SteeringPose.values()) {
      float worldPerPx = layout.scaleWorldPerPixel();
      assertEquals(CELL * worldPerPx, layout.drawnCellWidthWorld(), EPS);
      assertEquals(CELL * worldPerPx, layout.drawnCellHeightWorld(), EPS);
      assertEquals(layout.visibleBoundsPx(pose).widthPx() * worldPerPx,
          layout.visibleWidthWorld(pose), EPS);
      assertEquals(layout.visibleBoundsPx(pose).heightPx() * worldPerPx,
          layout.visibleLengthWorld(pose), EPS);
    }
    assertEquals(layout.drawnCellWidthWorld() / CELL, layout.drawnCellHeightWorld() / CELL, EPS);
  }

  @Test
  void widthFollowsProportionAndIsNotForcedTo34() {
    // STRAIGHT visible 324x621 px -> world width = 324 * 64/621 ~= 33.37, NOT forced to 34.
    float width = layout.visibleWidthWorld(SteeringPose.STRAIGHT);
    assertEquals(324f * 64f / 621f, width, EPS);
    assertNotEquals(AstraSpriteLayout.APPROX_TARGET_VISIBLE_WIDTH_WORLD, width, 0.01f);
    // approximately 34 (documented discrepancy), proportion kept
    assertEquals(AstraSpriteLayout.APPROX_TARGET_VISIBLE_WIDTH_WORLD, width, 0.7f);
    // full cell is scaled by the same factor; nothing re-stretched per axis
    assertEquals(CELL * 64f / 621f, layout.drawnCellWidthWorld(), EPS);
    assertEquals(CELL * 64f / 621f, layout.drawnCellHeightWorld(), EPS);
  }

  // ---- pivot / offset ----

  @Test
  void pivotIsSharedAcrossAllThreePoses() {
    float pivotX = layout.pivotWorldX();
    float pivotY = layout.pivotWorldY();
    float originX = layout.originOffsetXWorld();
    float originY = layout.originOffsetYWorld();
    float modelX = 7f, modelY = -3f;
    for (SteeringPose pose : SteeringPose.values()) {
      // same pivot + same origin for every pose -> no jump between poses
      float cellBottomLeftX = modelX + originX;
      float cellBottomLeftY = modelY + originY;
      // pivot maps back to the model position for every pose
      assertEquals(modelX, cellBottomLeftX + pivotX, EPS);
      assertEquals(modelY, cellBottomLeftY + pivotY, EPS);
    }
    assertEquals(-pivotX, originX, EPS);
    assertEquals(-pivotY, originY, EPS);
  }

  @Test
  void pivotIsVisibleCenterNotTransparentMarginCenter() {
    // STRAIGHT visible center in cell px is (362, 358.5); cell center is (362, 362).
    assertEquals(362.0f, layout.pivotPxX(), EPS);
    assertEquals(358.5f, layout.pivotPxY(), EPS);
    // not the transparent-margin / cell center
    assertNotEquals(CELL / 2.0f, layout.pivotPxY(), EPS);
    // cell bottom-left + pivotWorld == model position
    float modelX = 123.0f, modelY = -45.0f;
    float cellBottomLeftX = modelX + layout.originOffsetXWorld();
    float cellBottomLeftY = modelY + layout.originOffsetYWorld();
    assertEquals(modelX, cellBottomLeftX + layout.pivotWorldX(), EPS);
    assertEquals(modelY, cellBottomLeftY + layout.pivotWorldY(), EPS);
  }

  @Test
  void transparentMarginsAreRespected() {
    VisibleBoundsPx s = layout.visibleBoundsPx(SteeringPose.STRAIGHT);
    // measured STRAIGHT margins at threshold 8: L=200 R=200 T=48 B=55
    assertEquals(200, s.leftMarginPx());
    assertEquals(200, s.rightMarginPx(CELL));
    assertEquals(48, s.topMarginPx());
    assertEquals(55, s.bottomMarginPx(CELL));
    // transparent margins are NOT discarded; the full cell is drawn at uniform scale and the
    // offset shifts it so visible art (not the cell edge / transparent margin) hits the pivot.
    // visible left edge world = model + (minX - pivotPxX) * scale
    float modelX = 10f;
    float cellBottomLeftX = modelX + layout.originOffsetXWorld();
    float visibleLeftWorld = cellBottomLeftX + s.minX() * layout.scaleWorldPerPixel();
    assertEquals(modelX + (s.minX() - layout.pivotPxX()) * layout.scaleWorldPerPixel(),
        visibleLeftWorld, EPS);
    // visible center is at model, not at model + offset-from-transparent-margin-center.
    // STRAIGHT left/right margins are symmetric (200/200) but top/bottom are not (48/55);
    // pivot follows visible center (y=358.5 px), NOT cell center y=362 px.
    float modelY = 10f;
    float cellBottomLeftY = modelY + layout.originOffsetYWorld();
    float visibleCenterWorldY = cellBottomLeftY
        + (float) ((CELL - s.centerYPx()) * layout.scaleWorldPerPixel()); // world y-up
    assertEquals(modelY, visibleCenterWorldY, EPS);
  }

  // ---- visible center == model position ----

  @Test
  void straightVisibleCenterEqualsModelPosition() {
    float modelX = 450.0f, modelY = -80.0f;
    assertEquals(modelX, layout.visibleCenterWorldX(SteeringPose.STRAIGHT, modelX), EPS);
    assertEquals(modelY, layout.visibleCenterWorldY(SteeringPose.STRAIGHT, modelY), EPS);
    assertEquals(0.0f, layout.visibleCenterOffsetXWorld(SteeringPose.STRAIGHT), EPS);
    assertEquals(0.0f, layout.visibleCenterOffsetYWorld(SteeringPose.STRAIGHT), EPS);
  }

  @Test
  void poseOffsetsAreSmallAndDoNotRecenterEachCrop() {
    // Not independently centered per crop; per-pose art offsets are sub-pixel-scale and bounded.
    for (SteeringPose pose : SteeringPose.values()) {
      assertTrue(Math.abs(layout.visibleCenterOffsetXWorld(pose)) <= 2.0f * layout.scaleWorldPerPixel() + EPS,
          pose + " X offset");
      assertTrue(Math.abs(layout.visibleCenterOffsetYWorld(pose)) < EPS, pose + " Y offset");
    }
    // shared pivot unchanged; LEFT art slightly left, RIGHT slightly right, none recenters to zero
    assertTrue(layout.visibleCenterOffsetXWorld(SteeringPose.LEFT) < 0f);
    assertTrue(layout.visibleCenterOffsetXWorld(SteeringPose.RIGHT) > 0f);
  }

  // ---- stability of the three poses ----

  @Test
  void threePosesShareScaleAnchorAndLength() {
    float scale = layout.scaleWorldPerPixel();
    float pivotX = layout.pivotWorldX();
    float pivotY = layout.pivotWorldY();
    float originX = layout.originOffsetXWorld();
    float originY = layout.originOffsetYWorld();
    float cellW = layout.drawnCellWidthWorld();
    float cellH = layout.drawnCellHeightWorld();
    for (SteeringPose pose : SteeringPose.values()) {
      assertEquals(scale, layout.scaleWorldPerPixel(), EPS);
      assertEquals(pivotX, layout.pivotWorldX(), EPS);
      assertEquals(pivotY, layout.pivotWorldY(), EPS);
      assertEquals(originX, layout.originOffsetXWorld(), EPS);
      assertEquals(originY, layout.originOffsetYWorld(), EPS);
      assertEquals(cellW, layout.drawnCellWidthWorld(), EPS);
      assertEquals(cellH, layout.drawnCellHeightWorld(), EPS);
      // all three measured poses have identical visible length in px -> identical world length
      assertEquals(621, layout.visibleBoundsPx(pose).heightPx());
      assertEquals(64.0f, layout.visibleLengthWorld(pose), EPS);
    }
    assertEquals(3, SteeringPose.values().length);
  }

  @Test
  void referencePoseIsStraightAndOrientationIsNorthUpUnflipped() {
    assertEquals(SteeringPose.STRAIGHT, AstraSpriteLayout.REFERENCE_POSE);
    assertEquals(0.0f, AstraSpriteLayout.ORIENTATION_UP_SCREEN_DEGREES, EPS);
    assertTrue(layout.scaleWorldPerPixel() > 0f, "no inversion / no negative scale");
    assertTrue(layout.drawnCellWidthWorld() > 0f);
    assertTrue(layout.drawnCellHeightWorld() > 0f);
  }

  // ---- measured data matches offline measurement ----

  @Test
  void measuredBoundsMatchOfflineMeasurementAtThreshold8() {
    assertEquals(AstraSpriteLayout.ALPHA_VISIBLE_THRESHOLD, 8);
    assertEquals(STRAIGHT_PX, layout.visibleBoundsPx(SteeringPose.STRAIGHT));
    assertEquals(LEFT_PX, layout.visibleBoundsPx(SteeringPose.LEFT));
    assertEquals(RIGHT_PX, layout.visibleBoundsPx(SteeringPose.RIGHT));
    assertEquals(CELL, layout.cellWidthPx());
    assertEquals(CELL, layout.cellHeightPx());
    // measured visible widths: STRAIGHT 324, LEFT 347, RIGHT 345 px; length 621 px each
    assertEquals(324, layout.visibleBoundsPx(SteeringPose.STRAIGHT).widthPx());
    assertEquals(347, layout.visibleBoundsPx(SteeringPose.LEFT).widthPx());
    assertEquals(345, layout.visibleBoundsPx(SteeringPose.RIGHT).widthPx());
  }
}
