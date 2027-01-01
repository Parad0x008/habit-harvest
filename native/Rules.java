package app.mission365.daily;

import static java.time.temporal.ChronoUnit.DAYS;

import java.time.*;
import java.time.temporal.*;
import java.util.*;
import java.util.function.*;
import org.json.*;

class Rules {
  static String id() {
    return UUID.randomUUID().toString();
  }

  static JSONObject put(JSONObject o, String k, Object v) {
    try {
      o.put(k, v);
      return o;
    } catch (Exception e) {
      throw new IllegalArgumentException(e);
    }
  }

  static JSONObject obj(Object... a) {
    JSONObject o = new JSONObject();
    for (int i = 0; i < a.length; i += 2) put(o, a[i].toString(), a[i + 1]);
    return o;
  }

  static JSONObject parse(String text) {
    try {
      return new JSONObject(text);
    } catch (Exception e) {
      throw new IllegalArgumentException("Unreadable record", e);
    }
  }

  static JSONObject copy(JSONObject o) {
    return parse(o.toString());
  }

  static JSONObject sub(JSONObject o, String k) {
    JSONObject v = o.optJSONObject(k);
    if (v == null) {
      v = obj();
      put(o, k, v);
    }
    return v;
  }

  static JSONArray arr(JSONObject o, String k) {
    JSONArray a = o.optJSONArray(k);
    if (a == null) {
      a = new JSONArray();
      put(o, k, a);
    }
    return a;
  }

  static ArrayList<String> keys(JSONObject o) {
    ArrayList<String> a = new ArrayList<>();
    o.keys().forEachRemaining(k -> a.add(k.toString()));
    Collections.sort(a);
    return a;
  }

  static List<JSONObject> list(JSONObject o, String k) {
    List<JSONObject> a = new ArrayList<>();
    JSONArray j = o.optJSONArray(k);
    if (j != null)
      for (int i = 0; i < j.length(); i++)
        if (j.optJSONObject(i) != null) a.add(j.optJSONObject(i));
    return a;
  }

  static String str(JSONObject o, String k) {
    return o == null || o.isNull(k) ? "" : o.optString(k, "");
  }

  static String uid(JSONObject o) {
    return str(o, "id");
  }

  static boolean yes(JSONObject o, String k) {
    return o != null && o.optBoolean(k);
  }

  static void remove(JSONArray a, int i) {
    a.remove(i);
  }

  static JSONObject find(JSONObject o, String k, String id) {
    for (JSONObject q : list(o, k)) if (uid(q).equals(id)) return q;
    return null;
  }

  static JSONObject subset(JSONObject o, String names) {
    JSONObject x = obj();
    for (String k : names.split(" ")) if (o.has(k)) put(x, k, o.opt(k));
    return x;
  }

  static JSONObject question(String goal, String label, String icon, String exception) {
    return obj(
        "id",
        id(),
        "goal",
        goal,
        "label",
        label,
        "icon",
        icon,
        "exception",
        exception,
        "alternate",
        "Did I eat responsibly?",
        "type",
        "Yes / No",
        "condition",
        "Yes",
        "role",
        "Required",
        "weight",
        1,
        "schedule",
        "Daily",
        "week",
        "12345",
        "day",
        1,
        "interval",
        2,
        "target",
        1,
        "max",
        5,
        "choices",
        "Good, Okay, Poor",
        "notes",
        true,
        "streak",
        true);
  }

  static JSONObject tracker(String name, String unit, String schedule) {
    return obj(
        "id",
        id(),
        "name",
        name,
        "unit",
        unit,
        "schedule",
        schedule,
        "direction",
        "Decrease",
        "precision",
        1);
  }

  static JSONObject period(LocalDate start, LocalDate end, int quota) {
    return obj("id", id(), "start", start.toString(), "end", end.toString(), "quota", quota);
  }

