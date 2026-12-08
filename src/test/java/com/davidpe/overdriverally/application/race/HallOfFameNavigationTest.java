package com.davidpe.overdriverally.application.race;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.davidpe.overdriverally.application.menu.MenuAction;
import com.davidpe.overdriverally.application.menu.MenuOption;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HallOfFameNavigationTest {

  private static final CircuitDescriptor A =
      new CircuitDescriptor("circuit-a", "ALPHA", "test-track-a");
  private static final CircuitDescriptor B =
      new CircuitDescriptor("circuit-b", "BETA", "test-track-b");

  @Test
  void oneCircuitRemainsNavigableAndFocusAndSelectionStayDistinct() {
    HallOfFameNavigation navigation = new HallOfFameNavigation(
        new CircuitCatalog(List.of(A)), A.id(), 8);
    navigation.applyCircuit(MenuAction.UP);
    navigation.applyCircuit(MenuAction.DOWN);
    assertEquals(A.id(), navigation.focusedCircuitId());
    assertTrue(navigation.isFocused(A.id()));
    assertTrue(navigation.isSelected(A.id()));
    assertEquals(MenuActionResultKind.CONFIRMED,
        MenuActionResultKind.of(navigation.applyCircuit(MenuAction.CONFIRM)));
  }

  @Test
  void movingFocusDoesNotChangeConfirmedCircuit() {
    HallOfFameNavigation navigation = new HallOfFameNavigation(
        new CircuitCatalog(List.of(A, B)), A.id(), 8);
    navigation.applyCircuit(MenuAction.DOWN);
    assertEquals(B.id(), navigation.focusedCircuitId());
    assertTrue(navigation.isSelected(A.id()));
    assertFalse(navigation.isSelected(B.id()));

    navigation.applyCircuit(MenuAction.CONFIRM);
    assertTrue(navigation.isSelected(B.id()));
  }

  @Test
  void sidebarOnlyOffersCircuitsAndConfirmingLoadsTheFocusedCircuit() {
    HallOfFameNavigation navigation = new HallOfFameNavigation(
        new CircuitCatalog(List.of(A, B)), A.id(), 8);
    assertEquals(List.of(A.id(), B.id()), navigation.circuitOptions().stream()
        .map(MenuOption::id).toList());

    navigation.applyCircuit(MenuAction.DOWN);
    assertEquals(B.id(), navigation.focusedCircuitId());
    assertEquals(A.id(), navigation.selectedCircuitId());
    assertEquals(MenuActionResultKind.CONFIRMED,
        MenuActionResultKind.of(navigation.applyCircuit(MenuAction.CONFIRM)));
    assertEquals(B.id(), navigation.selectedCircuitId());
  }

  @Test
  void longCatalogScrollsTheVisibleWindowAndKeepsFocusInside() {
    List<CircuitDescriptor> circuits = new ArrayList<>();
    for (int i = 0; i < 12; i++) {
      circuits.add(new CircuitDescriptor("circuit-" + i, "CIRCUIT " + i, "test-track-" + i));
    }
    HallOfFameNavigation navigation = new HallOfFameNavigation(
        new CircuitCatalog(circuits), "circuit-0", 8);
    for (int i = 0; i < 10; i++) navigation.applyCircuit(MenuAction.DOWN);
    assertEquals("circuit-10", navigation.focusedCircuitId());
    assertTrue(navigation.focusedIndex() >= navigation.visibleStart());
    assertTrue(navigation.focusedIndex() < navigation.visibleEnd());
    assertNotEquals(0, navigation.visibleStart());
    assertTrue(navigation.visibleEnd() - navigation.visibleStart() <= 8);
    assertTrue(navigation.visibleEnd() - navigation.visibleStart() > 0);
  }

  @Test
  void unknownInitialSelectionFallsBackToTheCatalogDefault() {
    HallOfFameNavigation navigation = new HallOfFameNavigation(
        new CircuitCatalog(List.of(A, B)), "missing", 8);
    assertEquals(A.id(), navigation.selectedCircuitId());
    assertEquals(A.id(), navigation.focusedCircuitId());
  }

  private enum MenuActionResultKind {
    FOCUSED, CONFIRMED, BACK;

    static MenuActionResultKind of(com.davidpe.overdriverally.application.menu.MenuResult result) {
      return switch (result.kind()) {
        case FOCUSED -> FOCUSED;
        case CONFIRMED -> CONFIRMED;
        case BACK -> BACK;
      };
    }
  }
}
