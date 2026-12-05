package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TrainingInitialsEditorTest {
  @Test
  void editsThreeSlotsWithoutWrappingCursorAndWrapsAlphabet() {
    TrainingInitialsEditor editor = new TrainingInitialsEditor();
    editor.cycle(-1);
    assertEquals("ZAA", editor.initials());
    editor.move(1);
    editor.cycle(1);
    editor.move(1);
    editor.cycle(1);
    editor.move(1);
    assertEquals("ZBB", editor.initials());
    assertEquals(2, editor.cursor());
  }
}
