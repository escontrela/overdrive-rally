# OVE-226 — Arteixo Street Circuit

Original fictional, closed race layout set in Arteixo (Galicia, Spain). The route is based on the user's annotated aerial reference: northbound Avenida Arsenio Iglesias beside the football field, the northern roundabouts and Avenida da Deputación, southbound Avenida da Ponte, Avenida de Fisterra (AC-552) and the southern connection through Avenida de Caión. The street route measures approximately **2,359 metres** before spline smoothing. The shared `TrackDistanceScale` converts local metres into world units, north-up. This is not an official real-world racing event or GP circuit.

## Data, original artwork and reproducibility

Street centerlines, approximate building footprints, sports grounds, parking areas and river centerline: **© OpenStreetMap contributors**, Open Database License (ODbL): https://www.openstreetmap.org/copyright and https://opendatacommons.org/licenses/odbl/1-0/. The adapted geographic dataset `arteixo-geodata.json` is made available under ODbL; source way IDs and bounding box are stored beside the derived coordinates. Generated geographic constants embed that dataset under the same attribution; unrelated original game code and art retain their existing terms. Google Maps was used as a visual reference for the overall layout and roof appearance, not as the source of raster assets. All buildings, industrial roofs, fields, sidewalks and race graphics are drawn with the project's original artwork and renderers.

To regenerate from a saved OpenStreetMap API XML snapshot (bounding box `-8.514,43.305,-8.501,43.316`):

```sh
python3 scripts/derive-arteixo-route.py area.osm /tmp/route.json
python3 scripts/generate-arteixo-geodata.py area.osm /tmp/route.json
python3 scripts/generate-arteixo-cover.py area.osm docs/tracks/arteixo-geodata.json
python3 scripts/generate-urban-concrete.py
python3 scripts/generate-circuit-scenery.py  # original SVG + PNG, requires Inkscape
```

This produces the local-meter route and source-linked geo dataset; the runtime makes no network requests. Future hand-tuning can adjust placement independently of the physical centerline.

## Game integration

- Practice Track and Simple Race share the third registered circuit; current One to One circuit availability remains unchanged. The briefing identifies a **mapped route** rather than a real GP length and credits OSM.
- Six garage modules/stalls in the football-field parking (east of Arsenio Iglesias), start/finish beside them, shared pit timing/refuel/crew and road-apron geometry. The urban fence uses the existing collision and render rail geometry, including the exterior through the pit opening and the far side of the pit lane. No gravel runoff on paved street shoulders.
- Mapped football grounds with original field markings, river, parking, secondary road and sidewalk artwork, generic pitched residential roofs, industrial roof variants inspired by Sabón. Oriented rectangle validation keeps the modeled buildings out of the racing surface and pit lane despite closely packed real footprints. Urban scenery is visual-only; shared track barriers provide the physical boundary. Day/night and crowd mode reuse the existing presentation systems. No extra fullscreen graphics passes.

Visual environment is an initial interpretation, not a survey-perfect urban reconstruction. Additional iterations can refine each landmark with David's zoomed reference images.

## Urban ground materials (second visual iteration)

The neutral concrete terrain replaces the field-like default grass. Seventy-two mapped OSM land-cover polygons retain the actual parks/green belt, school grounds, parking lots, industrial/residential parcels and brownfield soils. Original tiled grass, subtly jointed concrete and gravel textures are applied to the mapped polygons, with additional adapted courtyards around building footprints. These are geographic material regions, not copied satellite pixels. All polygons are triangulated once, culled by viewport and rendered using the existing road batch before racing asphalt, preserving the shared road geometry, grip, lap timing and barriers. No new fullscreen pass or animated noise. Existing Monza and Spa configurations opt out.

Urban shoulder contacts now use the same bounded rubber-mark pool as asphalt braking/slip, for both player and AI. Grass motes and green particles are suppressed on urban shoulders; normal track rubber still requires braking/slip. Off-track physics, lap validity, and Monza/Spa presentation remain unchanged.

## Verification

Geometry and six pit stalls, checkpoints, all barrier vertices off driving surfaces, sports pitches, river, secondary streets, independent venue metadata and audience are covered by `ArteixoCircuitTest`. The existing pan tool can render `scripts/capture-circuit-panorama.sh /tmp/arteixo.png 2600 COMPETITION DAY arteixo`. `scripts/ArteixoRaceEvidence.java` runs actual qualifying and a three-lap race with normal pilot input and shared physics, no teleportation or timing injection.

## Reusable loading transition

The production game now presents a reusable animated LOADING panel before the first circuit selector and before Practice, Duel, Qualifying or Race entry. A one-shot background task prepares the immutable circuit registry, session and scenery/audience/night-light plan without touching graphics resources. Settings and selection are captured on the render thread; ownership is handed back only at frame end. Texture uploads and native renderers remain on the GL thread. The panel is indeterminate (no invented percent), its title and segments animate while CPU work progresses, and errors offer a return to the menu. Existing synchronous test seams continue to work. `scripts/HeadlessLoadingEvidence.java` exercises the production transition pipeline in EGL, rather than a mock-up.

## Avenida da Ponte / Avenida de Fisterra (AC-552)

The first detailed neighbourhood revision uses David's aerial image as a visual reference and OSM way 145146098 (the roundabout), its nine lane/connection ways and 28 nearby individual building footprints. `scripts/generate-arteixo-junction.py area.osm` outputs the source-linked ODbL dataset `arteixo-ponte-junction.json` and Java constants. `scripts/generate-urban-houses.py` creates the optional original tile-roof atlas. The west-side vacant land and dirt track, curb island, splitter, road markings and roof palettes are original adaptations; the island is displaced slightly east to clear the widened racing lane and its collision rail. Textured public-road extensions are drawn beneath the authoritative circuit mesh, not treated as drivable or as a shortcut. Both physical metal rails continue past the junction, and the local racing edge has plain white markings instead of red-white pianos. No route, collision, checkpoint or lap-validity changes. Existing Monza/Spa kerbs remain unchanged.
