# UI image assets

- `overdrive-rally-logo-v1.png` is the standalone Overdrive Rally wordmark, exported as RGBA with a transparent background. Screens may scale it over the existing welcome background; each screen that loads it owns and disposes its texture.
- `trainer_portrait.png` is the pixel-art trainer portrait (team cap and headset, 1254x1254 RGB) for the OVE-171 training notification card. `NotificationCard` loads it once with nearest filtering and the owning `Stage1Screen` releases it on dispose; do not regenerate or replace it with a photographic version.