  static JSONObject create(String type, LocalDate today) {
    boolean preset = type.equals("Discipline 2027"), trial = type.equals("Practice week");
    LocalDate d = preset ? LocalDate.of(2027, 1, 1) : today;
    JSONObject m =
        obj(
            "id",
            id(),
            "name",
            type,
            "start",
            d.toString(),
            "end",
            d.plusDays(preset ? 364 : trial ? 6 : 29).toString(),
            "practice",
            trial,
            "mode",
            "Strict",
            "threshold",
            1,
            "preserve",
            true,
            "passName",
            "Free day",
            "icon",
            "flag");
    JSONObject p = sub(m, "prefs");
    put(p, "time", "21:00");
    put(p, "notify", preset);
    put(p, "days", "0123456");
    put(p, "delay", 700);
    put(p, "theme", "Midnight");
    put(p, "haptic", true);
    put(p, "week", 1);
    put(p, "snooze", 15);
    put(p, "milestones", "1,7,14,30,50,100,180,250,365");
    JSONArray a = arr(m, "qs");
    if (preset || trial) {
      a.put(
          put(
              question("Sobriety", "Did I avoid alcohol?", "shield", "Always required"),
              "role",
              "Mandatory"));
      for (String label :
          new String[] {"Did I remain calm?", "Did I avoid unnecessary angry reactions?"})
        a.put(put(question("Composure", label, "leaf", "Always required"), "role", "Mandatory"));
      a.put(question("Nutrition", "Did I avoid outside food?", "food", "Waive"));
      a.put(question("Nutrition", "Did I avoid fast food?", "apple", "Waive"));
      a.put(question("Nutrition", "Did I eat within limits?", "scale", "Replace"));
      arr(m, "trackers")
          .put(tracker("Weight", "kg", "Weekly"))
          .put(tracker("Waist", "cm", "Monthly"));
      if (trial) arr(m, "periods").put(period(d, d.plusDays(6), 1));
      else
        for (int[] span : new int[][] {{0, 1}, {1, 2}, {2, 3}, {3, 6}, {6, 12}})
          arr(m, "periods")
              .put(period(d.plusMonths(span[0]), d.plusMonths(span[1]).minusDays(1), 1));
    } else if (type.equals("Study")) {
      a.put(question("Focus", "Did I study today?", "book", "Always required"));
      JSONObject q = question("Reading", "Pages read", "book", "Always required");
      put(q, "type", "Number");
      put(q, "condition", "At least");
      a.put(put(q, "target", 10));
    } else if (type.equals("Tracking")) {
      put(m, "mode", "Tracking only");
      arr(m, "trackers").put(tracker("Reading", "pages", "Daily"));
    }
    return m;
  }

  static JSONObject snapshot(JSONObject m, String from) {
    return put(copy(subset(m, "qs mode threshold preserve")), "from", from);
  }

  static JSONObject rules(JSONObject m, String d) {
    JSONObject r = sub(m, "days").optJSONObject(d);
    if (r != null && r.optJSONObject("rules") != null) return r.optJSONObject("rules");
    JSONObject v = m;
    for (JSONObject x : list(m, "versions")) if (str(x, "from").compareTo(d) <= 0) v = x;
    return v;
  }

  static LocalDate homeMonday(LocalDate day) {
    return day.minusDays(day.getDayOfWeek().getValue() - 1L);
  }

  static boolean active(JSONObject m, String d) {
    return d.compareTo(str(m, "start")) >= 0
        && (str(m, "end").isEmpty() || d.compareTo(str(m, "end")) <= 0);
  }

  static boolean due(JSONObject q, LocalDate d, LocalDate start) {
    int w = d.getDayOfWeek().getValue() % 7;
    switch (str(q, "schedule")) {
      case "Weekdays":
        return w > 0 && w < 6;
      case "Weekends":
        return w == 0 || w == 6;
      case "Weekly":
        return w == q.optInt("day", start.getDayOfWeek().getValue() % 7);
      case "Monthly":
        return d.getDayOfMonth()
            == Math.min(d.lengthOfMonth(), q.optInt("day", start.getDayOfMonth()));
      case "Selected days":
        return str(q, "week").contains("" + w);
      case "Every N days":
        return DAYS.between(start, d) % Math.max(1, q.optInt("interval")) == 0;
      case "Specific dates":
        return str(q, "dates").contains(d.toString());
      default:
        return true;
    }
  }

  static List<JSONObject> pools(JSONObject m) {
    List<JSONObject> a = list(m, "pools");
    a.add(0, m);
    return a;
  }

  static String poolId(JSONObject m, JSONObject p) {
    return p == m ? "" : uid(p);
  }

  static boolean used(JSONObject m, String d) {
    for (JSONObject p : pools(m)) if (sub(p, "uses").has(d)) return true;
    return false;
  }

  static int left(JSONObject p, JSONObject x) {
    int n = x.optInt("quota");
    JSONObject u = sub(p, "uses");
    for (String k : keys(u)) if (uid(x).equals(str(u, k))) n--;
    return n;
  }

  static JSONObject source(JSONObject p, String d) {
    List<JSONObject> ps = list(p, "periods");
    for (int i = 0; i < ps.size(); i++) {
      JSONObject x = ps.get(i);
      if (!active(x, d)) continue;
      if (i > 0 && yes(p, "carry")) {
        JSONObject prev = ps.get(i - 1);
        if (LocalDate.parse(str(prev, "end")).plusDays(1).toString().equals(str(x, "start"))
            && left(p, prev) > 0) return prev;
      }
      if (left(p, x) > 0) return x;
      if (i + 1 < ps.size() && yes(p, "borrow") && left(p, ps.get(i + 1)) > 0) return ps.get(i + 1);
    }
    return null;
  }

