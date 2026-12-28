package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.geography.GeoLocation;
import java.util.ArrayList;
import java.util.List;

/** Original stylised geographic silhouette. A schematic display, not a navigation map. */
final class WorldMapGrid {
  record Point(float x, float y) {}
  record Bounds(double west, double south, double east, double north) {
    boolean contains(GeoLocation p) {
      return p.longitude() >= west && p.longitude() <= east
          && p.latitude() >= south && p.latitude() <= north;
    }
  }

  static final Bounds WORLD = new Bounds(-180, -60, 180, 85);
  static final Bounds EUROPE = new Bounds(-13, 34, 25, 57);

  private record Polygon(double[] vertices) {
    boolean contains(double lon, double lat) {
      boolean inside = false;
      int count = vertices.length / 2;
      for (int i = 0, j = count - 1; i < count; j = i++) {
        double xi = vertices[i * 2], yi = vertices[i * 2 + 1];
        double xj = vertices[j * 2], yj = vertices[j * 2 + 1];
        if ((yi > lat) != (yj > lat)
            && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) inside = !inside;
      }
      return inside;
    }
  }

  private static Polygon poly(double... coordinates) { return new Polygon(coordinates); }

  // Generalised continent contours drawn directly in lon/lat; no third-party imagery/runtime data.
  private static final List<Polygon> LAND = List.of(
      poly(-168,66,-150,71,-130,70,-120,75,-105,71,-95,75,-80,70,-58,51,-62,45,
          -70,42,-75,35,-81,27,-85,30,-93,29,-97,20,-90,18,-84,10,-79,9,-83,15,
          -91,16,-98,21,-106,23,-117,32,-125,45,-130,54,-151,58,-168,59),
      poly(-77,77,-66,82,-39,83,-19,76,-26,64,-45,60,-57,66),
      poly(-81,10,-72,12,-60,8,-51,4,-35,-6,-42,-23,-51,-33,-57,-40,-67,-55,
          -73,-46,-75,-34,-72,-24,-80,-12,-81,-1),
      poly(-10,36,-9,43,-5,48,3,50,5,53,13,55,17,60,24,65,31,70,44,70,59,69,
          73,74,96,77,117,74,139,73,165,68,179,65,178,55,160,52,145,46,137,37,
          127,33,122,23,111,19,108,10,102,2,98,8,98,18,90,22,82,8,77,8,69,25,
          60,25,55,30,50,28,43,31,35,36,32,41,26,41,25,37,22,36,18,40,15,44,
          12,45,9,44,4,43,1,39,-1,36),
      poly(8,44,13,46,15,43,18,39,16,37,13,38,12,42),
      poly(-11,50,-7,57,-4,59,-1,56,1,51,-4,50),
      poly(-17,15,-18,23,-12,30,-5,35,15,37,30,31,33,23,43,13,51,12,43,2,
          40,-11,34,-23,27,-35,17,-34,11,-22,13,-13,8,3,-4,5,-11,10),
      poly(44,-13,50,-12,49,-24,43,-26),
      poly(36,30,46,30,58,22,51,13,43,12,40,20),
      poly(96,6,104,4,112,-4,105,-6,98,-2),
      poly(109,7,119,5,118,-4,110,-6),
      poly(121,19,126,17,124,7,120,10),
      poly(130,32,137,36,142,46,145,44,141,33,135,30),
      poly(113,-21,115,-34,124,-35,132,-32,145,-39,153,-29,151,-19,142,-11,
          135,-13,130,-12,122,-16),
      poly(166,-35,179,-39,174,-46,168,-46,171,-40),
      poly(141,-3,151,-1,154,-9,144,-8));

  static Point project(GeoLocation p, Bounds bounds, float x, float y, float width, float height) {
    return new Point(x + width * (float)((p.longitude() - bounds.west()) / (bounds.east() - bounds.west())),
        y + height * (float)((p.latitude() - bounds.south()) / (bounds.north() - bounds.south())));
  }

  /** Cell coordinates are calculated just once per grid resolution; draw needs no geography logic. */
  static List<Point> landCells(Bounds bounds, int cols, int rows) {
    var cells = new ArrayList<Point>();
    for (int col = 0; col < cols; col++) for (int row = 0; row < rows; row++) {
      double lon = bounds.west() + (col + .5) * (bounds.east() - bounds.west()) / cols;
      double lat = bounds.south() + (row + .5) * (bounds.north() - bounds.south()) / rows;
      if (LAND.stream().anyMatch(p -> p.contains(lon,lat)))
        cells.add(new Point(col, row));
    }
    return List.copyOf(cells);
  }
  private WorldMapGrid() {}
}
