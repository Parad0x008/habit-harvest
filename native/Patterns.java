package app.mission365.daily;

import static app.mission365.daily.Rules.*;
import static java.time.temporal.ChronoUnit.DAYS;

import java.time.*;
import java.time.format.*;
import java.util.*;
import org.json.*;

// Pure calculations. Dates are event dates. No journal text leaves the device.
final class Patterns {
  static final String RAW = "Raw",
      MEAN = "Rolling mean",
      MEDIAN = "Rolling median",
      EMA = "Exponential";
  static final String[] MODES = {RAW, MEAN, MEDIAN, EMA};

  static final class Point {
    final LocalDate date;
    final double value, trend;
    final boolean gap;
    final int count;

    Point(LocalDate date, double value, double trend, boolean gap, int count) {
      this.date = date;
      this.value = value;
      this.trend = trend;
      this.gap = gap;
      this.count = count;
    }
  }

  static final class Insight {
    final String title, body, question;
    final LocalDate from, to;

    Insight(String title, String body, String question, LocalDate from, LocalDate to) {
      this.title = title;
      this.body = body;
      this.question = question;
      this.from = from;
      this.to = to;
    }
  }

  static int cadence(JSONObject t) {
    switch (str(t, "schedule")) {
      case "Weekly":
        return 7;
      case "Monthly":
        return 31;
      default:
        return 1;
    }
  }

  static int window(JSONObject t) {
    return Math.max(
        2, Math.min(365, t.optInt("window", cadence(t) == 31 ? 90 : cadence(t) == 7 ? 28 : 7)));
  }

  static String mode(JSONObject t) {
    return Arrays.asList(MODES).contains(str(t, "smoothing")) ? str(t, "smoothing") : MEAN;
  }

  static String num(JSONObject t, double n) {
    int digits = Math.min(5, Math.max(0, t.optInt("precision", 1)));
    return String.format(Locale.US, "%." + digits + "f", n);
  }

