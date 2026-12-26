package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.RaceScore;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Presentation of the authoritative standings; never independently ranks or measures a driver. */
public final class RaceLeaderboard {
  private RaceLeaderboard() {}

  public record Entry(int position, String code, boolean player) {}

  public static List<Entry> from(List<RaceScore.Standing> standings, List<RaceDriver> drivers) {
    var byId = drivers.stream().collect(Collectors.toMap(RaceDriver::id, Function.identity()));
    return standings.stream().map(row -> {
      var driver = byId.get(row.id());
      return new Entry(row.position(), driver.player() ? "YOU" : initials(driver.name()), driver.player());
    }).toList();
  }

  static String initials(String name) {
    var words = name.strip().split("\\s+");
    StringBuilder code = new StringBuilder(3);
    for (int i = 0; i < Math.min(words.length, 3); i++) code.appendCodePoint(words[i].codePointAt(0));
    return code.toString().toUpperCase(Locale.ROOT);
  }
}
