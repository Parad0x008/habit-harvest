package app.mission365.daily;

import static app.mission365.daily.Rules.*;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;

public class DeviceTests extends Instrumentation {
  Main a;
  Throwable failure;
  int cases;
  StringBuilder log = new StringBuilder();

  public void onCreate(Bundle b) {
    super.onCreate(b);
    start();
  }

  void run(String name, Runnable r) {
    if (failure != null) return;
    runOnMainSync(
        () -> {
          try {
            r.run();
            cases++;
            android.util.Log.i("HHTests", name);
            log.append(name + " ");
          } catch (Throwable e) {
            failure = e;
          }
        });
    waitForIdleSync();
  }

  void controls(View v, ArrayList<Integer> positions) {
    if (v instanceof Switch) {
      int[] xy = new int[2];
      v.getLocationOnScreen(xy);
      positions.add(xy[0] + v.getWidth());
    }
    if (v instanceof ViewGroup) {
      ViewGroup g = (ViewGroup) v;
      for (int i = 0; i < g.getChildCount(); i++) controls(g.getChildAt(i), positions);
    }
  }

  void aligned() {
    ArrayList<Integer> cols = new ArrayList<>();
    controls(a.body, cols);
    require(cols.size() >= 2 && new HashSet<>(cols).size() == 1, "misaligned " + cols);
  }

  EditText pinField(View v) {
    if (v instanceof EditText) return (EditText) v;
    if (v instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
        EditText e = pinField(((ViewGroup) v).getChildAt(i));
        if (e != null) return e;
      }
    return null;
  }

  void verifyMonth(LocalDate first, int start) {
    int count = 0, weeks = 0, prev = 0;
    for (int i = 0; i < a.body.getChildCount(); i++) {
      View view = a.body.getChildAt(i);
      if (!"week".equals(view.getTag())) continue;
      LinearLayout r = (LinearLayout) view;
      require(
          r.getHeight() > 0 && r.getHeight() <= a.dp(54) && r.getChildCount() == 7,
          "oversized week " + first + " h=" + r.getHeight());
      require(weeks == 0 || r.getTop() - prev <= a.dp(10), "week gap");
      prev = r.getBottom();
      for (int j = 0; j < 7; j++) {
        View cell = r.getChildAt(j);
        if (cell instanceof Space) continue;
        LocalDate day = first.plusDays(count++);
        require(
            cell.getContentDescription().toString().startsWith(day.toString())
                && day.getDayOfWeek().getValue() % 7 == (j + start) % 7,
            "wrong day " + day);
        require(
            cell.getWidth() > 0
                && cell.getRight() <= r.getWidth()
                && ((TextView) cell)
                    .getText()
                    .toString()
                    .split("\\n")[0]
                    .equals("" + day.getDayOfMonth()),
            "invalid date cell " + day);
        require(cell.isEnabled() && cell.isClickable() && cell.getAlpha() == 1f, "inactive " + day);
      }
      weeks++;
    }
    require(count == first.lengthOfMonth() && weeks <= 6, "incomplete " + first);
    if (a.getResources().getConfiguration().screenHeightDp >= 700
        && a.getResources().getConfiguration().fontScale <= 1.1f)
      require(
          prev <= a.scroll.getHeight(),
          "month below fold " + first + " " + prev + "/" + a.scroll.getHeight());
  }

  void touch(View v, int delta) {
    SystemClock.sleep(700);
    waitForIdleSync();
    int[] xy = new int[2];
    runOnMainSync(
        () -> {
          View live = v instanceof GridView ? ((GridView) v).getChildAt(0) : v;
          live.getLocationOnScreen(xy);
          xy[0] += live.getWidth() / 2;
          xy[1] += live.getHeight() / 2;
        });
    log.append("XY=" + xy[0] + "," + xy[1] + " " + v.getWidth() + "by" + v.getHeight() + " ");
    long time = SystemClock.uptimeMillis();
    for (int i = 0; i <= 6; i++) {
      MotionEvent ev =
          MotionEvent.obtain(
              time,
              SystemClock.uptimeMillis(),
              i == 0 ? 0 : i == 6 ? 1 : 2,
              xy[0],
              xy[1] + delta * Math.min(i, 5) / 5,
              0);
      ev.setSource(InputDevice.SOURCE_TOUCHSCREEN);
      sendPointerSync(ev);
      ev.recycle();
      SystemClock.sleep(20);
    }
    SystemClock.sleep(320);
    waitForIdleSync();
  }

