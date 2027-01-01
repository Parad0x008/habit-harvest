package app.mission365.daily;

import static app.mission365.daily.Rules.*;

import java.time.*;
import java.util.*;
import org.json.*;

public class Checks {
  static int n;

  static void test(boolean b, String text) {
    if (!b) throw new AssertionError(text);
    System.out.println(++n + " " + text);
  }

  public static void main(String[] args) throws Exception {
    LocalDate monday = LocalDate.of(2026, 12, 28);
    for (int offset = 0; offset < 7; offset++)
      test(homeMonday(monday.plusDays(offset)).equals(monday), "Home week day " + (offset + 1));
    test(
        homeMonday(LocalDate.of(2027, 1, 4)).equals(monday.plusWeeks(1)), "Sunday to Monday reset");
    test(
        homeMonday(LocalDate.of(2028, 2, 29)).plusDays(6).equals(LocalDate.of(2028, 3, 5)),
        "Leap week");
    LocalDate day = LocalDate.of(2027, 1, 1);
    JSONObject m = create("Discipline 2027", day);
    validate(m);
    test(
        !active(m, "2026-12-31") && active(m, "2027-12-31") && !active(m, "2028-01-01"),
        "boundaries");
    for (String d : new String[] {"2027-01-17", "2027-03-31", "2027-04-01", "2027-07-01"}) {
      test(
          activate(m, d) && !activate(m, d) && cards(m, d, false).size() == 4,
          "activate once " + d);
    }
    test(
        source(m, "2027-06-30") == null && source(m, "2027-12-31") == null,
        "no carry or borrowing");
    String d = "2027-01-17";
    JSONObject a = obj();
    test(evaluate(m, d, a) == -2, "required pending");
    for (JSONObject q : cards(m, d, false)) put(a, uid(q), "Yes");
    test(evaluate(m, d, a) == 1, "free day valid");
    put(a, uid(list(m, "qs").get(0)), "No");
    put(m, "mode", "Weighted");
    test(evaluate(m, d, a) == 0, "mandatory overrides weight");
    put(m, "mode", "Tracking only");
    test(evaluate(m, d, a) == -1, "unscored");
    JSONObject group = obj("id", id(), "passName", "Rest");
    arr(group, "periods").put(period(day, day.plusDays(30), 1));
    arr(m, "pools").put(group);
    JSONObject q = list(m, "qs").get(3);
    put(q, "pool", uid(group));
    test(
        cards(m, d, false).size() == 5 && activate(group, d) && cards(m, d, false).size() == 4,
        "independent allowance groups");
    put(m, "carry", true);
    test(source(m, "2027-03-17") != null, "one period carry");
    JSONObject shared = template(m);
    test(
        !shared.has("uses") && !shared.has("moments") && !list(shared, "pools").get(0).has("uses"),
        "template privacy");
    put(q, "schedule", "Monthly");
    put(q, "day", 31);
    test(due(q, LocalDate.of(2028, 2, 29), day), "leap day");
    JSONObject conf =
        obj(
            "start",
            day.toString(),
            "end",
            "2027-12-31",
            "notify",
            true,
            "time",
            "21:00",
            "days",
            "0123456");
    arr(conf, "qs").put(obj());
    LocalDateTime now = day.atTime(12, 0);
    test(Schedule.next(conf, now, 0).getKey().equals(day.atTime(21, 0)), "daily local reminder");
    put(conf, "quiet", true);
    put(conf, "quietStart", "20:00");
    put(conf, "quietEnd", "22:00");
    test(Schedule.next(conf, now, 0).getKey().equals(day.atTime(22, 0)), "quiet deferral");
    arr(conf, "trackers").put(obj("time", "21:30"));
    test(Schedule.next(conf, now, 0).getValue().size() == 2, "group collision");
    arr(conf, "done").put(day.toString());
    test(!Schedule.next(conf, now, 0).getValue().contains("daily"), "early completion");
    put(conf, "quietEnd", "07:00");
    test(Schedule.next(conf, now, 0) == null, "overnight suppression");
    JSONObject z = create("Study", LocalDate.of(2020, 1, 1));
    put(z, "end", "2020-12-31");
    for (int i = 0; i < 96; i++)
      put(sub(z, "days"), LocalDate.of(2020, 1, 1).plusDays(i).toString(), obj("ok", i < 91));
    Stats st = stats(z, LocalDate.of(2020, 1, 1), LocalDate.of(2020, 4, 9), "");
    test(st.rate().equals("94.8%") && st.due == 100 && st.logged == 96, "coverage");
    LocalDate s0 = LocalDate.of(2020, 1, 1);
    JSONObject t = tracker("Reading", "pages", "Daily");
    put(t, "window", 3);
    List<JSONObject> r = new ArrayList<>();
    int[] vals = {10, 20, 100, 30, 50};
    for (int i = 0; i < vals.length; i++)
      r.add(
          obj(
              "d",
              s0.plusDays(i).toString(),
              "tid",
              uid(t),
              "value",
              vals[i],
              "at",
              21,
              "unit",
              "pages"));
    r.add(obj("d", s0.toString(), "tid", uid(t), "value", 1000, "at", 1, "unit", "pages"));
    r.add(obj("d", s0.toString(), "tid", uid(t), "value", 500, "at", 31, "unit", "km"));
    String unchanged = r.toString();
    List<Patterns.Point> pts = Patterns.series(t, r, s0, s0.plusDays(5));
    test(pts.size() == 5 && pts.get(0).value == 10, "latest per date and matching units");
    test(
        Math.abs(pts.get(2).trend - 130.0 / 3) < .00001 && pts.get(3).trend == 50,
        "rolling average");
    test(
        Patterns.series(t, r, s0.plusDays(3), s0.plusDays(3)).get(0).trend == 50,
        "switching ranges preserves prior data");
    put(t, "smoothing", Patterns.MEDIAN);
    test(Patterns.series(t, r, s0, s0.plusDays(3)).get(2).trend == 20, "median resists spike");
    put(t, "smoothing", Patterns.EMA);
    put(t, "window", 2);
    test(
        Math.abs(Patterns.series(t, r, s0, s0.plusDays(1)).get(1).trend - (20 - 10 * Math.sqrt(.5)))
            < 1e-6,
        "time-weighted exponential");
    test(r.toString().equals(unchanged), "original data preserved");
    r.add(
        obj("d", s0.plusDays(18).toString(), "tid", uid(t), "value", 42, "at", 1, "unit", "pages"));
    pts = Patterns.series(t, r, s0, s0.plusDays(18));
    test(pts.size() == 6 && pts.get(5).gap && pts.get(5).trend == 42, "no gap interpolation");
    test(Patterns.series(t, r, s0.minusDays(5), s0.minusDays(1)).isEmpty(), "empty range");
    put(t, "smoothing", Patterns.RAW);
    test(Patterns.series(t, r, s0, s0.plusDays(4)).get(4).trend == 50, "raw mode");
    JSONObject sample = create("Study", s0);
    String qkey = uid(list(sample, "qs").get(0));
    for (int i = 0; i < 14; i++)
      put(sub(sample, "days"), s0.plusDays(i).toString(), obj("ok", i >= 7, "a", obj(qkey, "Yes")));
    List<Patterns.Insight> facts =
        Patterns.insights(sample, s0, s0.plusDays(13), "", s0.plusDays(13));
    test(
        facts.stream().anyMatch(x -> x.title.equals("100.0 percentage points higher")),
        "prior week comparison");
    test(facts.stream().anyMatch(x -> x.title.contains("Weekdays")), "day type groups");
    test(facts.stream().anyMatch(x -> x.question.equals(qkey)), "strongest question");
    test(
        Patterns.insights(sample, s0, s0.plusDays(1), "", s0.plusDays(13)).isEmpty(),
        "little data suppression");
    test(
        Patterns.insights(sample, s0, s0.plusDays(13), qkey, s0.plusDays(13)).stream()
            .anyMatch(x -> x.title.contains("14 successful")),
        "question filter");
    sub(sample, "days").remove(s0.plusDays(11).toString());
    test(
        Patterns.insights(sample, s0, s0.plusDays(13), "", s0.plusDays(13)).stream()
            .anyMatch(x -> x.title.contains("4 successful")),
        "missing date breaks run");
    JSONObject multi = obj("type", "Choice", "multi", true, "condition", "Red, Green");
    test(pass(multi, "Red, Green") == 1 && pass(multi, "Red, Blue") == 0, "multi-select criteria");
    String sealed = Vault.encrypt(z.toString(), "mission sample");
    test(
        Vault.decrypt(parse(sealed), "mission sample").equals(z.toString()),
        "encrypted round trip");
    try {
      Vault.decrypt(parse(sealed), "bad");
      throw new AssertionError();
    } catch (javax.crypto.AEADBadTagException expected) {
      test(true, "wrong password rejected");
    }
    try {
      validate(obj());
      throw new AssertionError();
    } catch (IllegalArgumentException expected) {
      test(true, "corrupt backup rejected");
    }
  }
}