  static boolean activate(JSONObject p, String d) {
    JSONObject x = source(p, d);
    if (x == null || sub(p, "uses").has(d)) return false;
    put(sub(p, "uses"), d, uid(x));
    return true;
  }

  static List<JSONObject> cards(JSONObject m, String date, boolean all) {
    List<JSONObject> out = new ArrayList<>();
    if (!active(m, date)) return out;
    LocalDate d = LocalDate.parse(date), start = LocalDate.parse(str(m, "start"));
    for (JSONObject q : list(rules(m, date), "qs")) {
      if (!due(q, d, start)) continue;
      JSONObject pool = str(q, "pool").isEmpty() ? m : find(m, "pools", str(q, "pool"));
      if (pool != null && sub(pool, "uses").has(date)) {
        switch (str(q, "exception")) {
          case "Waive":
            if (!all) continue;
            q = put(copy(q), "waived", true);
            break;
          case "Track only":
            q = put(copy(q), "role", "Optional");
            break;
          case "Change target":
            q = put(copy(q), "target", q.optDouble("freeTarget", 0));
            break;
          case "Replace":
            q = copy(q);
            put(q, "parent", uid(q));
            put(q, "id", uid(q) + "-alt");
            put(q, "label", str(q, "alternate"));
            put(q, "condition", "Yes");
            put(q, "type", "Yes / No");
            break;
        }
      }
      out.add(q);
    }
    return out;
  }

  static int pass(JSONObject q, String v) {
    if (v.trim().isEmpty() || str(q, "role").equals("Optional") || yes(q, "waived")) return -1;
    String op = str(q, "condition");
    switch (str(q, "type")) {
      case "Yes / No":
        return v.equals(op) ? 1 : 0;
      case "Choice":
        List<String> accepted = Arrays.asList(op.split("\\s*,\\s*"));
        return yes(q, "multi")
            ? (accepted.containsAll(Arrays.asList(v.split("\\s*,\\s*"))) ? 1 : 0)
            : (accepted.contains(v) ? 1 : 0);
      case "Text":
        return 1;
      default:
        try {
          double x = Double.parseDouble(v), t = q.optDouble("target", 0);
          return (op.equals("At most")
                  ? x <= t
                  : op.equals("Equal")
                      ? x == t
                      : op.equals("Range") ? x >= t && x <= q.optDouble("max", 5) : x >= t)
              ? 1
              : 0;
        } catch (Exception e) {
          return 0;
        }
    }
  }

  static int evaluate(JSONObject m, String d, JSONObject a) {
    JSONObject v = rules(m, d);
    int total = 0, met = 0;
    double w = 0, h = 0;
    boolean miss = false;
    for (JSONObject q : cards(m, d, false)) {
      if (str(q, "role").equals("Optional")) continue;
      int p = pass(q, str(a, uid(q)));
      if (p < 0) return -2;
      total++;
      met += p;
      w += q.optDouble("weight", 1);
      h += p * q.optDouble("weight", 1);
      if (p == 0 && str(q, "role").equals("Mandatory")) miss = true;
    }
    double target = v.optDouble("threshold", 1);
    String mode = str(v, "mode");
    if (total == 0 || mode.equals("Tracking only")) return -1;
    if (miss) return 0;
    return (mode.equals("Minimum count")
            ? met >= Math.min(total, target)
            : mode.equals("Percentage")
                ? met * 100 >= target * total
                : mode.equals("Weighted") ? h * 100 >= w * target : total == met)
        ? 1
        : 0;
  }

  static int outcome(JSONObject m, String d, String filter) {
    JSONObject day = sub(m, "days").optJSONObject(d);
    if (day == null) return -2;
    if (filter.isEmpty()) return day.isNull("ok") ? -1 : yes(day, "ok") ? 1 : 0;
    int result = -1;
    for (JSONObject q : cards(m, d, false))
      if (filter.equals(uid(q))
          || filter.equals(str(q, "parent"))
          || filter.equals(":" + str(q, "goal"))) {
        int hit = pass(q, str(sub(day, "a"), uid(q)));
        if (hit == 0) return 0;
        if (hit == 1) result = 1;
      }
    return result;
  }

  static class Stats {
    int won, total, due, logged, run, best, logs, free;

    String rate() {
      return percent(won, total);
    }
  }

  static String percent(int n, int k) {
    return k == 0 ? "—" : String.format(Locale.US, "%.1f%%", 100.0 * n / k).replace(".0%", "%");
  }

