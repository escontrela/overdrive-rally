# OVE-52: reusable menu and settings evidence

## Automated verification

- `mvn clean test` — passed, 359 tests, 0 failures/errors.
- `git diff --check` — passed.
- `MenuModelTest` exercises empty/single-item menus, circular movement, stable-ID confirmation, distinct back result, visible-window movement, dynamic option replacement and invalid inputs.
- `VideoSettingsMenuStateTest` exercises a 23-resolution catalog, page movement into the controls, camera options, stable resolution ID confirmation and back.
- `GameInput` remains the sole keyboard edge detector; screens only react to `justPressed`, so holding a navigation key does not generate repeated selection actions.

## Settings render captures

Captured from the real `VideoSettingsScreen` renderer using an LWJGL3 GL context and RGBA framebuffer. Video modes are simulated; no host monitor mode was changed.

| Viewport | Capture |
|---|---|
| 800 × 600 | [settings-4x3-800x600.png](captures/settings-4x3-800x600.png) |
| 1280 × 720 | [settings-16x9-1280x720.png](captures/settings-16x9-1280x720.png) |
| 1280 × 800 | [settings-16x10-1280x800.png](captures/settings-16x10-1280x800.png) |
| 23 modes, page 3, focus on camera | [settings-long-list-scroll-800x600.png](captures/settings-long-list-scroll-800x600.png) |
| Welcome at 800 × 600 | [welcome-menu-800x600.png](captures/welcome-menu-800x600.png) |

The images show the actual scenic background, both grouped panels, mode labels, camera options and controls. The long-list capture is rendered at page 3 with the focus on `LEJANA`; the selected row remains visible while the resolution list is paged. The Welcome capture shows both selectable menu rows and the centered title/logo.

## Interactive GL harness

The temporary GL harness uses LWJGL3 with a hidden 64 × 64 host window and framebuffer captures at the logical target sizes. It injects one arrow edge at a time through `GameInput.poll()` and renders the actual screens after each edge. The video backend is simulated; no physical display settings are changed. Reproduction command:

```bash
mvn -q dependency:build-classpath -Dmdep.outputFile=target/ove52-classpath.txt
CP="target/classes:$(cat target/ove52-classpath.txt)"
javac -cp "$CP" -d target/ove52-classes docs/evidence/ove-32/Ove32SettingsHarness.temporary.java
java -XstartOnFirstThread -cp "target/ove52-classes:$CP" Ove32SettingsHarness "$(pwd)/docs/evidence/ove-52/captures"
```

Observed process result: `OVE32_SETTINGS_QA_DONE`, exit code 0.
