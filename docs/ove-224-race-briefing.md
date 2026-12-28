# OVE-224 — Event briefing before racing

Both Simple Race and Training One to One use the same event-manifest screen after settings.
The screen shows the host circuit, projected fictional driver origins, country flags, names,
and vehicle thumbnails from the actual driving art. ENTER starts the already-existing qualifying
or duel phase; ESC returns to the same setup instance and choices. Opening or canceling a
briefing does not create a TrackSession or event/payout ID. A confirmation consumes the frozen
selection, so changing a menu selection later cannot silently change a confirmed event.

## Responsibilities

- `DriverProfile` owns stable id, display name and optional fixed `GeoLocation`, independent of art,
  car, controls and simulation. The local profile's Spanish origin is a game-world reference,
  not device geolocation. All five production IA profiles have known fictional public city origins.
- `RaceDriver` combines profile + car for an event. The same `RaceRivalCatalog` supplies Simple Race
  and all five selectable One to One opponents. The selected ID also identifies the simulated duel
  rival in DrivingCommands, contact effects and pit state. Free practice retains its existing
  optional training rival. No change to physical or timing rules.
- `CircuitDescriptor` owns optional `CircuitVenue` metadata. Real GP lengths are labelled as real,
  not substituted for the simplified in-game track lengths. Track thumbnails still use the
  actual game centerline.
- `RaceBriefing` freezes mode, track definition, selected time, laps and ordered driver roster.
  `RaceBriefingScreen` is presentation only, with no connection setup or location services. A future
  championship or multiplayer lobby can use the same manifest and renderer.
- The world and local Europe inset are original simplified vector/grid artwork from public
  geographic references; the inset separates close European markers; numbers match the line-up.
- Existing circuit scope remains unchanged: Monza for One to One, Monza and Spa for Simple Race.
- The application composition root still owns transitions; shared GameInput edge handling prevents
  ENTER/ESC held across screens from triggering another action. Joy-Con routes use the same edges.

Venue length references: [Autodromo Nazionale Monza](https://www.monzanet.it/en/circuit/) (5793 m)
and [Circuit de Spa-Francorchamps](https://www.spa-francorchamps.be/en/the-circuit) (7004 m).
The city coordinates are approximate public geographical references used for display only.

## Validation

Full Java suite and focused briefing/identity/catalog/flow tests. A repeatable visual regression
runner (`scripts/HeadlessRaceBriefingEvidence.java`, compiled with `HeadlessSimpleRaceEvidence.java`)
uses the actual LibGDX renderer on Mesa EGL. It traverses the real setup input handlers, checks
both confirmation and cancel transitions, then starts the corresponding actual sessions. Captures:
SPA night with six drivers and retained settings, Monza with selected Ford Escort rival and
actual driving grid, 800×600/1280×720. Physical macOS display/Joy-Con validation remains with PO.
