package com.davidpe.overdriverally.application.race;

import com.davidpe.overdriverally.domain.race.LapTimer;
import java.util.ArrayList;
import java.util.List;

/** Simulated-time recording and presentation only: never feeds the race or the Hall of Fame. */
public final class PracticeGhost {
  public static final int MAX_POSES = 12_001;
  private static final double PERIOD = 0.05;

  public record Pose(double seconds, float x, float y, float heading) {
    public Pose {
      if (!Double.isFinite(seconds) || seconds < 0 || !Float.isFinite(x)
          || !Float.isFinite(y) || !Float.isFinite(heading)) {
        throw new IllegalArgumentException("Invalid ghost pose");
      }
    }
  }

  public record Lap(double seconds, List<Pose> poses) {
    public Lap {
      poses = List.copyOf(poses);
      if (!(seconds > 0) || !Double.isFinite(seconds) || poses.size() < 2
          || poses.size() > MAX_POSES || poses.getFirst().seconds() != 0
          || poses.getLast().seconds() != seconds) {
        throw new IllegalArgumentException("Invalid ghost lap");
      }
      double previous = -1;
      for (Pose pose : poses) {
        if (pose.seconds() <= previous) throw new IllegalArgumentException("Unordered ghost lap");
        previous = pose.seconds();
      }
    }

    public Pose at(double elapsed) {
      if (elapsed <= 0) return poses.getFirst();
      if (!(elapsed <= seconds)) return null;
      int low = 0, high = poses.size() - 1;
      while (high - low > 1) {
        int mid = (low + high) >>> 1;
        if (poses.get(mid).seconds() <= elapsed) low = mid; else high = mid;
      }
      Pose a = poses.get(low), b = poses.get(high);
      return between(elapsed, (elapsed - a.seconds()) / (b.seconds() - a.seconds()),
          a.x(), a.y(), a.heading(), b.x(), b.y(), b.heading());
    }
  }

  public interface Store {
    Lap load(String trackId, String carId);
    void save(String trackId, String carId, Lap lap);
  }

  private final String trackId;
  private final String carId;
  private final Store store;
  private final List<Pose> poses = new ArrayList<>();
  private Lap best;
  private boolean recording;
  private boolean visible;

  public PracticeGhost(String trackId, String carId, Store store) {
    this.trackId = trackId;
    this.carId = carId;
    this.store = store;
    best = store.load(trackId, carId);
  }

  /** Called after the authoritative tracker consumes the same resolved movement segment. */
  public void segment(boolean wasRunning, double oldTime, int oldCount, LapTimer timer,
      double dt, float x0, float y0, float h0, float x1, float y1, float h1) {
    if (!timer.running()) return;
    double now = timer.currentSeconds();
    boolean validFinish = timer.completedLaps() > oldCount;
    boolean boundary = !wasRunning || validFinish || oldTime + dt - now > 1e-8;
    if (boundary) {
      double fraction = Math.max(0, Math.min(1, (dt - now) / dt));
      Pose line = between(0, fraction, x0, y0, h0, x1, y1, h1);
      if (validFinish && recording && (best == null || timer.lastSeconds() < best.seconds())) {
        double duration = timer.lastSeconds();
        while (poses.size() > 1 && poses.getLast().seconds() >= duration) poses.removeLast();
        poses.add(new Pose(duration, line.x(), line.y(), line.heading()));
        best = new Lap(duration, poses);
        store.save(trackId, carId, best);
      }
      poses.clear();
      poses.add(line);
      recording = true;
      oldTime = 0;
      x0 = line.x();
      y0 = line.y();
      h0 = line.heading();
    }
    if (!recording || now <= oldTime) return;
    double next = poses.size() * PERIOD;
    while (next <= now) {
      if (poses.size() >= MAX_POSES - 1) {
        discardRecording();
        return;
      }
      poses.add(between(next, Math.max(0, (next - oldTime) / (now - oldTime)),
          x0, y0, h0, x1, y1, h1));
      next = poses.size() * PERIOD;
    }
  }

  public void discardRecording() {
    poses.clear();
    recording = false;
  }

  public void toggleVisibility() { visible = !visible; }

  public boolean isVisible() { return visible; }

  public Pose visiblePose(LapTimer timer) {
    return visible && best != null && timer.running() ? best.at(timer.currentSeconds()) : null;
  }

  private static Pose between(double t, double a,
      float x0, float y0, float h0, float x1, float y1, float h1) {
    double turn = Math.IEEEremainder((double) h1 - h0, 360);
    return new Pose(t, (float) (x0 + (x1 - x0) * a),
        (float) (y0 + (y1 - y0) * a), (float) (h0 + turn * a));
  }
}
