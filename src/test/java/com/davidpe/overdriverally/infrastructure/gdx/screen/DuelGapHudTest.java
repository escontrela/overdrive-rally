package com.davidpe.overdriverally.infrastructure.gdx.screen;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class DuelGapHudTest {
  @Test void formatHasExplicitPlayerPerspectiveAndKeepsFreePanelUnchanged() {
    var text = new StringBuilder();
    LapTimerHud.appendGap(text,1.234);assertEquals("+1.234s",text.toString());
    LapTimerHud.appendGap(text,-1.234);assertEquals("-1.234s",text.toString());
    LapTimerHud.appendGap(text,66.1);assertEquals("+1:06.100s",text.toString());
    LapTimerHud.appendGap(text,-0.0001);assertEquals("0.000s",text.toString());
    LapTimerHud.appendGap(text,Double.NaN);assertEquals("--",text.toString());
    assertEquals(LapTimerHud.panelHeight(),LapTimerHud.panelHeight(false));
    assertEquals(LapTimerHud.panelHeight()+20,LapTimerHud.panelHeight(true));
    assertEquals(LapTimerHud.SECTOR_IMPROVEMENT,LapTimerHud.gapColor(-0.5));
    assertNotEquals(LapTimerHud.gapColor(0.5),LapTimerHud.gapColor(-0.5));
  }
}
