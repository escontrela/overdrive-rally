package com.davidpe.overdriverally.application.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class MenuModelTest {
  private static MenuOption option(int n) { return new MenuOption("item-" + n, "Item " + n); }

  @Test void emptyMenuHasNoSelectionAndStillAllowsBack() {
    MenuModel menu = new MenuModel(List.of(), 4);
    assertNull(menu.selectedId());
    assertEquals(new MenuResult(MenuResult.Kind.FOCUSED, null, 0, 0, 0), menu.apply(MenuAction.CONFIRM));
    assertEquals(MenuResult.Kind.BACK, menu.apply(MenuAction.BACK).kind());
  }

  @Test void oneOptionStaysSelectedOnMovementAndConfirmsStableId() {
    MenuModel menu = new MenuModel(List.of(option(7)), 1);
    menu.apply(MenuAction.UP);
    assertEquals("item-7", menu.apply(MenuAction.CONFIRM).selectedId());
    assertEquals(MenuResult.Kind.CONFIRMED, menu.apply(MenuAction.CONFIRM).kind());
  }

  @Test void movementWrapsAndVisibleWindowFollowsFocus() {
    MenuModel menu = new MenuModel(List.of(option(0), option(1), option(2), option(3), option(4)), 2);
    MenuResult wrapped = menu.apply(MenuAction.UP);
    assertEquals(4, wrapped.selectedIndex());
    assertEquals(3, wrapped.visibleStart(), "wrapped selection remains inside the visible window");
    MenuResult moved = menu.apply(MenuAction.DOWN);
    assertEquals(0, moved.selectedIndex());
    assertEquals(0, moved.visibleStart());
    moved = menu.apply(MenuAction.DOWN);
    assertEquals(1, moved.selectedIndex());
    assertEquals(0, moved.visibleStart());
    moved = menu.apply(MenuAction.DOWN);
    assertEquals(2, moved.selectedIndex());
    assertEquals(2, moved.visibleStart());
    assertEquals(4, moved.visibleEnd());
    moved = menu.apply(MenuAction.DOWN);
    moved = menu.apply(MenuAction.DOWN);
    assertEquals(4, moved.selectedIndex());
    assertEquals(3, moved.visibleStart());
  }

  @Test void replacingDynamicOptionsPreservesFocusById() {
    MenuModel menu = new MenuModel(List.of(option(0), option(1), option(2)), 2);
    menu.apply(MenuAction.DOWN);
    menu.setOptions(List.of(option(2), option(1), option(3)));
    assertEquals("item-1", menu.selectedId());
    assertEquals("item-1", menu.apply(MenuAction.CONFIRM).selectedId());
  }

  @Test void duplicateIdsAndInvalidCapacityAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> new MenuModel(
        List.of(option(1), option(1)), 2));
    assertThrows(IllegalArgumentException.class, () -> new MenuModel(List.of(option(1)), 0));
  }
}
