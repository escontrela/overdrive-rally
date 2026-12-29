package com.davidpe.overdriverally.infrastructure.gdx.screen;

import com.davidpe.overdriverally.domain.track.CircuitLandscape.GroundTheme;

/** Interprets physical wheel contacts for presentation only. The historic grass mask actually
 * denotes off-track wheels; urban shoulders are paved, but still enforce off-track rules. */
enum SurfaceTrailPolicy {
  NATURAL, URBAN;

  static SurfaceTrailPolicy forTheme(GroundTheme theme) {
    return theme == GroundTheme.URBAN ? URBAN : NATURAL;
  }

  int grassContacts(int offTrackMask,int sandMask) {
    return this == URBAN ? 0 : offTrackMask & ~sandMask & 0b1111;
  }

  /** Permit the existing rubber marks on paved shoulders even without braking. On the racing
   * surface, preserve the normal braking/slip requirement. Loose runoff never emits rubber. */
  int rubberContacts(boolean sliding,int offTrackMask,int sandMask) {
    if(this == URBAN) return (sliding ? ~sandMask : offTrackMask & ~sandMask) & 0b1111;
    return sliding ? ~offTrackMask & ~sandMask & 0b1111 : 0;
  }
}
