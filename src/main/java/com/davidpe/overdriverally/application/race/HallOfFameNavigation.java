package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.application.menu.MenuAction;
import com.davidpe.overdriverally.application.menu.MenuModel;
import com.davidpe.overdriverally.application.menu.MenuOption;
import com.davidpe.overdriverally.application.menu.MenuResult;
import com.davidpe.overdriverally.application.track.CircuitCatalog;
import com.davidpe.overdriverally.domain.track.CircuitDescriptor;
import java.util.List;
import java.util.Objects;

/**
 * Pure Hall of Fame presentation state. The left circuit sidebar reuses {@link MenuModel} for focus
 * and scrolling; the right panel owns the existing table actions. Focused and confirmed circuits are
 * deliberately different values: moving the sidebar never selects, reads, writes or creates a
 * candidate. This class has no LibGDX, input-device or repository dependency.
 */
public final class HallOfFameNavigation {

  public static final int DEFAULT_VISIBLE_CIRCUITS = 8;
  public static final String ACTION_PRACTICE = "practice";
  public static final String ACTION_BACK = "back";

  public enum Panel { CIRCUITS, TABLE }

  private final CircuitCatalog catalog;
  private final MenuModel circuits;
  private final MenuModel tableActions = new MenuModel(List.of(
      new MenuOption(ACTION_PRACTICE, "PRACTICE TRACK"),
      new MenuOption(ACTION_BACK, "MAIN MENU")), 2);
  private Panel panel = Panel.CIRCUITS;
  private String selectedCircuitId;

  public HallOfFameNavigation(CircuitCatalog catalog) {
    this(catalog, null, DEFAULT_VISIBLE_CIRCUITS);
  }

  public HallOfFameNavigation(CircuitCatalog catalog, String initialCircuitId, int visibleCapacity) {
    this.catalog = Objects.requireNonNull(catalog, "catalog");
    List<MenuOption> options = catalog.circuits().stream()
        .map(circuit -> new MenuOption(circuit.id(), circuit.displayName()))
        .toList();
    circuits = new MenuModel(options, Math.max(1, visibleCapacity));
    CircuitDescriptor initial = catalog.resolve(initialCircuitId);
    selectedCircuitId = initial.id();
    focusCircuit(initial.id());
  }

  public Panel panel() { return panel; }
  public List<MenuOption> circuitOptions() { return circuits.options(); }
  public int focusedIndex() { return circuits.selectedIndex(); }
  public int visibleStart() { return circuits.visibleStart(); }
  public int visibleEnd() { return circuits.visibleEnd(); }
  public String focusedCircuitId() { return circuits.selectedId(); }
  public String selectedCircuitId() { return selectedCircuitId; }
  public CircuitDescriptor selectedCircuit() { return catalog.resolve(selectedCircuitId); }
  public boolean isFocused(String circuitId) {
    return circuitId != null && circuitId.equals(focusedCircuitId());
  }
  public boolean isSelected(String circuitId) {
    return circuitId != null && circuitId.equals(selectedCircuitId);
  }

  /** Confirms the focused circuit without loading or writing; the caller owns query selection. */
  public MenuResult applyCircuit(MenuAction action) {
    MenuResult result = circuits.apply(action);
    if (result.kind() == MenuResult.Kind.CONFIRMED && result.selectedId() != null) {
      selectedCircuitId = result.selectedId();
    }
    return result;
  }

  /** Moves the right-panel action focus, preserving the existing PRACTICE/MAIN MENU actions. */
  public MenuResult applyTable(MenuAction action) {
    return tableActions.apply(action);
  }

  public String selectedActionId() { return tableActions.selectedId(); }

  public void moveRight() { panel = Panel.TABLE; }
  public void moveLeft() { panel = Panel.CIRCUITS; }
  public void focusCircuit(String circuitId) {
    if (circuitId == null) return;
    for (int i = 0; i < circuits.options().size(); i++) {
      if (circuitId.equals(circuits.options().get(i).id())) {
        circuits.setSelectedIndex(i);
        return;
      }
    }
  }
}
