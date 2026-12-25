package com.davidpe.overdriverally.infrastructure.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.davidpe.overdriverally.application.garage.RaceSavingsStore;
import java.util.Objects;
import java.util.function.Supplier;

/** A single persisted value records balance and credited race IDs together. */
public final class LibGdxRaceSavingsStore implements RaceSavingsStore {
  private static final String KEY = "ledger";
  private final Supplier<Preferences> preferences;
  public LibGdxRaceSavingsStore() { this(() -> Gdx.app.getPreferences("overdrive-rally-savings")); }
  public LibGdxRaceSavingsStore(Supplier<Preferences> preferences) { this.preferences = Objects.requireNonNull(preferences); }

  @Override public long balance() { return parseBalance(preferences.get().getString(KEY, "0")); }

  @Override public synchronized boolean credit(String eventId, long euros) {
    if (euros < 0 || eventId == null || !eventId.matches("[a-zA-Z0-9-]+"))
      throw new IllegalArgumentException("Invalid race reward");
    if (euros == 0) return false;
    Preferences p = preferences.get();
    String old = p.getString(KEY, "0");
    String[] tokens = old.split("\\|");
    long balance = parseBalance(old);
    for (int i = 1; i < tokens.length; i++) if (tokens[i].equals(eventId)) return false;
    String suffix = old.indexOf('|') >= 0 ? old.substring(old.indexOf('|')) : "";
    String next = Math.addExact(balance, euros) + suffix + "|" + eventId;
    p.putString(KEY, next);
    try { p.flush(); }
    catch (RuntimeException failure) { p.putString(KEY, old); throw failure; }
    return true;
  }
  private static long parseBalance(String value) {
    long v = Long.parseLong(value.split("\\|",2)[0]);
    if (v < 0) throw new IllegalStateException("Invalid virtual savings");
    return v;
  }
}
