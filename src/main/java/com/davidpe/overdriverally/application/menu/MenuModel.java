package com.davidpe.overdriverally.application.menu;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure reusable selection, confirmation, back and scrolling behavior for application menus. */
public final class MenuModel {
  private List<MenuOption> options;
  private int visibleCapacity;
  private int selectedIndex;

  public MenuModel(List<MenuOption> options, int visibleCapacity) {
    setOptions(options);
    setVisibleCapacity(visibleCapacity);
  }

  public List<MenuOption> options() { return options; }
  public int selectedIndex() { return selectedIndex; }
  public String selectedId() { return options.isEmpty() ? null : options.get(selectedIndex).id(); }
  public MenuOption selectedOption() { return options.isEmpty() ? null : options.get(selectedIndex); }
  public int visibleStart() {
    if (options.isEmpty()) return 0;
    if (selectedIndex == options.size() - 1 && options.size() > visibleCapacity) {
      return options.size() - visibleCapacity;
    }
    return selectedIndex / visibleCapacity * visibleCapacity;
  }
  public int visibleEnd() { return Math.min(options.size(), visibleStart() + visibleCapacity); }

  public MenuResult apply(MenuAction action) {
    if (action == null) throw new IllegalArgumentException("Menu action is required");
    if (action == MenuAction.BACK) return result(MenuResult.Kind.BACK);
    if (action == MenuAction.UP && !options.isEmpty()) {
      selectedIndex = selectedIndex == 0 ? options.size() - 1 : selectedIndex - 1;
    }
    if (action == MenuAction.DOWN && !options.isEmpty()) selectedIndex = Math.floorMod(selectedIndex + 1, options.size());
    if (action == MenuAction.CONFIRM && !options.isEmpty()) return result(MenuResult.Kind.CONFIRMED);
    return result(MenuResult.Kind.FOCUSED);
  }

  /** Replace dynamic options while preserving focus by stable ID whenever possible. */
  public void setOptions(List<MenuOption> next) {
    List<MenuOption> safe = List.copyOf(next == null ? List.of() : next);
    Set<String> ids = new HashSet<>();
    for (MenuOption option : safe) {
      if (!ids.add(option.id())) throw new IllegalArgumentException("Duplicate menu option id: " + option.id());
    }
    String previous = options == null || options.isEmpty() ? null : options.get(selectedIndex).id();
    options = safe;
    selectedIndex = 0;
    if (previous != null) {
      for (int i = 0; i < options.size(); i++) {
        if (previous.equals(options.get(i).id())) { selectedIndex = i; break; }
      }
    }
  }

  public void setVisibleCapacity(int capacity) {
    if (capacity < 1) throw new IllegalArgumentException("Visible capacity must be positive");
    visibleCapacity = capacity;
  }

  public void setSelectedIndex(int index) {
    if (options.isEmpty()) { selectedIndex = 0; return; }
    selectedIndex = Math.max(0, Math.min(index, options.size() - 1));
  }

  private MenuResult result(MenuResult.Kind kind) {
    return new MenuResult(kind, selectedId(), selectedIndex, visibleStart(), visibleEnd());
  }
}
