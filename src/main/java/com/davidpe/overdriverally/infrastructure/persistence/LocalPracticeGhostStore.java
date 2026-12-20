package com.davidpe.overdriverally.infrastructure.persistence;

import com.davidpe.overdriverally.application.race.PracticeGhost;
import com.davidpe.overdriverally.application.race.PracticeGhost.Lap;
import com.davidpe.overdriverally.application.race.PracticeGhost.Pose;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;

/** Best-effort, versioned storage separate from the Hall of Fame. */
public final class LocalPracticeGhostStore implements PracticeGhost.Store {
  private static final int MAGIC = 0x4f524731;
  private final Path folder;

  public LocalPracticeGhostStore() {
    this(Path.of(System.getProperty("user.home"), ".overdrive-rally", "practice-ghosts"));
  }

  public LocalPracticeGhostStore(Path folder) { this.folder = folder; }

  private Path file(String trackId, String carId) {
    if (!trackId.matches("[A-Za-z0-9_-]+") || !carId.matches("[A-Za-z0-9_-]+")) {
      throw new IllegalArgumentException("Invalid ghost key");
    }
    return folder.resolve(trackId).resolve(carId + ".ghost");
  }

  @Override public Lap load(String trackId, String carId) {
    try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file(trackId, carId))))) {
      if (in.readInt() != MAGIC) return null;
      double duration = in.readDouble();
      int count = in.readInt();
      if (count < 2 || count > PracticeGhost.MAX_POSES) return null;
      var poses = new ArrayList<Pose>(count);
      for (int i = 0; i < count; i++) {
        poses.add(new Pose(in.readDouble(), in.readFloat(), in.readFloat(), in.readFloat()));
      }
      return in.read() == -1 ? new Lap(duration, poses) : null;
    } catch (IOException | IllegalArgumentException | SecurityException ignored) {
      return null;
    }
  }

  @Override public void save(String trackId, String carId, Lap lap) {
    Path temporary = null;
    try {
      Path target = file(trackId, carId);
      Files.createDirectories(target.getParent());
      temporary = Files.createTempFile(target.getParent(), "ghost-", ".tmp");
      try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
        out.writeInt(MAGIC);
        out.writeDouble(lap.seconds());
        out.writeInt(lap.poses().size());
        for (Pose pose : lap.poses()) {
          out.writeDouble(pose.seconds());
          out.writeFloat(pose.x());
          out.writeFloat(pose.y());
          out.writeFloat(pose.heading());
        }
      }
      try {
        Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException ignored) {
        Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException | IllegalArgumentException | SecurityException ignored) {
      // Preserve the session's in-memory best; storage trouble must not interrupt gameplay.
    } finally {
      if (temporary != null) {
        try { Files.deleteIfExists(temporary); } catch (IOException | SecurityException ignored) { }
      }
    }
  }
}