  static String date(LocalDate d) {
    return d.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US));
  }

  static List<Point> series(JSONObject t, List<JSONObject> readings, LocalDate from, LocalDate to) {
    // Each day contributes once. Ties are resolved by the last input record.
    TreeMap<LocalDate, JSONObject> last = new TreeMap<>();
    for (JSONObject x : readings) {
      if (!uid(t).equals(str(x, "tid"))
          || !str(t, "unit").equals(str(x, "unit"))
          || !Double.isFinite(x.optDouble("value"))) continue;
      LocalDate d;
      try {
        d = LocalDate.parse(str(x, "d"));
      } catch (Exception e) {
        continue;
      }
      if (d.isAfter(to)) continue;
      JSONObject old = last.get(d);
      if (old == null || old.optLong("at") <= x.optLong("at")) last.put(d, x);
    }
    String mode = mode(t);
    int span = window(t);
    List<Point> result = new ArrayList<>();
    ArrayDeque<Point> buffer = new ArrayDeque<>();
    Point prev = null;
    for (Map.Entry<LocalDate, JSONObject> e : last.entrySet()) {
      LocalDate d = e.getKey();
      double raw = e.getValue().optDouble("value"), trend = raw;
      long elapsed = prev == null ? 0 : DAYS.between(prev.date, d);
      boolean gap = elapsed > cadence(t) * 2;
      if (gap) buffer.clear();
      while (!buffer.isEmpty() && DAYS.between(buffer.peekFirst().date, d) >= span)
        buffer.removeFirst();
      int count = buffer.size() + 1;
      if (EMA.equals(mode) && prev != null && !gap) {
        double alpha = 1 - Math.pow(.5, (double) elapsed / span);
        trend = prev.trend * (1 - alpha) + raw * alpha;
      } else if (MEAN.equals(mode)) {
        trend = raw / count;
        for (Point p : buffer) trend += p.value / count;
      } else if (MEDIAN.equals(mode)) {
        double[] values = new double[count];
        int j = 0;
        for (Point p : buffer) values[j++] = p.value;
        values[j] = raw;
        Arrays.sort(values);
        trend = values[(count - 1) / 2] * .5 + values[count / 2] * .5;
      }
      prev = new Point(d, raw, trend, gap, count);
      buffer.addLast(prev);
      if (!d.isBefore(from)) result.add(prev);
    }
    return result;
  }

  static String movement(JSONObject t, List<Point> points) {
    if (points.size() < 2) return "Add readings on two different dates to see changes.";
    Point a = points.get(0), b = points.get(points.size() - 1);
    String change = num(t, b.value - a.value);
    String text =
        date(a.date)
            + " to "
            + date(b.date)
            + " · "
            + num(t, a.value)
            + " → "
            + num(t, b.value)
            + " "
            + str(t, "unit")
            + " ("
            + (b.value > a.value ? "+" : "")
            + change
            + ").";
    double goal = t.optDouble("target");
    if (Double.isFinite(goal))
      text +=
          " The latest reading is "
              + (b.value == goal
                  ? "at your target."
                  : num(t, Math.abs(goal - b.value))
                      + " "
                      + str(t, "unit")
                      + (b.value > goal ? " above" : " below")
                      + " your target.");
    return text;
  }

  static List<Insight> insights(
      JSONObject m, LocalDate from, LocalDate to, String key, LocalDate today) {
    ArrayList<Insight> out = new ArrayList<>();
    LocalDate first = LocalDate.parse(str(m, "start"));
    if (from.isBefore(first)) from = first;
    if (to.isAfter(today)) to = today;
    if (!str(m, "end").isEmpty() && to.isAfter(LocalDate.parse(str(m, "end"))))
      to = LocalDate.parse(str(m, "end"));
    if (to.isBefore(from)) return out;
    int weekend = 0, weekday = 0, weMet = 0, wdMet = 0, run = 0, best = 0, total = 0, win = 0;
    LocalDate bestEnd = null, bestStart = null, candidate = null;
    LocalDate mid = to.minusDays(Math.min(7, (DAYS.between(from, to) + 1) / 2)).plusDays(1);
    LocalDate earlier = mid.minusDays(DAYS.between(mid, to) + 1);
    int prior = 0, recent = 0, priorMet = 0, recentMet = 0;
    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
      String k = d.toString();
      int hit = outcome(m, k, key);
      if (hit < 0) {
        if (hit == -2
            && cards(m, k, false).stream()
                .anyMatch(
                    q ->
                        !str(q, "role").equals("Optional")
                            && (key.isEmpty()
                                || key.equals(uid(q))
                                || key.equals(str(q, "parent"))
                                || key.equals(":" + str(q, "goal"))))) run = 0;
        continue;
      }
      total++;
      win += hit;
      if (hit == 1 && !(key.isEmpty() && used(m, k) && !rules(m, k).optBoolean("preserve", true))) {
        if (run == 0) candidate = d;
        if (++run >= best) {
          best = run;
          bestStart = candidate;
          bestEnd = d;
        }
      } else run = 0;
      if (d.getDayOfWeek().getValue() >= 6) {
        weekend++;
        weMet += hit;
      } else {
        weekday++;
        wdMet += hit;
      }
      if (!d.isBefore(mid)) {
        recent++;
        recentMet += hit;
      } else if (!d.isBefore(earlier)) {
        prior++;
        priorMet += hit;
      }
    }
    if (total < 3) return out;
    if (prior >= 3 && recent >= 3) {
      double diff = 100.0 * ((double) recentMet / recent - (double) priorMet / prior);
      out.add(
          new Insight(
              Math.abs(diff) < .05
                  ? "Steady across both periods"
                  : String.format(
                      Locale.US,
                      "%.1f percentage points %s",
                      Math.abs(diff),
                      diff > 0 ? "higher" : "lower"),
              date(earlier)
                  + " – "
                  + date(mid.minusDays(1))
                  + ": "
                  + priorMet
                  + "/"
                  + prior
                  + " met. "
                  + date(mid)
                  + " – "
                  + date(to)
                  + ": "
                  + recentMet
                  + "/"
                  + recent
                  + " met.",
              key,
              earlier,
              to));
    }
    if (best >= 3)
      out.add(
          new Insight(
              "Best run · " + best + " successful days",
              date(bestStart)
                  + " – "
                  + date(bestEnd)
                  + ". Scheduled breaks and waived answers are excluded.",
              key,
              bestStart,
              bestEnd));
    if (weekend >= 4 && weekday >= 4) {
      out.add(
          new Insight(
              "Weekdays and weekends",
              "Weekdays: "
                  + wdMet
                  + " of "
                  + weekday
                  + " met ("
                  + percent(wdMet, weekday)
                  + "). Weekends: "
                  + weMet
                  + " of "
                  + weekend
                  + " ("
                  + percent(weMet, weekend)
                  + ").",
              key,
              from,
              to));
    }
    if (key.isEmpty()) {
      String label = "", qid = "";
      int bestHits = 0, den = 0;
      for (JSONObject q : list(m, "qs")) {
        if (str(q, "role").equals("Optional")) continue;
        Stats s = stats(m, from, to, uid(q));
        if (s.total >= 5
            && s.won > 0
            && (den == 0
                || s.won * den > bestHits * s.total
                || s.won * den == bestHits * s.total && s.total > den)) {
          bestHits = s.won;
          den = s.total;
          label = str(q, "label");
          qid = uid(q);
        }
      }
      if (den > 0)
        out.add(
            new Insight(
                "Strongest recorded commitment",
                label
                    + " You met this on "
                    + bestHits
                    + " of "
                    + den
                    + " scored days ("
                    + percent(bestHits, den)
                    + ").",
                qid,
                from,
                to));
    }
    if (out.isEmpty())
      out.add(
          new Insight(
              "Your recorded days",
              win
                  + " of "
                  + total
                  + " scored days met ("
                  + percent(win, total)
                  + "). "
                  + date(from)
                  + " – "
                  + date(to)
                  + ".",
              key,
              from,
              to));
    return out;
  }
}
