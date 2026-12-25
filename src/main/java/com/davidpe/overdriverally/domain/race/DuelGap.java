package com.davidpe.overdriverally.domain.race;

import com.davidpe.overdriverally.domain.collision.CollisionSolver.PathPoint;
import com.davidpe.overdriverally.domain.track.TrackDefinition;
import com.davidpe.overdriverally.domain.track.TrackPoint;
import com.davidpe.overdriverally.domain.track.TrackSurface;
import java.util.ArrayList;
import java.util.List;

/**
 * Read-only duel timing comparison by actual passage at the same canonical track progress.
 * Positive means the player is behind. It never advances the official clock or validates laps.
 * Off-route jumps do not generate fictitious passage times; comparison is unavailable where
 * there is no recorded crossing. Both traces share the session's fixed-step time.
 */
public final class DuelGap {
  private final TrackSurface surface;
  private final double length;
  private final double finish;
  private final Trace player;
  private final Trace rival;
  private double gap = Double.NaN;

  public DuelGap(TrackDefinition definition, TrackPoint playerStart, TrackPoint rivalStart) {
    surface = new TrackSurface(definition.track(), definition.runoff().sand(), definition.pitLane());
    length = definition.track().centerlineLength();
    var line = definition.finishLine().center();
    finish = surface.canonicalProgressAt(line.x(), line.y());
    player = new Trace(playerStart);
    rival = new Trace(rivalStart);
  }

  /** NaN when a genuine comparison is not yet possible. */
  public double seconds() { return gap; }

  public void observe(List<PathPoint> playerPath, List<PathPoint> rivalPath,
      double endSeconds, double tickSeconds) {
    observe(playerPath, rivalPath, endSeconds, tickSeconds, true);
  }

  /** Reverse recovery still tracks the actual pose and clock, never a new passage sample. */
  public void observe(List<PathPoint> playerPath, List<PathPoint> rivalPath,
      double endSeconds, double tickSeconds, boolean rivalCredit) {
    double startSeconds = endSeconds - tickSeconds;
    player.observe(playerPath, startSeconds, tickSeconds, true);
    rival.observe(rivalPath, startSeconds, tickSeconds, rivalCredit);
    gap = Double.NaN;
    if (!rivalCredit || !player.onTrack || !rival.onTrack) return;
    if (Math.abs(player.progress - rival.progress) < 0.1) { gap = 0; return; }
    boolean behind = player.progress < rival.progress;
    Trace leader = behind ? rival : player;
    Trace follower = behind ? player : rival;
    double crossing = leader.firstTimeAt(follower.progress);
    if (Double.isFinite(crossing)) gap = (behind ? 1 : -1) * Math.max(0, endSeconds - crossing);
  }

  private record Passage(double from, double to, double start, double end) {
    double timeAt(double progress) {
      if (progress < from || progress > to) return Double.NaN;
      return start + (end - start) * (progress - from) / (to - from);
    }
  }

  private final class Trace {
    private final List<Passage> passages = new ArrayList<>();
    private final double initialProgress;
    private double progress;
    private double highWater;
    private double lastCanonical;
    private double lastTime;
    private float lastX, lastY;
    private boolean onTrack;

    Trace(TrackPoint start) {
      lastX = start.x(); lastY = start.y();
      var startSample = surface.sampleProgress(lastX, lastY);
      lastCanonical = startSample.canonicalProgress();
      initialProgress = Math.IEEEremainder(lastCanonical - finish, length);
      progress = initialProgress;
      highWater = progress;
      onTrack = startSample.drivable();
    }

    void observe(List<PathPoint> path, double tickStart, double dt, boolean credit) {
      for (var point : path) observe(point.x(), point.y(), tickStart + dt * point.timeFraction(), credit);
    }

    void observe(float x, float y, double time, boolean credit) {
      if (x == lastX && y == lastY) {
        lastTime = Math.max(lastTime, time);
        return;
      }
      var sample = surface.sampleProgress(x, y);
      double canonical = sample.canonicalProgress();
      double delta = Math.IEEEremainder(canonical - lastCanonical, length);
      double before = progress;
      progress += delta;
      boolean nextOnTrack = sample.drivable();
      double distance = Math.hypot(x - lastX, y - lastY);
      // A projection across disconnected nearby track sections or a zero-time correction
      // is not a travelled segment. Never interpolate a time across it or across grass.
      boolean continuous = onTrack && nextOnTrack && time > lastTime
          && Math.abs(delta) <= Math.max(12.0, distance * 3.0 + 1.0);
      if (credit && progress > highWater) {
        if (continuous && delta > 0) {
          double from = Math.max(before, highWater);
          double at = lastTime + (time - lastTime) * (from - before) / delta;
          passages.add(new Passage(from, progress, at, time));
        }
        highWater = progress;
      }
      lastX = x; lastY = y;
      lastCanonical = canonical; lastTime = time; onTrack = nextOnTrack;
    }

    double firstTimeAt(double requested) {
      if (Math.abs(requested - initialProgress) < 1e-6) return 0;
      int low = 0, high = passages.size();
      while (low < high) {
        int mid = (low + high) >>> 1;
        if (passages.get(mid).to() < requested) low = mid + 1;
        else high = mid;
      }
      return low < passages.size() ? passages.get(low).timeAt(requested) : Double.NaN;
    }
  }
}
