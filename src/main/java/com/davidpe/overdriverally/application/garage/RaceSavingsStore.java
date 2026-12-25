package com.davidpe.overdriverally.application.garage;

/** Persistence port: each unique completed event can credit virtual euros only once. */
public interface RaceSavingsStore {
  long balance();
  boolean credit(String eventId, long euros);
}
