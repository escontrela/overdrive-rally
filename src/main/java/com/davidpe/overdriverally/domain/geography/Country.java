package com.davidpe.overdriverally.domain.geography;

/** Nationality and country of a fixed, fictional driver origin or circuit venue. */
public enum Country {
  SPAIN("ES", "Spain"), PORTUGAL("PT", "Portugal"), ITALY("IT", "Italy"),
  MEXICO("MX", "Mexico"), GERMANY("DE", "Germany"), CHILE("CL", "Chile"),
  BELGIUM("BE", "Belgium");

  private final String code;
  private final String displayName;
  Country(String code, String displayName) { this.code = code; this.displayName = displayName; }
  public String code() { return code; }
  public String displayName() { return displayName; }
}