  static Stats stats(JSONObject m, LocalDate from, LocalDate to, String filter) {
    Stats s = new Stats();
    LocalDate today = LocalDate.now();
    for (LocalDate day = from; !day.isAfter(to) && !day.isAfter(today); day = day.plusDays(1)) {
      String d = day.toString();
      if (!active(m, d)) continue;
      int x = outcome(m, d, filter);
      if (used(m, d)) s.free++;
      if (x == -2) {
        if (day.equals(today)
            || cards(m, d, false).stream()
                .noneMatch(
                    q ->
                        filter.isEmpty()
                            || filter.equals(uid(q))
                            || filter.equals(str(q, "parent"))
                            || filter.equals(":" + str(q, "goal")))) continue;
        s.due++;
        s.run = 0;
        s.logs = 0;
        continue;
      }
      if (x == -1 && !filter.isEmpty()) continue;
      s.logged++;
      s.due++;
      s.logs++;
      if (x < 0) continue;
      s.total++;
      if (x == 1) {
        s.won++;
        s.run++;
        if (filter.isEmpty() && used(m, d) && !rules(m, d).optBoolean("preserve", true)) s.run = 0;
        s.best = Math.max(s.run, s.best);
      } else s.run = 0;
    }
    return s;
  }

  static JSONObject template(JSONObject m) {
    JSONObject x =
        copy(
            subset(
                m,
                "name icon color start end qs mode threshold preserve passName carry borrow periods"
                    + " trackers pools"));
    for (JSONObject p : pools(x)) p.remove("uses");
    for (JSONObject t : list(x, "trackers")) {
      t.remove("baseline");
      t.remove("date");
    }
    return x;
  }

  static void require(boolean b, String message) {
    if (!b) throw new IllegalArgumentException(message);
  }

  static void validate(JSONObject m) {
    require(m != null && !str(m, "name").trim().isEmpty(), "Give your mission a name");
    LocalDate start = LocalDate.parse(str(m, "start"));
    if (!str(m, "end").isEmpty())
      require(!start.isAfter(LocalDate.parse(str(m, "end"))), "End date precedes start");
    require(
        !list(m, "qs").isEmpty() || !list(m, "trackers").isEmpty(), "Add a question or tracker");
    HashSet<String> ids = new HashSet<>();
    for (JSONObject q : list(m, "qs")) {
      require(
          ids.add(uid(q))
              && !uid(q).isEmpty()
              && !str(q, "label").trim().isEmpty()
              && !str(q, "goal").trim().isEmpty(),
          "Check question and goal names");
      require(
          q.optDouble("weight", 1) > 0 && q.optInt("interval", 1) > 0,
          "Use positive weights and intervals");
      require(
          !str(q, "exception").equals("Replace") || !str(q, "alternate").isEmpty(),
          "Add a replacement question");
      require(
          !str(q, "schedule").equals("Selected days") || !str(q, "week").isEmpty(),
          "Choose weekdays");
      require(
          !str(q, "condition").equals("Range") || q.optDouble("max") >= q.optDouble("target"),
          "Check target range");
      require(
          str(q, "pool").isEmpty() || find(m, "pools", str(q, "pool")) != null,
          "Choose an existing allowance group");
    }
    if (Arrays.asList("Minimum count", "Percentage", "Weighted").contains(str(m, "mode")))
      require(
          m.optDouble("threshold") > 0
              && m.optDouble("threshold")
                  <= (str(m, "mode").equals("Minimum count") ? ids.size() : 100),
          "Check the success threshold");
    for (JSONObject t : list(m, "trackers"))
      require(!str(t, "name").trim().isEmpty(), "Enter a tracker name");
    for (JSONObject p : pools(m)) {
      String end = "";
      Set<String> windows = new HashSet<>();
      for (JSONObject x : list(p, "periods")) {
        String a = str(x, "start"), b = str(x, "end");
        require(
            windows.add(uid(x))
                && a.compareTo(end) > 0
                && active(m, a)
                && active(m, b)
                && x.optInt("quota") > 0
                && x.optInt("quota") <= DAYS.between(LocalDate.parse(a), LocalDate.parse(b)) + 1
                && left(p, x) >= 0,
            "Check overlapping periods, dates or allowance counts");
        end = b;
      }
      for (String d : keys(sub(p, "uses")))
        require(
            windows.contains(str(sub(p, "uses"), d)) && active(m, d), "Preserve used allowances");
    }
    for (String d : keys(sub(m, "days")))
      require(active(m, d) && sub(m, "days").optJSONObject(d) != null, "Check recorded dates");
  }
}

