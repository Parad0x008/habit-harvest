package app.mission365.daily;

import static app.mission365.daily.Rules.*;

import java.time.*;
import java.util.*;
import org.json.*;

class Schedule {
  static LocalTime time(String v, String fallback) {
    return LocalTime.parse(v.isEmpty() ? fallback : v);
  }

  static Map.Entry<LocalDateTime, Set<String>> next(JSONObject o, LocalDateTime now, long snooze) {
    if (!yes(o, "notify")
        && !yes(o, "review")
        && !yes(o, "opening")
        && !yes(o, "backup")
        && list(o, "trackers").isEmpty()) return null;
    LocalDate today = now.toLocalDate(),
        start = LocalDate.parse(str(o, "start")),
        end = str(o, "end").isEmpty() ? today.plusYears(1) : LocalDate.parse(str(o, "end"));
    LocalDateTime snoozed =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(snooze), ZoneId.systemDefault());
    String done = arr(o, "done").toString(), periods = arr(o, "periods").toString();
    List<JSONObject> qs = list(o, "qs");
    for (LocalDate date = today.isBefore(start) ? start : today;
        !date.isAfter(end) && !date.isAfter(today.plusYears(10));
        date = date.plusDays(1)) {
      LocalDate d = date;
      TreeMap<LocalDateTime, Set<String>> times = new TreeMap<>();
      java.util.function.BiConsumer<LocalTime, String> add =
          (t, label) -> {
            if (yes(o, "quiet")) {
              LocalTime a = time(str(o, "quietStart"), "21:00"),
                  b = time(str(o, "quietEnd"), "07:00");
              if (a.isAfter(b) && !t.isBefore(a)) return;
              if (t.isBefore(b) && (a.isAfter(b) || !t.isBefore(a))) t = b;
            }
            LocalDateTime when = d.atTime(t);
            if (when.isAfter(now))
              times.computeIfAbsent(when, k -> new LinkedHashSet<>()).add(label);
          };
      if (yes(o, "notify")
          && !done.contains(d.toString())
          && str(o, "days").contains("" + (d.getDayOfWeek().getValue() % 7))
          && qs.stream().anyMatch(q -> due(q, d, start))) {
        LocalTime t = time(str(o, "time"), "21:00");
        if (snoozed.isAfter(now) && snoozed.toLocalDate().equals(d))
          add.accept(snoozed.toLocalTime(), "daily");
        else {
          add.accept(t, "daily");
          if (yes(o, "follow") && t.getHour() != 23) add.accept(t.plusHours(1), "daily");
        }
      }
      if (yes(o, "review") && d.getDayOfMonth() == d.lengthOfMonth())
        add.accept(LocalTime.of(19, 0), "review");
      if (yes(o, "backup") && d.getDayOfMonth() == 1) add.accept(LocalTime.of(18, 0), "backup");
      if (yes(o, "opening") && periods.contains(d.toString()))
        add.accept(LocalTime.of(9, 0), "pass");
      for (JSONObject t : list(o, "trackers"))
        if (due(t, d, start)) add.accept(LocalTime.parse(str(t, "time")), "tracker");
      if (!times.isEmpty()) return times.firstEntry();
    }
    return null;
  }
}
