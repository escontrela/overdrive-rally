package com.davidpe.overdriverally.infrastructure.persistence;

import com.davidpe.overdriverally.application.race.TrainingHallOfFameRepository;
import com.davidpe.overdriverally.domain.race.TrainingHallOfFame;
import com.davidpe.overdriverally.domain.race.TrainingLapRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;

/** Versioned, bounded, atomic local-file persistence for the training Hall of Fame. */
public final class LocalTrainingHallOfFameRepository implements TrainingHallOfFameRepository {
  public static final int FORMAT_VERSION = 1;
  private static final long MAX_FILE_BYTES = 16_384;
  private static final String HEADER = "OVERDRIVE_RALLY_HOF";

  private final Path directory;
  private final Path file;
  private boolean loaded;
  private boolean writable;

  public LocalTrainingHallOfFameRepository() {
    this(Path.of(System.getProperty("user.home"), ".overdrive-rally", "hall-of-fame"));
  }

  /** Directory injection keeps persistence isolated in tests and smoke runs. */
  public LocalTrainingHallOfFameRepository(Path directory) {
    this.directory = Objects.requireNonNull(directory, "directory").toAbsolutePath().normalize();
    this.file = this.directory.resolve("practice-track-v" + FORMAT_VERSION + ".tsv");
  }

  public Path file() { return file; }

  @Override
  public LoadResult load(String trackId) {
    if (trackId == null || trackId.isBlank()) throw new IllegalArgumentException("Track id is required");
    TrainingHallOfFame empty = TrainingHallOfFame.empty(trackId);
    LoadResult result;
    try {
      if (Files.notExists(file)) {
        result = LoadResult.loaded(empty);
      } else if (!Files.isRegularFile(file) || Files.size(file) > MAX_FILE_BYTES) {
        result = LoadResult.failed(empty, "Records unavailable — invalid local file");
      } else {
        result = LoadResult.loaded(parse(Files.readString(file, StandardCharsets.UTF_8), trackId));
      }
    } catch (IOException | SecurityException failure) {
      result = LoadResult.failed(empty, "Records unavailable — local file could not be read");
    } catch (RuntimeException invalid) {
      result = LoadResult.failed(empty, "Records unavailable — local file is corrupt");
    }
    loaded = true;
    writable = result.writable();
    return result;
  }

  @Override
  public void save(TrainingHallOfFame ranking) {
    Objects.requireNonNull(ranking, "ranking");
    if (!loaded) throw new IllegalStateException("load() must be called before save()");
    if (!writable) throw new IllegalStateException("Refusing to overwrite unavailable Hall of Fame data");
    Path temporary = null;
    try {
      Files.createDirectories(directory);
      temporary = Files.createTempFile(directory, "practice-track-", ".tmp");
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

  private static TrainingHallOfFame parse(String data, String expectedTrackId) {
    String[] lines = data.split("\\R", -1);
    if (lines.length < 1 || lines[0].isBlank()) throw new IllegalArgumentException("Missing header");
    String[] header = lines[0].split("\\t", -1);
    if (header.length != 3 || !HEADER.equals(header[0]) || !Integer.toString(FORMAT_VERSION).equals(header[1])) {
      throw new IllegalArgumentException("Unsupported Hall of Fame format");
    }
    String track = new String(Base64.getUrlDecoder().decode(header[2]), StandardCharsets.UTF_8);
    if (!expectedTrackId.equals(track)) throw new IllegalArgumentException("Unexpected track id");
    List<TrainingLapRecord> rows = new ArrayList<>();
    for (int i = 1; i < lines.length; i++) {
      if (lines[i].isEmpty() && i == lines.length - 1) continue;
      String[] columns = lines[i].split("\\t", -1);
      if (columns.length != 3) throw new IllegalArgumentException("Invalid row");
      String initials = new String(Base64.getUrlDecoder().decode(columns[1]), StandardCharsets.UTF_8);
      long duration = Long.parseLong(columns[2]);
      rows.add(new TrainingLapRecord(columns[0], track, initials, duration));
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
      result.append(row.id()).append('\t').append(initials).append('\t').append(row.durationMillis()).append('\n');
    }
    return result.toString();
  }
}
