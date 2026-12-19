package com.davidpe.overdriverally.infrastructure.persistence;

import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Versioned, bounded, atomic local-file persistence for the training Hall of Fame.
 *
 * <p><b>Format version vs layout revision.</b> {@link #FORMAT_VERSION} describes the TSV schema
 * (header plus rows) and stays in the file header. The layout revision is the track id owned by
 * {@link TrackDefinition}: replacing the circuit changes the id, not the format.
 *
 * <p><b>OVE-177 car column.</b> Format v2 appends a fourth TSV column with the stable car id
 * driven for the lap (plain text; catalog ids are kebab-case), or {@code -} for a record with no
 * known car. Format v1 rows have only three columns (id, initials, duration) and are read as
 * unknown-car records: loading never rewrites a file, and only a later legitimate save rewrites
 * it as v2, preserving every legacy row's time, initials and order with its car still unknown
 * (never inferred from the current selection).
 *
 * <p><b>Paths.</b> The active Monza-like layout is stored in {@code <trackId>.hof.tsv}
 * ({@code practice-track-monza-v9.hof.tsv}), a separate file from the oval and from the previous
 * width, grandstand, cone, runoff, pit-lane and pre-OVE-149-handling revisions
 * {@code practice-track-monza-v8.hof.tsv} and {@code practice-track-monza-v7.hof.tsv},
 * {@code practice-track-monza-v6.hof.tsv}, {@code practice-track-monza-v5.hof.tsv},
 * {@code practice-track-monza-v4.hof.tsv}, {@code practice-track-monza-v3.hof.tsv} and
 * {@code practice-track-monza-v2.hof.tsv}. The legacy oval file
 * {@link #LEGACY_FILE_NAME} ({@code practice-track-v1.tsv}) is preserved untouched and
 * is only addressed when the legacy id {@link TrackDefinition#LEGACY_OVAL_TRACK_ID} is requested
 * explicitly; the active game never uses that id, so old times are neither migrated nor shown.
 * The v2, v3, v4, v5, v6 and v7 files are likewise kept but never read by the active game.
 * Track ids are validated against a strict kebab-case allowlist pattern and the resolved path
 * must stay inside the repository directory (no {@code ../} or absolute paths).
 *
 * <p>One repository instance can serve a catalog of circuits: load state, resolved file and
 * writability are keyed by track id, so consulting circuit B cannot redirect or unlock a save for
 * circuit A. A save still requires that exact track to have been loaded and writable.
 */
public final class LocalTrainingHallOfFameRepository implements TrainingHallOfFameRepository {
  /** TSV schema version written in the header; independent of the layout revision. */
  public static final int FORMAT_VERSION = 2;
  /** Historical TSV schema without a car column (OVE-177); still readable, never written. */
  public static final int LEGACY_FORMAT_VERSION = 1;
  /** Fourth-column marker for a record with no known car (a v1 legacy row or unknown car). */
  public static final String UNKNOWN_CAR_COLUMN = "-";
  /** Legacy oval file: preserved literally, never migrated or overwritten by the active layout. */
  public static final String LEGACY_FILE_NAME = "practice-track-v1.tsv";
  /** Suffix of the per-layout files. The format version is not part of the name. */
  public static final String ACTIVE_FILE_SUFFIX = ".hof.tsv";

  private static final long MAX_FILE_BYTES = 16_384;
  private static final String HEADER = "OVERDRIVE_RALLY_HOF";
  private static final int MAX_TRACK_ID_LENGTH = 64;
  private static final Pattern SAFE_TRACK_ID = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

  private final Path directory;
  /** Loaded track ids keep independent paths/writability so one repository can serve a catalog. */
  private final Map<String, Path> files = new HashMap<>();
  private final Set<String> loadedTracks = new HashSet<>();
  private final Map<String, Boolean> writableByTrack = new HashMap<>();

  public LocalTrainingHallOfFameRepository() {
    this(Path.of(System.getProperty("user.home"), ".overdrive-rally", "hall-of-fame"));
  }

  /** Directory injection keeps persistence isolated in tests and smoke runs. */
  public LocalTrainingHallOfFameRepository(Path directory) {
    this.directory = Objects.requireNonNull(directory, "directory").toAbsolutePath().normalize();
  }

  /**
   * File for a track id: the preserved legacy path for {@code first-circuit}, otherwise
   * {@code <trackId>.hof.tsv}. Rejects ids that could escape the directory.
   */
  public Path fileFor(String trackId) {
    requireValidTrackId(trackId);
    String name = TrackDefinition.LEGACY_OVAL_TRACK_ID.equals(trackId)
        ? LEGACY_FILE_NAME
        : trackId + ACTIVE_FILE_SUFFIX;
    Path resolved = directory.resolve(name).normalize();
    if (!directory.equals(resolved.getParent())) {
      throw new IllegalArgumentException("Track id escapes the Hall of Fame directory");
    }
    return resolved;
  }

  @Override
  public LoadResult load(String trackId) {
    Path target = fileFor(trackId);
    TrainingHallOfFame empty = TrainingHallOfFame.empty(trackId);
    LoadResult result;
    try {
      if (Files.notExists(target)) {
        result = LoadResult.loaded(empty);
      } else if (!Files.isRegularFile(target) || Files.size(target) > MAX_FILE_BYTES) {
        result = LoadResult.failed(empty, "Records unavailable - invalid local file");
      } else {
        result = LoadResult.loaded(parse(Files.readString(target, StandardCharsets.UTF_8), trackId));
      }
    } catch (IOException | SecurityException failure) {
      result = LoadResult.failed(empty, "Records unavailable - local file could not be read");
    } catch (RuntimeException invalid) {
      result = LoadResult.failed(empty, "Records unavailable - local file is corrupt");
    }
    files.put(trackId, target);
    loadedTracks.add(trackId);
    writableByTrack.put(trackId, result.writable());
    return result;
  }

  @Override
  public void save(TrainingHallOfFame ranking) {
    Objects.requireNonNull(ranking, "ranking");
    String trackId = ranking.trackId();
    if (!loadedTracks.contains(trackId)) {
      throw new IllegalStateException("load() must be called before save() for " + trackId);
    }
    if (!Boolean.TRUE.equals(writableByTrack.get(trackId))) {
      throw new IllegalStateException("Refusing to overwrite unavailable Hall of Fame data for " + trackId);
    }
    Path file = files.get(trackId);
    Path temporary = null;
    try {
      Files.createDirectories(directory);
      temporary = Files.createTempFile(directory, "hall-of-fame-", ".tmp");
      Files.writeString(temporary, serialize(ranking), StandardCharsets.UTF_8);
      try {
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException unsupported) {
        Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException | SecurityException failure) {
      throw new IllegalStateException("Could not save local Hall of Fame", failure);
    } finally {
      if (temporary != null) {
        try { Files.deleteIfExists(temporary); } catch (IOException ignored) { /* preserve save outcome */ }
      }
    }
  }

  private static void requireValidTrackId(String trackId) {
    if (trackId == null || trackId.isBlank()) throw new IllegalArgumentException("Track id is required");
    if (trackId.length() > MAX_TRACK_ID_LENGTH || !SAFE_TRACK_ID.matcher(trackId).matches()) {
      throw new IllegalArgumentException("Unsafe track id: " + trackId);
    }
  }

  private static TrainingHallOfFame parse(String data, String expectedTrackId) {
    String[] lines = data.split("\\R", -1);
    if (lines.length < 1 || lines[0].isBlank()) throw new IllegalArgumentException("Missing header");
    String[] header = lines[0].split("\\t", -1);
    // v1 (no car column) and v2 (car column, OVE-177) are both readable; anything else is corrupt
    // and stays read-only, so a bad upgrade can never replace valid times with an empty table.
    boolean supportedVersion = header.length == 3 && HEADER.equals(header[0])
        && (Integer.toString(LEGACY_FORMAT_VERSION).equals(header[1])
            || Integer.toString(FORMAT_VERSION).equals(header[1]));
    if (!supportedVersion) {
      throw new IllegalArgumentException("Unsupported Hall of Fame format");
    }
    String track = new String(Base64.getUrlDecoder().decode(header[2]), StandardCharsets.UTF_8);
    if (!expectedTrackId.equals(track)) throw new IllegalArgumentException("Unexpected track id");
    List<TrainingLapRecord> rows = new ArrayList<>();
    for (int i = 1; i < lines.length; i++) {
      if (lines[i].isEmpty() && i == lines.length - 1) continue;
      String[] columns = lines[i].split("\\t", -1);
      if (columns.length != 3 && columns.length != 4) throw new IllegalArgumentException("Invalid row");
      String initials = new String(Base64.getUrlDecoder().decode(columns[1]), StandardCharsets.UTF_8);
      long duration = Long.parseLong(columns[2]);
      // A missing column (v1), an empty column and the "-" marker all mean car unknown. Any other
      // value is preserved verbatim, even when this build's catalog does not know the id.
      String carId = null;
      if (columns.length == 4) {
        String column = columns[3].trim();
        carId = column.isEmpty() || UNKNOWN_CAR_COLUMN.equals(column) ? null : column;
      }
      rows.add(new TrainingLapRecord(columns[0], track, initials, duration, carId));
      if (rows.size() > TrainingHallOfFame.MAX_ENTRIES) throw new IllegalArgumentException("Too many rows");
    }
    return TrainingHallOfFame.of(track, rows);
  }

  private static String serialize(TrainingHallOfFame ranking) {
    String track = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(ranking.trackId().getBytes(StandardCharsets.UTF_8));
    StringBuilder result = new StringBuilder(128)
        .append(HEADER).append('\t').append(FORMAT_VERSION).append('\t').append(track).append('\n');
    for (TrainingLapRecord row : ranking.entries()) {
      String initials = Base64.getUrlEncoder().withoutPadding()
          .encodeToString(row.initials().getBytes(StandardCharsets.UTF_8));
      // Unknown-car rows keep the explicit marker so upgrading a v1 file on this legitimate save
      // preserves their times/initials/order without attributing them to any car.
      String carColumn = row.carId() == null ? UNKNOWN_CAR_COLUMN : row.carId();
      result.append(row.id()).append('\t').append(initials).append('\t').append(row.durationMillis())
          .append('\t').append(carColumn).append('\n');
    }
    return result.toString();
  }
}
