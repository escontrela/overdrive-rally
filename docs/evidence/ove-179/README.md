# OVE-179 — Circular HUD

The approved concept is implemented as a 176-unit translucent disk: dominant centered speed, km/h below, small RPM, upper-left T, upper-right gear/A and separate parking brake indicator. The left annular RPM strip spans 228° to 118° clockwise, with a persistent red upper zone and clamped continuous fill driven by the existing engine mapping. Numeric RPM turns red at the existing redline.

The SansSerif bold bitmap atlas is generated once with Java2D (`java scripts/GenerateHudFont.java src/main/resources/assets/ui`); runtime only loads the atlas, uses linear sampling and disposes it with the screen. No new runtime dependency.

Real Apple M1 OpenGL captures at 800×600 and 1280×720 were produced with the existing Ove171EvidenceCapture, writing to this directory. They verify the idle HUD and coexistence with the trainer card. They do not prove high-RPM or driving transitions; EngineHudMeterTest covers the existing numeric boundaries. Focused Stage1HudLayoutTest, EngineHudMeterTest and NotificationCardTest pass.
