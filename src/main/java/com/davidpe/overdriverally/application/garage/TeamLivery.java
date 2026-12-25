package com.davidpe.overdriverally.application.garage;

import com.davidpe.overdriverally.domain.player.AstraSpriteSheet;

/** Car-specific team colours, used identically for the complete crew atlas and assigned box. */
public enum TeamLivery {
  ASTRA(0xE56B24), PORSCHE(0x515A6B), AUDI(0xD3D7DF), MINI(0x39363E), SUBARU(0x256BD0), LANCIA(0xDDE3EA), FORD(0x176E37), PEUGEOT(0xE9BE20), TOYOTA(0xBC2535);

  private final int rgb;
  TeamLivery(int rgb) { this.rgb = rgb; }
  public int rgb() { return rgb; }

  /** Compatibility for existing descriptor construction seams; production catalog declares them. */
  public static TeamLivery forArt(AstraSpriteSheet.ArtSet art) {
    if (AstraSpriteSheet.PORSCHE.equals(art)) return PORSCHE;
    if (AstraSpriteSheet.AUDI.equals(art)) return AUDI;
    if (AstraSpriteSheet.MINI.equals(art)) return MINI;
    if (AstraSpriteSheet.SUBARU_IMPREZA_GC8_TRAINING_RIVAL.equals(art)) return SUBARU;
    if (AstraSpriteSheet.LANCIA_DELTA.equals(art)) return LANCIA;
    if (AstraSpriteSheet.FORD_ESCORT.equals(art)) return FORD;
    if (AstraSpriteSheet.PEUGEOT_205.equals(art)) return PEUGEOT;
    if (AstraSpriteSheet.TOYOTA_CELICA.equals(art)) return TOYOTA;
    return ASTRA;
  }
}
