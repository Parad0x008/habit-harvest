package app.mission365.daily;

import static app.mission365.daily.Rules.*;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.graphics.*;
import android.os.*;
import android.view.View;
import android.widget.RemoteViews;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Widgets extends AppWidgetProvider {
  public static class Today extends Widgets {}

  public static class Week extends Widgets {}

  public static class Month extends Widgets {}

  static final Class<?>[] TYPES = {Today.class, Week.class, Month.class};
  static final String[] names = {"Today", "Week", "Month"};
  static final String[] styles = {"Forest", "Daylight", "Midnight"};
  static final String[] links = {"Insights", "Calendar", "Moments", "Trackers", "Free days"};
  static final ExecutorService worker = Executors.newSingleThreadExecutor();

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("harvest_widgets", 0);
  }

  static int[] ids(Context c, int kind) {
    return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, TYPES[kind]));
  }

  static boolean locked(Context c) {
    SharedPreferences p = c.getSharedPreferences("mission", 0);
    return p.contains("pin") || p.getBoolean("lock", false);
  }

  static void refresh(Context c) {
    Context app = c.getApplicationContext();
    worker.execute(() -> update(app));
  }

  static JSONObject mission(Context c) throws Exception {
    if (locked(c) || !c.getDatabasePath("daily").exists()) return null;
    try (SQLiteDatabase db =
        SQLiteDatabase.openDatabase(
            c.getDatabasePath("daily").getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
      return parse(Vault.open(Main.readState(db, 1))).optJSONObject("m");
    }
  }

  static void update(Context c) {
    JSONObject m = null;
    boolean loaded = false;
    AppWidgetManager manager = AppWidgetManager.getInstance(c);
    for (int i = 0; i < TYPES.length; i++)
      for (int id : ids(c, i)) {
        try {
          if (!loaded) {
            loaded = true;
            try {
              m = mission(c);
            } catch (Exception ignored) {
            }
          }
          Bundle b = manager.getAppWidgetOptions(id);
          boolean land = c.getResources().getConfiguration().orientation == 2;
          int w =
              b.getInt(
                  land
                      ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
                      : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                  250);
          int h =
              b.getInt(
                  land
                      ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
                      : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,
                  150);
          manager.updateAppWidget(id, render(c, m, id, i, w, h));
        } catch (RuntimeException e) {
          android.util.Log.w("Harvest", "Widget refresh unavailable");
        }
      }
  }

  @Override
  public void onReceive(Context c, Intent intent) {
    super.onReceive(c, intent);
    PendingResult token = goAsync();
    worker.execute(
        () -> {
          try {
            update(c.getApplicationContext());
          } finally {
            if (token != null) token.finish();
          }
        });
  }

  @Override
  public void onDeleted(Context c, int[] ids) {
    for (int id : ids)
      prefs(c).edit().remove("theme" + id).remove("link" + id).remove("hide" + id).apply();
  }

  static PendingIntent open(Context c, String route) {
    Intent intent =
        new Intent(c, Main.class)
            .setAction("harvest." + route)
            .putExtra("date", route)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    return PendingIntent.getActivity(
        c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  static RemoteViews render(Context c, JSONObject m, int id, int type, int width, int height) {
    SharedPreferences options = prefs(c);
    String style = options.getString("theme" + id, "Forest");
    String link = options.getString("link" + id, "Insights");
    boolean light = style.equals("Daylight");
    int fg = light ? 0xff17362d : 0xfff4fff9, accent = light ? 0xff09664c : 0xff88edbe;
    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.harvest_widget);
    v.setInt(
        R.id.harvestRoot,
        "setBackgroundResource",
        light
            ? R.drawable.harvest_light
            : style.equals("Forest") ? R.drawable.harvest_forest : R.drawable.harvest_night);
    v.setInt(R.id.harvestSettings, "setColorFilter", accent);
    v.setTextColor(R.id.harvestHeading, accent);
    v.setTextColor(R.id.harvestInfo, fg);
    v.setTextColor(R.id.harvestDetail, fg);
    v.setTextColor(R.id.harvestPrimary, 0xff103c34);
    v.setTextColor(R.id.harvestSecondary, accent);
    boolean hide = locked(c) || options.getBoolean("hide" + id, false);
    LocalDate now = LocalDate.now();
    String d = now.toString();
    boolean active = m != null && !hide && active(m, d);
    boolean done = active && sub(m, "days").has(d);
    String header = type == 2 ? "MMMM yyyy" : type == 1 ? "'Week of' MMM d" : "EEE, MMM d";
    int start = m == null ? 1 : sub(m, "prefs").optInt("week", 1);
    LocalDate week = now.minusDays((now.getDayOfWeek().getValue() + 7 - start) % 7);
    String title = (type == 1 ? week : now).format(DateTimeFormatter.ofPattern(header));
    String info =
        hide
            ? "Open Habit Harvest"
            : m == null
                ? "Set up your mission"
                : active
                    ? ""
                    : str(m, "start").compareTo(d) > 0
                        ? "Starts " + str(m, "start")
                        : "Mission ended";
    String detail = "", action = active ? (done ? "View day" : "Check in") : "Open app";
    boolean expanded = active && type != 0 && height >= 425;
    v.setViewVisibility(R.id.harvestToday, expanded ? View.VISIBLE : View.GONE);
    v.setViewVisibility(R.id.harvestProgress, expanded ? View.VISIBLE : View.GONE);
    if (active) {
      int count = 0;
      List<JSONObject> qs = cards(m, d, false);
      for (JSONObject q : qs)
        if (!str(sub(m, "drafts").optJSONObject(d), uid(q)).isEmpty()) count++;
      if (expanded) {
        v.setTextColor(R.id.harvestToday, fg);
        v.setTextViewText(
            R.id.harvestToday,
            done
                ? "Today  ·  Saved"
                : qs.isEmpty() ? "No cards due" : "Today  ·  " + count + " of " + qs.size());
        v.setProgressBar(
            R.id.harvestProgress,
            Math.max(1, qs.size()),
            done ? Math.max(1, qs.size()) : count,
            false);
      }
      if (type == 0)
        info =
            done
                ? (outcome(m, d, "") == 1 ? "✓ Day complete" : "Check-in saved")
                : qs.isEmpty() ? "No cards due" : count + " / " + qs.size() + " answered";
      else {
        LocalDate from = type == 2 ? now.withDayOfMonth(1) : week;
        Stats st = stats(m, from, now, "");
        info = st.logged + " logged  ·  " + st.won + " met";
      }
      if (height >= 225) {
        Stats all = stats(m, LocalDate.parse(str(m, "start")), now, "");
        detail = all.run + "-day streak  ·  " + all.won + (all.won == 1 ? " day met" : " days met");
      }
    }
    v.setTextViewText(R.id.harvestHeading, hide ? "Habit Harvest" : title);
    v.setTextViewText(R.id.harvestInfo, info);
    v.setTextViewText(R.id.harvestDetail, detail);
    v.setViewVisibility(R.id.harvestDetail, detail.isEmpty() ? View.GONE : View.VISIBLE);
    v.setTextViewText(R.id.harvestPrimary, action);
    v.setTextViewText(R.id.harvestSecondary, link);
    v.setViewVisibility(R.id.harvestActions, height >= 136 ? View.VISIBLE : View.GONE);
    v.setViewVisibility(R.id.harvestSecondary, width >= 220 && !hide ? View.VISIBLE : View.GONE);
    boolean chart = !hide && m != null && height >= 126;
    v.setViewVisibility(R.id.harvestPlot, chart ? View.VISIBLE : View.GONE);
    if (chart) {
      boolean month = type == 2 && height >= 190;
      Bitmap plot =
          draw(
              m,
              month ? now.withDayOfMonth(1) : week,
              month,
              start,
              light,
              fg,
              accent,
              width,
              height);
      v.setImageViewBitmap(R.id.harvestPlot, plot);
      v.setContentDescription(
          R.id.harvestPlot, (month ? "Month" : "Week") + " progress. Open calendar.");
    }
    String target = active ? "widget-check" : "widget-home";
    v.setOnClickPendingIntent(R.id.harvestRoot, open(c, target));
    v.setOnClickPendingIntent(R.id.harvestSettings, open(c, "widget-settings"));
    v.setOnClickPendingIntent(R.id.harvestPlot, open(c, "Calendar"));
    v.setOnClickPendingIntent(R.id.harvestPrimary, open(c, target));
    v.setOnClickPendingIntent(R.id.harvestSecondary, open(c, link));
    return v;
  }

  static Bitmap draw(
      JSONObject m,
      LocalDate first,
      boolean month,
      int start,
      boolean light,
      int fg,
      int accent,
      int width,
      int height) {
    int offset = (first.getDayOfWeek().getValue() + 7 - start) % 7;
    int n = month ? first.lengthOfMonth() : 7;
    int rows = (offset + n + 6) / 7;
    int pitch =
        month
            ? Math.max(
                74, Math.min(130, ((height - 240) * 560 / Math.max(150, width - 24) - 58) / rows))
            : 74;
    Bitmap b = Bitmap.createBitmap(560, 58 + rows * pitch, Bitmap.Config.ARGB_8888);
    Canvas canvas = new Canvas(b);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setTextAlign(Paint.Align.CENTER);
    p.setTypeface(Typeface.DEFAULT_BOLD);
    p.setTextSize(24);
    p.setColor(accent);
    for (int i = 0; i < 7; i++)
      canvas.drawText(
          "SMTWTFS".substring((i + start) % 7, (i + start) % 7 + 1), 40 + i * 80, 33, p);
    for (int j = 0; j < n; j++) {
      int pos = offset + j, x = 40 + pos % 7 * 80, y = 49 + pitch / 2 + pos / 7 * pitch;
      LocalDate day = first.plusDays(j);
      String date = day.toString();
      boolean current = day.equals(LocalDate.now()), valid = active(m, date);
      int status = outcome(m, date, "");
      p.setColor(
          status == 1
              ? accent
              : status == 0
                  ? 0xffffa99a
                  : status == -1 ? 0xffacd6ff : light ? 0x16034335 : 0x18ffffff);
      if (valid)
        canvas.drawRoundRect(x - 33, y - pitch / 2 + 6, x + 33, y + pitch / 2 - 6, 19, 19, p);
      if (current) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(accent);
        canvas.drawRoundRect(x - 36, y - pitch / 2 + 3, x + 36, y + pitch / 2 - 3, 20, 20, p);
        p.setStyle(Paint.Style.FILL);
      }
      p.setTextSize(29);
      p.setColor(status >= -1 ? (light && status == 1 ? Color.WHITE : 0xff092f28) : fg);
      if (!valid) p.setAlpha(125);
      canvas.drawText("" + day.getDayOfMonth(), x, y + 10, p);
      if (used(m, date)) {
        p.setColor(light ? 0xffa64c00 : 0xffffce69);
        canvas.drawCircle(x + 24, y - 22, 6, p);
      }
    }
    return b;
  }
}
