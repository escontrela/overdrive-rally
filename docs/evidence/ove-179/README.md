# OVE-179 — Circular HUD

The approved concept is implemented as a 116-unit translucent disk: dominant centered speed, km/h below, small RPM, upper-left T, upper-right gear/A and separate parking brake indicator. The left annular RPM strip spans 228° to 118° clockwise, with a persistent red upper zone and clamped continuous fill driven by the existing engine mapping. Numeric RPM turns red at the existing redline.

The SansSerif bold bitmap atlas is generated once with Java2D (`java scripts/GenerateHudFont.java src/main/resources/assets/ui`); runtime only loads the atlas, uses linear sampling and disposes it with the screen. No new runtime dependency.

Real Apple M1 OpenGL captures at 800×600 and 1280×720 were produced with the existing Ove171EvidenceCapture, writing to this directory. They verify the idle HUD and coexistence with the trainer card. They do not prove high-RPM or driving transitions; EngineHudMeterTest covers the existing numeric boundaries. Focused Stage1HudLayoutTest, EngineHudMeterTest and NotificationCardTest pass.

PO refinement: all dial text reduced (speed 0.42, units 0.15, secondary text 0.12, gear 0.20 font scale). Lateral indicators repositioned for the 116-unit disk. Background RGBA is now exactly the lap timer panel value (0.025, 0.035, 0.05, 0.48).

The redline reference uses muted red (RGBA 0.55/0.27/0.25/0.55). Only the live RPM fill and numeric warning use vivid red when the existing redline threshold is reached.

Final placement: circular HUD at lower-right, horizontal trainer card at lower-left (preferred width 320, minimum height 50, grows with wrapped content). Text is left aligned. Card width is independent of dial size, reserving a gap before the dial; fixed an erroneous diagonal right border.