  public void onStart() {
    Bundle result = new Bundle();
    try {
      a =
          (Main)
              startActivitySync(
                  new Intent(getTargetContext(), Main.class)
                      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      String d = sub(a.m, "days").keys().next();
      LocalDate now = LocalDate.now();
      require(a.m != null && yes(a.m, "practice"), "Requires disposable practice mission");
      JSONObject original = copy(a.root);
      run(
          "encrypted",
          () -> {
            try {
              require(
                  a.read(1).startsWith("M2.") && a.unpack(a.read(1)).has("m"), "cipher roundtrip");
            } catch (Exception e) {
              throw new IllegalStateException(e);
            }
          });
      run(
          "daily",
          () -> {
            require(
                sub(a.m, "days").has(d) && !list(a.m, "moments").isEmpty(), "sample day missing");
            a.day(d);
          });
      run("home-card", () -> a.go("Today"));
      run(
          "monday-sunday",
          () -> {
            LinearLayout strip = a.body.findViewWithTag("home-week");
            require(strip.getChildCount() == 7, "week size");
            LocalDate first = now.with(DayOfWeek.MONDAY);
            for (int i = 0; i < 7; i++) {
              TextView cell = (TextView) strip.getChildAt(i);
              LocalDate expected = first.plusDays(i);
              require(
                  expected.toString().equals(cell.getTag())
                      && cell.isSelected() == expected.equals(now),
                  "week date " + expected);
              require(
                  cell.getText()
                          .toString()
                          .equals(
                              expected.format(
                                  java.time.format.DateTimeFormatter.ofPattern("EEEEE")))
                      && cell.getWidth() > 0,
                  "weekday " + i);
            }
          });
      run("month", () -> a.go("Calendar"));
      run(
          "full-mission",
          () -> {
            a.m = copy(a.m);
            a.p = copy(a.p);
            put(a.m, "start", "2027-01-01");
            put(a.m, "end", "2028-02-29");
          });
      for (int start : new int[] {0, 1})
        for (int month = 1; month <= 13; month++) {
          LocalDate first = month == 13 ? LocalDate.of(2028, 2, 1) : LocalDate.of(2027, month, 1);
          run(
              "month" + month,
              () -> {
                put(a.p, "week", start);
                put(a.p, "theme", start == 1 ? "Midnight" : "Daylight");
                a.calendar(first, "Month");
              });
          run("grid", () -> verifyMonth(first, start));
        }
      run("restore-week", a::bind);
      run("year", () -> a.calendar(now, "Year"));
      run("timeline", () -> a.calendar(now, "Timeline"));
      run("moments", () -> a.go("Moments"));
      run("insights", () -> a.go("Insights"));
      run("reviews", () -> a.report(now, "Month"));
      run("quarter", () -> a.report(now, "Quarter"));
      run("mission", () -> a.report(now, "Mission"));
      for (int i = 0; i < 6; i++) {
        int stage = i;
        run("recap" + stage, () -> a.recap(stage));
      }
      run(
          "widget-size",
          () -> {
            put(sub(a.p, "sizes"), "Trackers", "Expanded");
            a.go("Today");
          });
      run("passes", () -> a.drawPasses(d));
      run("reading", () -> a.drawTrend(list(a.m, "trackers").get(0), 0));
      JSONObject disposable = copy(a.m);
      run(
          "offline",
          () ->
              require(
                  android.provider.Settings.Global.getInt(
                          a.getContentResolver(), "airplane_mode_on", 0)
                      == 1,
                  "Airplane mode required"));
      run(
          "sample",
          () -> {
            put(a.m, "start", now.minusDays(90).toString());
            JSONObject tr = list(a.m, "trackers").get(0);
            put(tr, "target", 72.5);
            for (int i = 0; i < 45; i++) {
              String date = now.minusDays(44 - i).toString();
              put(
                  sub(a.m, "days"),
                  date,
                  obj("ok", i % 4 != 2, "a", obj(uid(list(a.m, "qs").get(0)), "Yes")));
              arr(a.m, "readings")
                  .put(
                      obj(
                          "d",
                          date,
                          "at",
                          i,
                          "tid",
                          uid(tr),
                          "unit",
                          str(tr, "unit"),
                          "value",
                          80.0 - i * .15 + Math.sin(i)));
            }
          });
      for (String style : Patterns.MODES) {
        run(
            style,
            () -> {
              JSONObject tr = list(a.m, "trackers").get(0);
              put(tr, "smoothing", style);
              a.drawTrend(tr, 30);
            });
        run(
            style + "-point",
            () -> {
              TrendChart plot = null;
              for (int i = 0; i < a.body.getChildCount(); i++)
                if (a.body.getChildAt(i) instanceof TrendChart)
                  plot = (TrendChart) a.body.getChildAt(i);
              require(plot != null && plot.data.size() == 30, "missing chart");
              plot.select(4);
              require(plot.selected == 4, "select");
              android.graphics.Bitmap b =
                  android.graphics.Bitmap.createBitmap(
                      plot.getWidth(), plot.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
              plot.draw(new android.graphics.Canvas(b));
              b.recycle();
            });
      }
      run(
          "chart-date",
          () -> {
            for (int i = 0; i < a.body.getChildCount(); i++) {
              View v = a.body.getChildAt(i);
              if (v instanceof TextView
                  && ((TextView) v).getText().toString().equals("Open selected day")) {
                v.performClick();
                require(
                    ((TextView) ((ViewGroup) a.body.getChildAt(0)).getChildAt(1))
                        .getText()
                        .toString()
                        .equals(a.pretty(now.minusDays(25))),
                    "wrong date");
                return;
              }
            }
            throw new AssertionError("no point link");
          });
      run(
          "automated-insights",
          () -> {
            a.insights(now.minusDays(30), now, "");
            require(
                !Patterns.insights(a.m, now.minusDays(30), now, "", now).isEmpty(),
                "summary missing");
          });
      run(
          "drill-down",
          () -> a.evidence(Patterns.insights(a.m, now.minusDays(30), now, "", now).get(0)));
      run("report-insights", () -> a.report(now, "Mission"));
      run(
          "cleanup",
          () -> {
            put(a.root, "m", disposable);
            a.bind();
          });
      run("calm", () -> a.calm(30));
      run("settings", a::settingsPage);
      run("reminders", a::reminders);
      run("aligned-reminders", this::aligned);
      run(
          "daylight",
          () -> {
            put(a.p, "theme", "Daylight");
            a.appearance();
          });
      run("aligned-daylight", this::aligned);
      run(
          "midnight",
          () -> {
            put(a.p, "theme", "Midnight");
            a.appearance();
          });
      run("aligned-dark", this::aligned);
      run("navigation", a::layout);
      run("aligned-dashboard", this::aligned);
      run("privacy", a::privacy);
      run("setup", () -> a.configure(0));
      for (int i = 0; i < 7; i++) {
        int j = i;
        run("step" + j, () -> a.setupPage(j));
        run("help", () -> a.body.findViewWithTag("help").performClick());
        run(
            "dismiss",
            () -> {
              require(a.panel != null && a.panel.isShowing(), "guide missing");
              a.panel.dismiss();
            });
      }
      run(
          "question",
          () -> a.drawQuestion(sub(a.root, "setup"), list(sub(a.root, "setup"), "qs").get(0)));
      run("aligned-question", this::aligned);
      String[] resultIcon = {""};
      run("icons", () -> a.choices("Mission icon", a.glyphs, "flag", v -> resultIcon[0] = v));
      run(
          "catalog",
          () -> {
            require(a.glyphs.length >= 2228, "catalog");
            for (String key : a.glyphs)
              if (key.startsWith("lc_")) {
                int id =
                    a.getResources().getIdentifier("ic_" + key, "drawable", a.getPackageName());
                require(id != 0 && a.getDrawable(id) != null, key);
              }
            require(a.palette.length == 20, "palette");
            for (String color : a.palette) require(a.preview(color, true) != null, "swatch");
            pinField(a.panel.getWindow().getDecorView()).setText("zzzzzzzz");
          });
      run(
          "empty-search",
          () -> {
            View v = a.panel.getWindow().getDecorView();
            GridView g = v.findViewWithTag("iconGrid");
            require(g.getCount() == 0, "empty");
            pinField(v).setText("Hydration");
          });
      run(
          "alias",
          () -> {
            View v = a.panel.getWindow().getDecorView();
            GridView g = v.findViewWithTag("iconGrid");
            require(g.getCount() >= 1, "hydration");
            pinField(v).setText("DUMBBELL");
          });
      run(
          "pick",
          () -> {
            GridView g = a.panel.getWindow().getDecorView().findViewWithTag("iconGrid");
            require(
                g.getCount() == 1 && ((ImageView) g.getChildAt(0)).getDrawable() != null,
                "missing result");
          });
      if (failure == null) {
        GridView g = a.panel.getWindow().getDecorView().findViewWithTag("iconGrid");
        touch(g, 0);
      }
      run(
          "touch-selection",
          () -> {
            require(resultIcon[0].equals("lc_dumbbell"), "selection");
          });
      run(
          "dashboard-order",
          () -> {
            a.layout();
            require(a.body.findViewWithTag("drag0") != null, "missing handle");
          });
      String[] first = {""};
      run(
          "drag-start",
          () -> {
            first[0] = a.widgets().get(0);
            a.scroll.scrollTo(
                0,
                ((View) a.body.findViewWithTag("drag0").getParent().getParent()).getTop()
                    - a.dp(80));
          });
      SystemClock.sleep(350);
      if (failure == null) touch(a.body.findViewWithTag("drag0"), a.dp(68));
      run("drag-result", () -> require(a.widgets().get(1).equals(first[0]), "order"));
      run(
          "releases",
          () -> {
            a.versions();
            JSONObject asset = obj("name", "release.apk");
            JSONArray data =
                new JSONArray()
                    .put(obj("tag_name", "v2.3.0", "assets", new JSONArray().put(asset)))
                    .put(
                        obj(
                            "tag_name",
                            "v2.4.0-beta.2",
                            "prerelease",
                            true,
                            "assets",
                            new JSONArray().put(asset)));
            require(
                Main.newest(data, true).equals("v2.4.0-beta.2")
                    && Main.newest(data, false).equals("v2.3.0")
                    && Main.compareVersions("v2.4.0", "2.4.0-beta.1") > 0,
                "release check");
          });
      run(
          "daily-schedule",
          () -> {
            Main.Daily.schedule(a, true);
            require(
                a.getSystemService(android.app.job.JobScheduler.class).getPendingJob(Main.Daily.ID)
                    != null,
                "job");
            Main.Daily.schedule(a, false);
            a.save();
          });
      if (failure == null) require(Main.Daily.backup(a, true), "daily save");
      run(
          "daily-restore",
          () -> {
            try {
              String key = Main.Daily.dates(a).get(0);
              java.io.File file = new java.io.File(Main.Daily.dir(a), key);
              String raw = new String(new android.util.AtomicFile(file).readFully(), "UTF-8");
              require(raw.startsWith("M2.") && a.unpack(raw).has("m"), "restore");
              for (int index = 1; index < 9; index++)
                Main.Daily.write(a, raw, LocalDate.now().minusDays(index).toString());
              require(
                  Main.Daily.dates(a).size() == 7
                      && Main.Daily.dates(a).get(6).equals(LocalDate.now().minusDays(6).toString()),
                  "retention");
              Main.Daily.clear(a);
            } catch (Exception e) {
              throw new RuntimeException(e);
            }
          });
      run(
          "appearance-now",
          () -> {
            JSONObject current = list(a.m, "qs").get(0);
            JSONObject previous = copy(current);
            put(current, "color", "#fb923c");
            put(current, "icon", "heart");
            require(
                a.iconTint(a.look(previous)) == a.iconTint(current)
                    && str(a.look(previous), "icon").equals("heart"),
                "style");
          });
      run("widget-settings", a::widgetSettings);
      run(
          "widget-render",
          () -> {
            android.appwidget.AppWidgetManager manager =
                android.appwidget.AppWidgetManager.getInstance(a);
            for (int kind = 0; kind < 3; kind++) {
              final Class<?> provider = Widgets.TYPES[kind];
              require(
                  manager.getInstalledProviders().stream()
                      .anyMatch(
                          info ->
                              info.provider.getClassName().equals(provider.getName())
                                  && info.resizeMode == 3),
                  "missing widget " + kind);
              for (int[] size : new int[][] {{160, 98}, {280, 180}, {360, 530}}) {
                RemoteViews rv = Widgets.render(a, a.m, -100, kind, size[0], size[1]);
                View v = rv.apply(a, new FrameLayout(a));
                v.measure(
                    View.MeasureSpec.makeMeasureSpec(a.dp(size[0]), 1073741824),
                    View.MeasureSpec.makeMeasureSpec(a.dp(size[1]), 1073741824));
                v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
                require(
                    ((TextView) v.findViewById(R.id.harvestInfo)).getText().length() > 0,
                    "empty widget");
                if (size[1] > 150)
                  require(v.findViewById(R.id.harvestPlot).getHeight() > 0, "missing plot");
              }
            }
            Widgets.prefs(a).edit().putBoolean("hide-100", true).apply();
            View hidden = Widgets.render(a, a.m, -100, 2, 320, 480).apply(a, new FrameLayout(a));
            require(hidden.findViewById(R.id.harvestPlot).getVisibility() == View.GONE, "privacy");
            Widgets.prefs(a).edit().remove("hide-100").apply();
          });
      run("edit-groups", () -> a.drawPool(sub(a.root, "setup"), sub(a.root, "setup")));
      run("editor", () -> a.note(d, null, null, null));
      run("aligned-notes", this::aligned);
      run(
          "checklist",
          () -> {
            a.check(d);
            a.cardPage(d, -1);
          });
      run("review", () -> a.finishPage(d));
      run(
          "notification",
          () -> {
            Main.Alarm.show(a, "Test", "home");
            require(
                a.getSystemService(NotificationManager.class).getActiveNotifications().length > 0,
                "notification not shown");
            a.getSystemService(NotificationManager.class).cancel(365);
          });
      run(
          "snapshot",
          () -> {
            a.backupSnapshot();
            try {
              require(a.unpack(a.read(4)).has("m"), "snapshot");
            } catch (Exception e) {
              throw new IllegalStateException(e);
            }
          });
      run(
          "legacy",
          () -> {
            String plain = original.toString();
            a.db.execSQL("INSERT OR REPLACE INTO state VALUES(1,?)", new Object[] {plain});
            try {
              a.root = a.unpack(a.read(1));
              a.bind();
              require(
                  sub(a.m, "days").has(d) && a.save() && a.read(1).startsWith("M2."), "migration");
            } catch (Exception e) {
              throw new IllegalStateException(e);
            }
          });
      String pinToken = Vault.seal(Vault.encrypt("mission-pin", "271828"));
      try {
        run(
            "pin-gate",
            () -> {
              a.sp.edit().putString("pin", pinToken).commit();
              a.gate();
              require(
                  a.pinClosed && a.shell.getVisibility() == View.INVISIBLE,
                  "PIN gate did not conceal content");
            });
        for (String s : new String[] {"123456", "271828"}) {
          run(
              "pin-attempt",
              () -> {
                EditText field = pinField(a.pinDialog.getWindow().getDecorView());
                field.setText(s);
                a.pinDialog.getButton(-1).performClick();
              });
          for (int j = 0; j < 160; j++) {
            SystemClock.sleep(100);
            if (a.pinDialog == null || a.pinDialog.getButton(-1).isEnabled()) break;
          }
          run(
              s.equals("123456") ? "wrong-pin" : "correct-pin",
              () ->
                  require(
                      s.equals("123456")
                          ? a.pinClosed && a.sp.getInt("misses", 0) > 0
                          : !a.pinClosed && a.shell.getVisibility() == View.VISIBLE,
                      "PIN gate incorrect"));
        }
      } finally {
        a.sp.edit().remove("pin").remove("misses").remove("retry").commit();
      }
      run(
          "schedule",
          () -> {
            JSONObject config =
                obj(
                    "start",
                    d,
                    "end",
                    now.plusDays(3).toString(),
                    "notify",
                    true,
                    "days",
                    "0123456",
                    "time",
                    LocalTime.now().plusMinutes(1).withNano(0).withSecond(0).toString());
            arr(config, "qs").put(obj("schedule", "Daily"));
            a.sp.edit().putString("config", config.toString()).apply();
            Main.Alarm.plan(a);
            require(a.sp.contains("next"), "missing alarm");
          });
      runOnMainSync(
          () -> {
            a.root = original;
            a.bind();
            a.save();
            a.go("Today");
          });
      if (failure != null) throw failure;
      result.putString("passed", cases + " " + log);
      finish(Activity.RESULT_OK, result);
    } catch (Throwable e) {
      result.putString("error", log + " " + android.util.Log.getStackTraceString(e));
      finish(Activity.RESULT_CANCELED, result);
    }
  }
}
