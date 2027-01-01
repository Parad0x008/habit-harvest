package app.mission365.daily;

import static app.mission365.daily.Rules.*;
import static java.time.temporal.ChronoUnit.DAYS;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.time.format.*;
import java.time.temporal.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import org.json.*;

public class Main extends Activity {
  static final int F = -1, W = -2;
  JSONObject root, m, p;
  SQLiteDatabase db;
  SharedPreferences sp;
  Handler handler = new Handler(Looper.getMainLooper());
  LinearLayout body, shell;
  ScrollView scroll;
  Typeface regular, bold;
  int bg, surface, raised, ink, subtle, mint, gold, coral, line;
  float scale = 1;
  boolean mainScreen, light, rail, locking, paused, ready;
  ArrayDeque<Runnable> history = new ArrayDeque<>();
  Runnable current, advance, flush = () -> save();
  String tab = "Today", pending = "", today = LocalDate.now().toString();
  String[] labels = {"Today", "Calendar", "Check-in", "Moments", "Insights"};
  String[] navIcons = {"house", "calendar_days", "plus", "notebook_pen", "chart_no_axes_column"};
  String[] glyphs = {
    "flag",
    "leaf",
    "heart",
    "shield",
    "book",
    "target",
    "food",
    "apple",
    "wind",
    "scale",
    "sun",
    "moon",
    "mountain",
    "fitness",
    "flame",
    "star",
    "smile",
    "cloud",
    "feather",
    "clock"
  };
  String exportText;

  int dp(float n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  void colors() {
    light =
        str(p, "theme").equals("Daylight")
            || str(p, "theme").equals("Device")
                && (getResources().getConfiguration().uiMode & 48) == 16;
    bg = light ? 0xfff4f7f6 : 0xff0c1117;
    surface = light ? Color.WHITE : 0xff151d26;
    raised = light ? 0xffe7efed : 0xff202b36;
    ink = light ? 0xff122826 : 0xfff1f6fa;
    subtle = light ? 0xff506562 : 0xffa4b5c5;
    line = light ? 0xffdce6e3 : 0xff293640;
    mint = light ? 0xff086952 : 0xff68e6b4;
    gold = light ? 0xff84540b : 0xfff5cc80;
    coral = light ? 0xffa52a39 : 0xffff9999;
    scale = (float) p.optDouble("scale", 1);
    try {
      int c = Color.parseColor(str(p, "accent"));
      if (light ? Color.luminance(c) < .16 : Color.luminance(c) > .42) mint = c;
    } catch (Exception ignored) {
    }
    getWindow().setStatusBarColor(bg);
    getWindow().setNavigationBarColor(surface);
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            light
                ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                : 0);
    rail = getResources().getConfiguration().screenWidthDp >= 720;
  }

  boolean reduce() {
    return yes(p, "reduced")
        || !android.animation.ValueAnimator.areAnimatorsEnabled()
        || getSystemService(AccessibilityManager.class).isTouchExplorationEnabled();
  }

  void pulse() {
    if (p.optBoolean("haptic", true))
      body.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
  }

  GradientDrawable shape(int color, int radius) {
    GradientDrawable g = new GradientDrawable();
    g.setCornerRadius(dp(radius));
    g.setColor(color);
    return g;
  }

  int wash() {
    return (mint & 0xffffff) | (light ? 0x17000000 : 0x23000000);
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  LinearLayout box(boolean horizontal) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(horizontal ? 0 : 1);
    l.setGravity(horizontal ? Gravity.CENTER_VERTICAL : Gravity.START);
    return l;
  }

  <T extends View> T add(LinearLayout parent, T v, int gap) {
    LinearLayout.LayoutParams a =
        new LinearLayout.LayoutParams(parent.getOrientation() == 0 ? W : F, W);
    a.topMargin = dp(gap);
    parent.addView(v, a);
    return v;
  }

  void flex(LinearLayout parent, View v) {
    LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, W, 1);
    if (parent.getChildCount() > 0) a.leftMargin = dp(6);
    parent.addView(v, a);
  }

  LinearLayout row(LinearLayout parent) {
    return add(parent, box(true), 8);
  }

  LinearLayout card(LinearLayout parent) {
    LinearLayout l = add(parent, box(false), 12);
    GradientDrawable g = shape(surface, 21);
    g.setStroke(dp(1), line);
    l.setBackground(g);
    pad(l, 16, 16);
    return l;
  }

  TextView text(String s, int size, int color, boolean heavy) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTypeface(heavy ? bold : regular);
    t.setTextSize(size * scale);
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    t.setLineSpacing(dp(2), 1);
    return t;
  }

  TextView label(LinearLayout l, String s) {
    return add(l, text(s, 15, ink, false), 6);
  }

  TextView small(LinearLayout l, String s) {
    return add(l, text(s, 13, subtle, false), 4);
  }

  TextView title(LinearLayout l, String s) {
    return add(l, text(s, 28, ink, true), 10);
  }

  TextView head(LinearLayout l, String s) {
    return add(l, text(s, 19, ink, true), 18);
  }

  TextView tag(LinearLayout l, String s) {
    TextView t = add(l, text(s.toUpperCase(Locale.ROOT), 11, subtle, true), 7);
    t.setLetterSpacing(.12f);
    return t;
  }

  Drawable icon(String name, int tint, int size) {
    switch (name) {
      case "book":
        name = "book_open";
        break;
      case "food":
        name = "utensils";
        break;
      case "fitness":
        name = "dumbbell";
        break;
    }
    int rid = getResources().getIdentifier("ic_" + name, "drawable", getPackageName());
    Drawable d = getDrawable(rid == 0 ? R.drawable.mark : rid).mutate();
    d.setTint(tint);
    d.setBounds(0, 0, dp(size), dp(size));
    return d;
  }

  void click(View v, Runnable r) {
    v.setFocusable(true);
    v.setOnClickListener(
        x -> {
          cancel();
          r.run();
        });
  }

  TextView btn(String s, Runnable r) {
    TextView t = text(s, 14, ink, true);
    pad(t, 12, 11);
    t.setGravity(Gravity.CENTER);
    t.setMinHeight(dp(48));
    t.setBackground(shape(raised, 15));
    click(t, r);
    t.setAccessibilityDelegate(
        new View.AccessibilityDelegate() {
          public void onInitializeAccessibilityNodeInfo(
              View v, android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(v, info);
            info.setClassName("android.widget.Button");
          }
        });
    return t;
  }

  TextView action(LinearLayout l, String s, Runnable r) {
    TextView t = add(l, btn(s, r), 8);
    if (s.equals("Choose duration")
        || s.equals("Generate periods")
        || s.equals("All questions")
        || s.startsWith("Answer   ·")) {
      decorate(t, s.equals("All questions") || s.startsWith("Answer") ? "list" : "calendar_days");
    }
    if (s.startsWith("＋ ")) {
      t.setText(s.substring(2));
      t.setCompoundDrawables(icon("plus", mint, 20), null, null, null);
      t.setBackground(shape(wash(), 16));
      t.setTextColor(mint);
    }
    return t;
  }

  TextView primary(LinearLayout l, String s, Runnable r) {
    TextView t = action(l, s, r);
    t.setTextSize(16 * scale);
    t.setBackground(shape(mint, 17));
    t.setTextColor(bg);
    t.setMinHeight(dp(56));
    return t;
  }

  TextView link(LinearLayout l, String s, Runnable r) {
    TextView t = action(l, s, r);
    t.setBackground(null);
    t.setTextColor(mint);
    return t;
  }

  TextView glyph(LinearLayout l, String name, String desc, Runnable r) {
    TextView t = btn("", r);
    t.setContentDescription(desc);
    t.setBackground(null);
    t.setCompoundDrawables(icon(name, ink, 22), null, null, null);
    t.setMinWidth(dp(48));
    return add(l, t, 0);
  }

  void item(LinearLayout l, JSONObject q, String s, String detail, Runnable r) {
    item(l, str(q, "icon"), s, detail, r, iconTint(q));
  }

  void item(LinearLayout l, String graphic, String s, String detail, Runnable r) {
    item(l, graphic, s, detail, r, mint);
  }

  void item(LinearLayout l, String graphic, String s, String detail, Runnable r, int tint) {
    LinearLayout z = row(l);
    z.setBackground(shape(surface, 17));
    pad(z, 12, 12);
    z.setMinimumHeight(dp(60));
    TextView g = text("", 1, mint, false);
    g.setCompoundDrawables(icon(graphic, tint, 23), null, null, null);
    g.setBackground(shape(wash(), 14));
    pad(g, 9, 9);
    add(z, g, 0);
    LinearLayout a = box(false);
    pad(a, 5, 0);
    flex(z, a);
    add(a, text(s, 15, ink, true), 0);
    if (!detail.isEmpty()) small(a, detail);
    TextView arrow = text("", 1, subtle, false);
    arrow.setCompoundDrawables(icon("chevron_right", subtle, 18), null, null, null);
    add(z, arrow, 0);
    click(z, r);
  }

  // The weighted label absorbs all wrapping. The switch always owns the same trailing column.
  void toggle(LinearLayout l, String title, boolean checked, Consumer<Boolean> set) {
    LinearLayout z = row(l);
    z.setMinimumHeight(dp(56));
    pad(z, 0, 4);
    TextView t = text(title, 15, ink, false);
    t.setPadding(0, 0, dp(14), 0);
    flex(z, t);
    Switch sw =
        new Switch(this) {
          final Paint brush = new Paint(1);
          float fraction = checked ? 1 : 0;

          protected void onDraw(Canvas c) {
            float cy = getHeight() / 2f, right = getWidth() - dp(2), left = right - dp(48);
            brush.setColor(isChecked() ? mint : (light ? 0xffb3c5c3 : 0xff485766));
            c.drawRoundRect(left, cy - dp(14), right, cy + dp(14), dp(14), dp(14), brush);
            float pos = isChecked() ? 1 : 0;
            fraction = reduce() ? pos : fraction + (pos - fraction) * .34f;
            if (Math.abs(pos - fraction) > .012f) postInvalidateOnAnimation();
            else fraction = pos;
            brush.setColor(isChecked() ? bg : Color.WHITE);
            c.drawCircle(left + dp(14) + dp(20) * fraction, cy, dp(10), brush);
          }
        };
    sw.setShowText(false);
    sw.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    sw.setChecked(checked);
    sw.setContentDescription(title);
    sw.setSwitchMinWidth(dp(48));
    int[][] states = {{android.R.attr.state_checked}, {}};
    sw.setThumbTintList(new ColorStateList(states, new int[] {mint, subtle}));
    sw.setTrackTintList(
        new ColorStateList(
            states, new int[] {(mint & 0xffffff) | 0x66000000, (subtle & 0xffffff) | 0x44000000}));
    z.addView(sw, dp(56), dp(48));
    sw.setOnCheckedChangeListener((v, on) -> set.accept(on));
    click(z, sw::toggle);
    t.setImportantForAccessibility(2);
  }

  void toggle(LinearLayout l, JSONObject o, String k, String title) {
    toggle(
        l,
        title,
        yes(o, k),
        on -> {
          put(o, k, on);
          changed();
        });
  }

  EditText edit(LinearLayout l, String hint, String val, Consumer<String> fn) {
    EditText e = new EditText(this);
    e.setTextSize(16 * scale);
    e.setTextColor(ink);
    e.setHintTextColor(subtle);
    e.setTypeface(regular);
    e.setBackground(shape(raised, 13));
    pad(e, 13, 11);
    e.setMinHeight(dp(50));
    if (!hint.equals("What happened?") && !hint.startsWith("Tags")) e.setHint(hint);
    e.setText(val);
    e.setContentDescription(hint);
    e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    e.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence t, int a, int b, int c) {}

          public void onTextChanged(CharSequence t, int a, int b, int c) {
            fn.accept(t.toString());
          }

          public void afterTextChanged(Editable e) {}
        });
    return add(l, e, 6);
  }

  EditText field(LinearLayout l, JSONObject o, String k, String title) {
    small(l, title);
    EditText field =
        edit(
            l,
            title,
            str(o, k),
            v -> {
              put(o, k, v);
              changed();
            });
    field.setHint(
        k.equals("why")
            ? "I want to feel more present"
            : k.equals("label") ? "Did I stay calm today?" : null);
    return field;
  }

  EditText number(LinearLayout l, JSONObject o, String k, String title) {
    EditText e = field(l, o, k, title);
    e.setInputType(12290);
    return e;
  }

  Dialog panel;

  LinearLayout panel(String title) {
    Dialog dialog =
        new Dialog(
            this,
            light
                ? android.R.style.Theme_Material_Light_Dialog_NoActionBar
                : android.R.style.Theme_Material_Dialog_NoActionBar);
    panel = dialog;
    LinearLayout shell = box(false);
    shell.setBackground(shape(surface, 24));
    pad(shell, 16, 16);
    LinearLayout top = row(shell);
    flex(top, text(title, 20, ink, true));
    glyph(top, "x", "Close", dialog::dismiss);
    ScrollView sc = new ScrollView(this);
    LinearLayout inner = box(false);
    sc.addView(inner, new ScrollView.LayoutParams(F, W));
    shell.addView(sc, new LinearLayout.LayoutParams(F, W, 1));
    dialog.setContentView(shell);
    Window w = dialog.getWindow();
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.setGravity(Gravity.BOTTOM);
    if ((getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0)
      w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    dialog.setCanceledOnTouchOutside(true);
    dialog.setOnDismissListener(
        x -> {
          if (panel == dialog) panel = null;
        });
    dialog.show();
    w.setLayout(Math.min(dp(540), getResources().getDisplayMetrics().widthPixels), W);
    return inner;
  }

  String symbol(String s) {
    switch (s) {
      case "Daylight":
        return "sun";
      case "Midnight":
        return "moon";
      case "Device":
      case "Settings":
        return "settings";
      case "Yes":
      case "Met":
      case "Strict":
      case "Required":
      case "Yes / No":
        return "check";
      case "No":
      case "Missed":
      case "Off":
        return "x";
      case "Rating":
      case "Starred":
      case "Wins":
        return "star";
      case "Notes":
      case "Moments":
      case "Reviews":
        return "notebook_pen";
      case "Text":
      case "Custom":
        return "pencil";
      case "Mandatory":
      case "Always required":
        return "shield";
      case "Optional":
      case "Waive":
      case "Calm mode":
        return "feather";
      case "Number":
      case "Weighted":
        return "scale";
      case "Free days":
      case "On free days":
        return "ticket";
      case "Duration":
      case "Pending":
      case "Recent":
      case "Reminder time":
        return "clock";
      case "Schedule":
      case "Calendar":
      case "Period":
      case "Choose duration":
      case "Generate periods":
      case "Replace periods":
        return "calendar_days";
      case "Trackers":
      case "Tracking only":
      case "Track only":
        return "activity";
      case "Insights":
      case "Percentage":
      case "Minimum count":
        return "chart_no_axes_column";
      case "Scoring":
      case "Success":
      case "Condition":
      case "Direction":
        return "target";
      case "Mission":
        return "flag";
      default:
        return "list";
    }
  }

  void choose(String title, String[] opts, Consumer<String> fn) {
    choices(title, opts, null, fn);
  }

  final String[] palette = {
    "#63e6b0", "#91bdff", "#f2c66d", "#ff9797", "#cdbaff", "#5eead4", "#a3e635", "#facc15",
    "#fb923c", "#f87171", "#f472b6", "#e879f9", "#a78bfa", "#818cf8", "#38bdf8", "#22d3ee",
    "#4ade80", "#94a3b8", "#d6b499", "#cbd5e1"
  };
  final String[] hues = {
    "Mint",
    "Blue",
    "Amber",
    "Coral",
    "Lavender",
    "Teal",
    "Lime",
    "Gold",
    "Orange",
    "Red",
    "Pink",
    "Orchid",
    "Violet",
    "Indigo",
    "Sky",
    "Cyan",
    "Green",
    "Slate",
    "Sand",
    "Silver"
  };

  int iconTint(JSONObject o) {
    try {
      int c = Color.parseColor(str(o, "color"));
      float[] hsv = new float[3];
      Color.colorToHSV(c, hsv);
      if (light) {
        hsv[1] = Math.min(1, hsv[1] * 1.45f);
        hsv[2] = Math.min(hsv[2], .55f);
      } else hsv[2] = Math.max(.84f, hsv[2]);
      return Color.HSVToColor(hsv);
    } catch (Exception ignored) {
      return mint;
    }
  }

  String iconName(String id) {
    return (id.startsWith("lc_") ? id.substring(3) : id).replace('_', ' ');
  }

  String keywords(String id) {
    String name = iconName(id);
    switch (name) {
      case "fitness":
      case "dumbbell":
        return "gym sport workout exercise lifting strength";
      case "wind":
      case "feather":
      case "leaf":
        return "calm breathing mindfulness peace meditation";
      case "bed":
      case "moon":
        return "night sleep rest";
      case "glass water":
      case "droplets":
        return "drink hydration water";
      case "wine off":
      case "beer off":
        return "sober alcohol sobriety";
      case "food":
      case "apple":
      case "salad":
        return "food diet eat meal nutrition healthy";
      case "bike":
      case "footprints":
        return "walk run exercise movement sport";
      case "book":
      case "book open":
        return "read study school";
      case "brain":
      case "heart pulse":
        return "wellness health mind";
      case "wallet":
      case "piggy bank":
        return "money savings finance";
      default:
        return "";
    }
  }

  void iconPicker(LinearLayout content, Dialog dialog, String selected, Consumer<String> fn) {
    ScrollView sc = (ScrollView) content.getParent();
    LinearLayout root = (LinearLayout) sc.getParent();
    root.removeView(sc);
    GridView grid = new GridView(this);
    grid.setTag("iconGrid");
    grid.setNumColumns(GridView.AUTO_FIT);
    grid.setColumnWidth(dp(52));
    grid.setHorizontalSpacing(dp(8));
    grid.setVerticalSpacing(dp(8));
    grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    List<String> matches = new ArrayList<>(Arrays.asList(glyphs));
    if (matches.remove(selected)) matches.add(0, selected);
    BaseAdapter adapter =
        new BaseAdapter() {
          public int getCount() {
            return matches.size();
          }

          public String getItem(int pos) {
            return matches.get(pos);
          }

          public long getItemId(int pos) {
            return pos;
          }

          public View getView(int pos, View old, ViewGroup group) {
            ImageView tile = old == null ? new ImageView(Main.this) : (ImageView) old;
            String id = getItem(pos);
            boolean on = id.equals(selected);
            // GridView owns the recycled layout parameters, including attachment flags.
            tile.setMinimumHeight(dp(56));
            tile.setScaleType(ImageView.ScaleType.CENTER);
            tile.setImageDrawable(icon(id, on ? mint : ink, 26));
            tile.setContentDescription(iconName(id));

            tile.setOnClickListener(
                v -> {
                  dialog.dismiss();
                  fn.accept(id);
                });
            tile.setSelected(on);
            GradientDrawable back = shape(on ? wash() : raised, 16);
            if (on) back.setStroke(dp(2), mint);
            tile.setBackground(back);
            return tile;
          }
        };
    TextView count = text("", 12, subtle, true);
    EditText search =
        edit(
            root,
            "Search icons",
            "",
            query -> {
              String q = query.trim().toLowerCase(Locale.ROOT).replace('-', ' ').replace('_', ' ');
              matches.clear();
              for (String id : glyphs)
                if (iconName(id).contains(q) || keywords(id).contains(q)) matches.add(id);
              if (q.isEmpty() && matches.remove(selected)) matches.add(0, selected);
              count.setText(
                  matches.isEmpty()
                      ? "No icons found. Try another word."
                      : matches.size() == 1 ? "1 icon" : matches.size() + " icons");
              adapter.notifyDataSetChanged();
              grid.setSelection(0);
            });
    search.setSingleLine();
    search.setInputType(InputType.TYPE_CLASS_TEXT);
    search.setCompoundDrawables(icon("search", subtle, 20), null, null, null);
    search.setCompoundDrawablePadding(dp(12));
    count.setText(matches.size() + " icons");
    pad(count, 0, 8);
    add(root, count, 0);
    grid.setAdapter(adapter);
    root.addView(grid, new LinearLayout.LayoutParams(F, 0, 1));
    dialog
        .getWindow()
        .setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    dialog
        .getWindow()
        .setLayout(
            Math.min(dp(540), getResources().getDisplayMetrics().widthPixels),
            Math.round(getResources().getDisplayMetrics().heightPixels * .82f));
  }

  String swatch(String s) {
    int pos = Arrays.asList(palette).indexOf(s);
    if (pos >= 0) return hues[pos];

    switch (s) {
      case "#73327a":
      case "#cdbaff":
        return "Violet";
      case "#1e5496":
      case "#91bdff":
        return "Blue";
      case "#884110":
      case "#f2c66d":
        return "Amber";
      case "#ff9797":
        return "Coral";
      default:
        return "Mint";
    }
  }

  Drawable preview(String value, boolean color) {
    if (!color) return icon(value, mint, 26);
    GradientDrawable d = shape(Color.parseColor(value), 14);
    d.setBounds(0, 0, dp(26), dp(26));
    d.setStroke(dp(1), subtle);
    return d;
  }

  void choices(String title, String[] opts, String selected, Consumer<String> fn) {
    LinearLayout content = panel(title);
    Dialog dlg = panel;
    if (opts == glyphs) {
      iconPicker(content, dlg, selected, fn);
      return;
    }
    boolean color = title.equals("Accent") || title.equals("Icon color");
    boolean grid = color || opts == glyphs;
    int columns =
        grid
            ? Math.max(1, Math.min(5, (getResources().getConfiguration().screenWidthDp - 32) / 60))
            : 1;
    LinearLayout line = null;
    for (int i = 0; i < opts.length; i++) {
      if (i % columns == 0) line = row(content);
      String value = opts[i];
      boolean on = value.equals(selected);
      TextView t =
          btn(
              grid ? "" : value,
              () -> {
                dlg.dismiss();
                fn.accept(value);
              });
      t.setSelected(on);
      GradientDrawable tile = shape(on ? wash() : raised, 16);
      if (on) tile.setStroke(dp(2), mint);
      t.setBackground(tile);
      if (grid) {
        String desc = color ? swatch(value) : value;
        t.setContentDescription(desc);
        t.setTooltipText(desc);
        t.setPadding(0, dp(15), 0, 0);
        t.setMinHeight(dp(56));
        t.setTextSize(1);
        t.setCompoundDrawables(null, preview(value, color), null, null);
      } else {
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setCompoundDrawablePadding(dp(12));
        String graphic = symbol(value);
        t.setCompoundDrawables(
            icon(graphic.equals("list") ? symbol(title) : graphic, mint, 20),
            null,
            on ? icon("check", mint, 18) : null,
            null);
      }
      flex(line, t);
    }
    for (int i = opts.length; i % columns != 0; i++) flex(line, new Space(this));
  }

  void select(LinearLayout l, JSONObject o, String k, String title, String... opts) {
    boolean color = k.equals("accent") || k.equals("color");
    String value = k.equals("color") && str(o, k).isEmpty() ? palette[0] : str(o, k);
    boolean visual = color || opts == glyphs;
    TextView t =
        action(
            l,
            visual ? title : title + "  ·  " + value,
            () ->
                choices(
                    title,
                    opts,
                    value,
                    v -> {
                      put(o, k, v);
                      changed();
                      redraw();
                    }));
    t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
    t.setCompoundDrawablePadding(dp(12));
    Drawable pic = icon(symbol(title), mint, 22);
    if (opts == glyphs) pic = icon(value, iconTint(o), 26);
    else if (visual && !value.isEmpty())
      try {
        pic = preview(value, color);
      } catch (IllegalArgumentException ignored) {
      }
    t.setCompoundDrawables(pic, null, icon("chevron_right", subtle, 18), null);
    if (visual) t.setContentDescription(title + ", " + (color ? swatch(value) : iconName(value)));
  }

  void decorate(TextView t, String graphic) {
    t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    t.setCompoundDrawablePadding(dp(12));
    t.setCompoundDrawables(icon(graphic, mint, 20), null, icon("chevron_right", subtle, 18), null);
  }

  void date(LinearLayout l, String s, LocalDate d, Consumer<LocalDate> set) {
    decorate(
        action(
            l,
            s + "   ·   " + pretty(d),
            () ->
                new DatePickerDialog(
                        this,
                        (a, y, m, k) -> {
                          set.accept(LocalDate.of(y, m + 1, k));
                          changed();
                          redraw();
                        },
                        d.getYear(),
                        d.getMonthValue() - 1,
                        d.getDayOfMonth())
                    .show()),
        "calendar_days");
  }

  void time(LinearLayout l, JSONObject o, String k, String label) {
    LocalTime t = timeOf(str(o, k));
    decorate(
        action(
            l,
            label + "   ·   " + t,
            () ->
                new TimePickerDialog(
                        this,
                        (a, h, j) -> {
                          put(o, k, LocalTime.of(h, j).toString());
                          changed();
                          redraw();
                        },
                        t.getHour(),
                        t.getMinute(),
                        false)
                    .show()),
        "clock");
  }

  LocalTime timeOf(String s) {
    try {
      return LocalTime.parse(s);
    } catch (Exception e) {
      return LocalTime.of(21, 0);
    }
  }

  void confirm(String title, String desc, Runnable r) {
    new AlertDialog.Builder(
            this,
            light
                ? android.R.style.Theme_Material_Light_Dialog_Alert
                : android.R.style.Theme_Material_Dialog_Alert)
        .setTitle(title)
        .setMessage(desc)
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Confirm", (d, i) -> r.run())
        .show();
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
  }

  String pretty(LocalDate d) {
    return d.format(DateTimeFormatter.ofPattern("MMM d, yyyy"));
  }

  LocalDate start() {
    return LocalDate.parse(str(m, "start"));
  }

  LocalDate end() {
    return str(m, "end").isEmpty() ? LocalDate.now() : LocalDate.parse(str(m, "end"));
  }

  void cancel() {
    if (advance != null) handler.removeCallbacks(advance);
    advance = null;
  }

  void push(Runnable r) {
    if (current != null) {
      Runnable old = current;
      int y = scroll == null ? 0 : scroll.getScrollY();
      history.push(
          () -> {
            current = old;
            old.run();
            restoreScroll(y);
          });
    }
    r.run();
  }

  void restoreScroll(int y) {
    ScrollView view = scroll;
    view.post(() -> view.scrollTo(0, y));
  }

  void redraw() {
    int y = scroll.getScrollY();
    current.run();
    restoreScroll(y);
  }

  public void onBackPressed() {
    cancel();
    save();
    if (m != null && current != null) sync(false);
    if (history.isEmpty()) {
      if (!tab.equals("Today") || !mainScreen) go("Today");
      else moveTaskToBack(true);
    } else history.pop().run();
  }

  void go(String name) {
    history.clear();
    tab = name;
    switch (name) {
      case "Calendar":
        calendar(LocalDate.now().isBefore(start()) ? start() : LocalDate.now(), "Month");
        break;
      case "Insights":
        insights(start(), end(), "");
        break;
      case "Moments":
        journal(obj());
        break;
      case "Trackers":
        trackers();
        break;
      case "Free days":
        passes(today);
        break;
      default:
        home();
    }
  }

  void page(String name, Runnable repeat, boolean dock) {
    current = repeat;
    mainScreen = dock || m == null && name.isEmpty();
    swipe = null;
    cancel();
    colors();
    if (body != null)
      getSystemService(InputMethodManager.class).hideSoftInputFromWindow(body.getWindowToken(), 0);
    shell = box(rail);
    shell.setBackgroundColor(bg);
    if (pinClosed || locking) shell.setVisibility(View.INVISIBLE);
    setContentView(shell);
    if (rail && dock) dock();
    scroll = new ScrollView(this);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setFillViewport(true);
    body = box(false);
    int gutter =
        Math.max(
            16,
            (getResources().getConfiguration().screenWidthDp - (rail && dock ? 100 : 0) - 610) / 2);
    body.setPadding(dp(gutter), dp(14), dp(gutter), dp(34));
    body.setFocusableInTouchMode(true);
    scroll.addView(body, new ScrollView.LayoutParams(F, W));
    shell.addView(scroll, new LinearLayout.LayoutParams(rail ? 0 : F, rail ? F : 0, 1));
    if (!rail && dock) dock();
    if (!name.isEmpty()) {
      LinearLayout top = row(body);
      if (!dock) glyph(top, "chevron_left", "Back", this::onBackPressed);
      flex(top, text(name, dock ? 26 : 19, ink, true));
      if (name.startsWith("Setup   ·   ")) {
        int i = root.optInt("step", 0);
        guide(top, steps[i], guides[i]);
      } else
        switch (name) {
          case "Goal":
            guide(
                top,
                name,
                "Enter a short category name such as Nutrition.",
                "Keep individual leaves card schedules alone. Choose a shared schedule to change"
                    + " every card in the goal.");
            break;
          case "Edit card":
            guide(
                top,
                name,
                "Write the question and its goal. A short label helps you recognize it in reports.",
                "Choose an answer type, then set the successful answer or numerical target.",
                "Pick a schedule. Mandatory always counts, Required follows the mission score and"
                    + " Optional is for reflection.",
                "Under On free days, choose Always required to keep the rule or Waive for an"
                    + " eligible exception.");
            break;
          case "Allowance group":
            guide(
                top,
                name,
                "Name the allowance, for example Flexible meals.",
                "Generate periods for a regular schedule or add individual periods. Check the"
                    + " start, end and number allowed in each.",
                "For days that expire, keep carry and borrow off. Assign eligible cards in"
                    + " Questions.");
            break;
          case "Edit tracker":
            guide(
                top,
                name,
                "Name the measurement and enter its unit. Baseline is your first reading.",
                "Set a target and direction. Decimal places controls precision.",
                "Choose how often to log a reading and optionally set a reminder.");
            break;
          case "Reminders":
            guide(top, name, guides[5]);
            break;
        }
      if (dock) {
        TextView badge = text("", 1, mint, false);
        badge.setCompoundDrawables(
            icon(
                name.equals("Calendar")
                    ? "calendar_days"
                    : name.equals("Moments") ? "notebook_pen" : "chart_no_axes_column",
                mint,
                22),
            null,
            null,
            null);
        pad(badge, 8, 8);
        badge.setBackground(shape(wash(), 13));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(W, W);
        gap.rightMargin = dp(12);
        top.addView(badge, 0, gap);
      }
      if (m != null && dock) glyph(top, "settings", "Settings", this::settings);
    }
    if (!reduce()) {
      body.setAlpha(.55f);
      body.setTranslationY(dp(6));
      body.animate().alpha(1).translationY(0).setDuration(150).start();
    }
  }

  void dock() {
    LinearLayout nav = box(!rail);
    nav.setGravity(Gravity.CENTER);
    nav.setBackgroundColor(surface);
    pad(nav, 3, 5);
    shell.addView(nav, rail ? dp(102) : F, rail ? F : W);
    JSONArray shortcuts = p.optJSONArray("dock");
    for (int i = 0; i < 5; i++) {
      String n =
          shortcuts != null && i != 0 && i != 2
              ? shortcuts.optString(i == 1 ? 0 : i - 2, labels[i])
              : labels[i];
      String graphic =
          n.equals("Trackers")
              ? "activity"
              : n.equals("Free days")
                  ? "ticket"
                  : navIcons[
                      Arrays.asList(labels).contains(n) ? Arrays.asList(labels).indexOf(n) : i];
      boolean plus = i == 2;
      boolean compact =
          !rail
              && (getResources().getConfiguration().fontScale * scale > 1.25
                  || getResources().getConfiguration().screenWidthDp < 345);
      LinearLayout v = box(false);
      v.setGravity(17);
      ImageView img = new ImageView(this);
      img.setImageDrawable(icon(graphic, plus ? bg : tab.equals(n) ? mint : subtle, 23));
      if (!plus && tab.equals(n)) img.setBackground(shape(wash(), 16));
      img.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
      img.setPadding(dp(12), dp(4), dp(12), dp(4));
      v.addView(img, dp(48), dp(32));
      if (!plus && !compact) {
        TextView title = text(n, 10, tab.equals(n) ? mint : subtle, true);
        title.setGravity(17);
        add(v, title, 4);
      }
      v.setContentDescription(n);
      v.setTooltipText(n);
      v.setSelected(tab.equals(n));
      v.setMinimumHeight(dp(60));
      click(
          v,
          () -> {
            if (plus) {
              if (sub(m, "days").has(today)) day(today);
              else check(today);
            } else go(n);
          });
      if (plus) {
        v.setBackground(shape(mint, 25));
        v.setMinimumHeight(dp(50));
        nav.addView(v, dp(50), dp(50));
      } else nav.addView(v, new LinearLayout.LayoutParams(rail ? F : 0, rail ? 0 : W, 1));
    }
  }

  void changed() {
    handler.removeCallbacks(flush);
    handler.postDelayed(flush, 230);
  }

  String read(int n) {
    return readState(db, n);
  }

  static String readState(SQLiteDatabase db, int n) {
    StringBuilder result = new StringBuilder();
    for (int i = 1; ; i += 100000)
      try (Cursor cursor =
          db.rawQuery(
              "SELECT substr(data,?,100000) FROM state WHERE id=?",
              new String[] {"" + i, "" + n})) {
        if (!cursor.moveToFirst() || cursor.getString(0).isEmpty()) break;
        result.append(cursor.getString(0));
      }
    return result.toString();
  }

  JSONObject unpack(String s) throws Exception {
    return parse(s.startsWith("M2.") ? Vault.open(s) : s);
  }

  boolean save() {
    handler.removeCallbacks(flush);
    if (!ready) return false;
    try {
      String encrypted = Vault.seal(root.toString());
      db.beginTransaction();
      try {
        if (sp.getLong("snapshot", 0) + 86400000L < System.currentTimeMillis()) {
          db.execSQL("INSERT OR REPLACE INTO state SELECT 3,data FROM state WHERE id=2");
          db.execSQL(
              "INSERT OR REPLACE INTO state SELECT 2,data FROM state WHERE id=1 AND data LIKE"
                  + " 'M2.%'");
          sp.edit().putLong("snapshot", System.currentTimeMillis()).apply();
        }
        db.execSQL("INSERT OR REPLACE INTO state VALUES(1,?)", new Object[] {encrypted});
        db.setTransactionSuccessful();
      } finally {
        db.endTransaction();
      }
      Widgets.refresh(this);
      return true;
    } catch (Exception ex) {
      toast("Could not save. Check free storage and try again.");
      return false;
    }
  }

  void backupSnapshot() {
    db.execSQL("INSERT OR REPLACE INTO state SELECT 4,data FROM state WHERE id=1");
  }

  void purge() {
    Daily.clear(this);
    db.execSQL("DELETE FROM state WHERE id>1");
    sp.edit().putLong("snapshot", System.currentTimeMillis()).apply();
  }

  void bind() {
    m = root.optJSONObject("m");
    p = m == null ? sub(root, "prefs") : sub(m, "prefs");
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    try (BufferedReader in =
        new BufferedReader(new InputStreamReader(getAssets().open("icons.txt")))) {
      List<String> ids = new ArrayList<>(Arrays.asList(glyphs));
      String line;
      while ((line = in.readLine()) != null)
        if (!Arrays.asList(glyphs).contains(line) || line.equals("book")) ids.add("lc_" + line);
      glyphs = ids.toArray(new String[0]);
    } catch (IOException ignored) {
    }
    regular =
        new Typeface.Builder(getAssets(), "Inter.ttf")
            .setFontVariationSettings("'wght' 420")
            .build();
    bold =
        new Typeface.Builder(getAssets(), "Manrope.ttf")
            .setFontVariationSettings("'wght' 740")
            .setWeight(740)
            .build();
    sp = getSharedPreferences("mission", 0);
    db = openOrCreateDatabase("daily", 0, null);
    db.execSQL("CREATE TABLE IF NOT EXISTS state(id INTEGER PRIMARY KEY,data TEXT)");
    try {
      String raw = read(1);
      root = raw.isEmpty() ? obj() : unpack(raw);
      ready = true;
    } catch (Exception e) {
      root = obj();
    }
    bind();
    if (m != null) {
      if (!p.has("scale")) put(p, "scale", "1");
      if (!p.has("theme")) put(p, "theme", "Midnight");
    }
    if (!ready) {
      page("Local recovery", this::recreate, false);
      small(body, "Unable to read the current database. Your data has not been replaced.");
      recovery();
      return;
    }
    route(getIntent());
    if (current == null) go("Today");
    if (m != null) sync(false);
    if (ready && m != null && sp.getBoolean(Daily.KEY, false)) {
      try {
        Daily.schedule(this, true);
      } catch (Exception e) {
        toast("Check daily backup settings");
      }
      new Thread(() -> Daily.backup(getApplicationContext(), false)).start();
    }
  }

  void route(Intent intent) {
    String route = intent.getStringExtra("date");
    if (m == null || route == null) return;
    if (route.equals("widget-settings")) {
      go("Today");
      push(this::widgetSettings);
    } else if (route.equals("widget-home")) go("Today");
    else if (route.equals("widget-check")) {
      go("Today");
      if (active(m, today)) {
        if (sub(m, "days").has(today)) day(today);
        else check(today);
      }
    } else if (Arrays.asList(Widgets.links).contains(route)) go(route);
    else if (route.equals("group")) {
      go("Today");
      String[] due = sp.getString("deliveredGroup", "daily").split(",");
      choose(
          "Reminders",
          due,
          name -> route(new Intent().putExtra("date", name.equals("daily") ? today : name)));
    } else if (route.equals("tracker")) go("Trackers");
    else if (route.equals("pass")) go("Free days");
    else if (route.equals("review")) review(LocalDate.now(), "Month");
    else if (route.equals("backup")) settings();
    else if (route.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
      try {
        LocalDate.parse(route);
        if (active(m, route)) {
          if (sub(m, "days").has(route)) day(route);
          else check(route);
        }
      } catch (Exception ignored) {
      }
  }

  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    route(i);
  }

  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    if (current != null) redraw();
  }

  protected void onStart() {
    super.onStart();
    if (sp.getBoolean("lock", false) && !locking) {
      getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
      Intent i =
          getSystemService(KeyguardManager.class)
              .createConfirmDeviceCredentialIntent("Habit Harvest", "Unlock your journal");
      if (i != null) {
        locking = true;
        shell.setVisibility(View.INVISIBLE);
        startActivityForResult(i, 3);
      } else if (sp.contains("pin")) gate();
      else shell.setVisibility(View.VISIBLE);
    } else if (!locking) gate();
  }

  protected void onStop() {
    if (panel != null) panel.dismiss();
    if (sp.getBoolean("lock", false) || sp.contains("pin")) shell.setVisibility(View.INVISIBLE);
    if (sp.contains("pin")) pinClosed = true;
    if (pinDialog != null) {
      pinEpoch++;
      pinDialog.dismiss();
      pinDialog = null;
    }
    super.onStop();
  }

  protected void onPause() {
    paused = true;
    cancel();
    save();
    super.onPause();
  }

  protected void onResume() {
    super.onResume();
    paused = false;
    roll();
  }

  Runnable midnight = () -> roll();

  void roll() {
    handler.removeCallbacks(midnight);
    String date = LocalDate.now().toString();
    if (!date.equals(today)) {
      Widgets.refresh(this);
      today = date;
      go("Today");
      toast("New day. Earlier drafts are in Calendar.");
      sync(false);
    }
    handler.postDelayed(midnight, 30000);
  }

  protected void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    db.close();
    super.onDestroy();
  }

  void sync(boolean ask) {
    if (m == null) {
      sp.edit().remove("config").remove("snooze").apply();
      Alarm.plan(this);
      return;
    }
    JSONObject config =
        copy(
            subset(
                p,
                "notify time days follow snooze review opening backup quiet quietStart quietEnd"));
    put(config, "start", str(m, "start"));
    put(config, "end", str(m, "end"));
    put(config, "done", new JSONArray(keys(sub(m, "days"))));
    boolean enabled = yes(p, "notify") || yes(p, "opening") || yes(p, "review") || yes(p, "backup");
    for (JSONObject x : list(m, "trackers"))
      if (!str(x, "time").isEmpty()) {
        arr(config, "trackers").put(subset(x, "time schedule"));
        enabled = true;
      }
    for (JSONObject group : pools(m))
      for (JSONObject x : list(group, "periods")) arr(config, "periods").put(str(x, "start"));
    for (JSONObject q : list(m, "qs"))
      arr(config, "qs").put(subset(q, "schedule day interval dates week"));
    sp.edit().putString("config", config.toString()).commit();
    if (ask
        && enabled
        && Build.VERSION.SDK_INT >= 33
        && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
      requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 5);
    Alarm.plan(this);
  }

  public void onRequestPermissionsResult(int code, String[] names, int[] results) {
    super.onRequestPermissionsResult(code, names, results);
    if (code == 5 && ready) {
      sync(false);
      redraw();
    }
  }

  void welcome() {
    page("", this::welcome, false);
    LinearLayout brand = row(body);
    TextView logo = text("  HABIT HARVEST", 15, mint, true);
    logo.setCompoundDrawables(icon("leaf", mint, 30), null, null, null);
    flex(brand, logo);
    guide(
        brand,
        "Start a mission",
        "Tap Create my mission for a blank plan, or choose a template to customize.",
        "Follow seven steps. Tap the question mark on any page for help.",
        "Review your plan before starting.");
    LinearLayout h = card(body);
    h.setBackground(shape(light ? 0xffd2f5e7 : 0xff153730, 26));
    pad(h, 23, 22);
    add(h, text("One day\nat a time.", 39, ink, true), 5);
    small(h, "Build a routine and remember the moments behind it.");
    LinearLayout dots = row(h);
    for (int i = 0; i < 14; i++) {
      TextView v = text("", 1, ink, false);
      v.setMinHeight(dp(9));
      v.setBackground(shape(i < 8 ? mint : line, 5));
      flex(dots, v);
    }
    if (root.has("setup")) primary(body, "Continue setup", () -> builder(root.optInt("step")));
    primary(body, "Create my mission", () -> setup(""));
    tag(body, "Editable templates");
    item(
        body,
        "mountain",
        "Discipline 2027",
        "6 commitments · 5 food passes",
        () -> setup("Discipline 2027"));
    LinearLayout templates = row(body);
    flex(templates, btn("Study", () -> setup("Study")));
    flex(templates, btn("Tracking", () -> setup("Tracking")));
    action(
        body,
        "Try a practice week",
        () -> {
          put(root, "m", create("Practice week", LocalDate.now()));
          bind();
          save();
          go("Today");
        });
    link(body, "Import or restore", this::importFile);
    archives();
  }

  void archives() {
    for (JSONObject x : list(root, "archives"))
      item(
          body,
          "book",
          str(x, "name"),
          "Archived · " + sub(x, "days").length() + " days",
          () ->
              choose(
                  "Archived mission",
                  new String[] {"Reopen", "Duplicate settings"},
                  v -> {
                    if (v.startsWith("Duplicate")) {
                      put(root, "setup", put(template(x), "id", id()));
                      builder(0);
                    } else {
                      JSONArray a = arr(root, "archives");
                      for (int i = 0; i < a.length(); i++) if (a.opt(i) == x) a.remove(i);
                      put(root, "m", x);
                      bind();
                      save();
                      sync(true);
                      go("Today");
                    }
                  }));
  }

  void home() {
    if (m == null) {
      welcome();
      return;
    }
    page("", this::home, true);
    LinearLayout header = row(body);
    TextView brand = text("  HABIT HARVEST", 14, mint, true);
    brand.setCompoundDrawables(icon(str(m, "icon"), iconTint(m), 25), null, null, null);
    flex(header, brand);
    glyph(header, "settings", "Settings", this::settings);
    glyph(header, "menu", "More", () -> push(this::menu));
    if (yes(m, "practice"))
      link(
          body,
          "End practice · Return to setup",
          () ->
              confirm(
                  "End practice?",
                  "Only practice data will be cleared.",
                  () -> {
                    root.remove("m");
                    bind();
                    purge();
                    save();
                    sync(false);
                    go("Today");
                  }));
    LocalDate now = LocalDate.now();
    boolean before = now.isBefore(start()), after = now.isAfter(end());
    small(body, now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d")));
    title(body, str(m, "name"));
    int n = (int) DAYS.between(start(), now) + 1, total = (int) DAYS.between(start(), end()) + 1;
    LinearLayout hero = card(body);
    hero.setBackground(
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR, new int[] {mint & 0xffffff | 0x38000000, surface}));
    ((GradientDrawable) hero.getBackground()).setCornerRadius(dp(24));
    LinearLayout hr = row(hero), words = box(false);
    flex(hr, words);
    tag(words, before ? "Starts in" : after ? "Completed" : "Mission day");
    add(
        words,
        text(String.format(Locale.US, "%03d", before ? 1 - n : Math.min(n, total)), 46, ink, true),
        2);
    small(
        words,
        before
            ? pretty(start())
            : after
                ? pretty(end())
                : str(m, "end").isEmpty() ? "Ongoing" : (total - n) + " days remaining");
    Stats st = stats(m, start(), now, "");
    float ratio =
        before
            ? 0
            : str(m, "end").isEmpty()
                ? st.won / (float) Math.max(1, st.total)
                : Math.min(n, total) / (float) total;
    View ring =
        new View(this) {
          protected void onDraw(Canvas c) {
            Paint a = new Paint(1);
            a.setStyle(Paint.Style.STROKE);
            a.setStrokeCap(Paint.Cap.ROUND);
            a.setStrokeWidth(dp(2));
            a.setColor(subtle);
            for (int j = 0; j < 36; j++) {
              c.drawLine(getWidth() / 2f, 0, getWidth() / 2f, dp(3), a);
              c.rotate(10, getWidth() / 2f, getHeight() / 2f);
            }
            a.setStrokeWidth(dp(6));
            a.setColor((mint & 0xffffff) | 0x28000000);
            float r = getWidth() / 2f;
            c.drawCircle(r, r, r - dp(8), a);
            a.setColor(mint);
            c.drawArc(dp(8), dp(8), 2 * r - dp(8), 2 * r - dp(8), -90, 360 * ratio, false, a);
            a.setStyle(Paint.Style.FILL);
            a.setTypeface(bold);
            a.setTextAlign(Paint.Align.CENTER);
            a.setTextSize(dp(20));
            a.setColor(ink);
            c.drawText(Math.round(ratio * 100) + "%", r, r + dp(7), a);
          }
        };
    hr.addView(ring, dp(96), dp(96));
    ring.setContentDescription(Math.round(ratio * 100) + " percent");
    click(hero, () -> go("Calendar"));
    LinearLayout days = row(hero);
    days.setTag("home-week");
    days.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
    LocalDate monday = homeMonday(now);
    for (int i = 0; i < 7; i++) {
      LocalDate date = monday.plusDays(i);
      String d = date.toString();
      TextView t =
          text(
              date.format(DateTimeFormatter.ofPattern("EEEEE")),
              12,
              d.equals(today) ? bg : ink,
              true);
      t.setGravity(17);
      t.setMinHeight(dp(31));
      t.setTag(d);
      t.setSelected(d.equals(today));
      t.setContentDescription(date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy")));
      t.setBackground(
          shape(
              d.equals(today)
                  ? mint
                  : outcome(m, d, "") == 1 ? (mint & 0xffffff) | 0x44000000 : 0x112e9887,
              10));
      flex(days, t);
    }
    LinearLayout top = row(body);
    metric(top, "Day streak", "" + st.run);
    metric(top, "Consistency", st.rate());
    if (before) primary(body, "Preview calendar", () -> go("Calendar"));
    else if (after) primary(body, "Mission recap", () -> push(() -> recap(0)));
    else {
      boolean logged = sub(m, "days").has(today);
      LinearLayout l = row(body);
      flex(l, text(logged ? "Day recorded" : "Daily check-in", 19, ink, true));
      link(l, "＋ Quick note", () -> note(today, null, null, null));
      List<JSONObject> qs = cards(m, today, false);
      if (!logged) {
        LinearLayout z = row(body);
        for (int i = 0; i < Math.min(qs.size(), 6); i++) {
          JSONObject q = qs.get(i);
          TextView t = text("", 1, mint, false);
          t.setCompoundDrawables(
              icon(str(look(q), "icon"), iconTint(look(q)), 19), null, null, null);
          flex(z, t);
        }
        small(z, qs.isEmpty() ? "Nothing due" : qs.size() + " cards");
      }
      if (logged || !qs.isEmpty())
        primary(
            body,
            logged
                ? "View record"
                : sub(m, "drafts").has(today) ? "Resume check-in" : "Start check-in",
            () -> {
              if (logged) day(today);
              else check(today);
            });
    }
    if (m.has("writing"))
      action(body, "Resume unsaved note", () -> editor(sub(m, "writing"), null));
    for (String widget : widgets()) {
      int firstWidgetView = body.getChildCount();
      switch (widget) {
        case "Free days":
          for (JSONObject pool : pools(m))
            if (!list(pool, "periods").isEmpty())
              item(
                  body,
                  "ticket",
                  str(pool, "passName"),
                  sub(pool, "uses").has(today)
                      ? "Active today"
                      : source(pool, today) != null ? "Available today" : "View periods",
                  () -> passes(today));
          break;
        case "Trackers":
          for (JSONObject tr : list(m, "trackers"))
            item(body, "activity", str(tr, "name"), latest(tr), () -> trackerView(tr, 0));
          break;
        case "Moments":
          if (!str(p, "resurface").isEmpty() && !str(p, "resurface").equals("Off"))
            for (JSONObject x : sorted("moments"))
              if (!yes(x, "private")
                  && (!str(p, "resurface").equals("Starred") || yes(x, "star"))
                  && (!str(p, "resurface").equals("Wins")
                      || outcome(m, str(x, "d"), str(x, "qid")) == 1)) {
                head(body, "Worth remembering");
                moment(body, x);
                break;
              }
          break;
        case "My pledge":
          if (!str(m, "pledge").isEmpty()) label(card(body), str(m, "pledge"));
          break;
        case "Question streaks":
          for (JSONObject q : list(rules(m, today), "qs"))
            if (yes(q, "streak"))
              item(
                  body,
                  q,
                  str(q, "label"),
                  stats(m, start(), now, uid(q)).run + " consecutive days",
                  () -> push(() -> insights(start(), now, uid(q))));
          break;
        case "Milestones":
          item(
              body,
              "star",
              "Milestones",
              st.won + " successful days · " + st.best + " best streak",
              () -> go("Insights"));
          break;
        case "Reviews":
          item(
              body,
              "book",
              "Reviews",
              "Monthly, quarterly and mission",
              () -> review(now, "Month"));
          break;
        case "Calm mode":
          item(body, "wind", "Calm mode", "Take a quiet minute", () -> push(() -> calm(60)));
          break;
      }
      String size = sub(p, "sizes").optString(widget, "Standard");
      if (!size.equals("Standard")) {
        boolean tight = size.equals("Compact");
        for (int j = firstWidgetView; j < body.getChildCount(); j++) {
          View view = body.getChildAt(j);
          if (view instanceof LinearLayout) {
            pad(view, tight ? 12 : 20, tight ? 6 : 22);
            view.setMinimumHeight(dp(tight ? 48 : 84));
          }
        }
      }
    }
  }

  String[] widgetOptions = {
    "Free days",
    "Trackers",
    "Moments",
    "Calm mode",
    "My pledge",
    "Reviews",
    "Question streaks",
    "Milestones"
  };

  List<String> widgets() {
    JSONArray a = p.optJSONArray("widgets");
    List<String> result = new ArrayList<>();
    if (a == null) return Arrays.asList(widgetOptions).subList(0, 6);
    for (int i = 0; i < a.length(); i++) result.add(a.optString(i));
    return result;
  }

  void metric(LinearLayout r, String label, String value) {
    LinearLayout v = box(false);
    pad(v, 12, 12);
    v.setBackground(shape(surface, 16));
    TextView symbol = text("", 1, mint, false);
    symbol.setCompoundDrawables(
        icon(
            label.toLowerCase(Locale.ROOT).contains("streak")
                ? "flame"
                : label.contains("%") ? "target" : "chart_no_axes_column",
            mint,
            18),
        null,
        null,
        null);
    add(v, symbol, 0);
    add(v, text(value, 23, ink, true), 0);
    small(v, label);
    flex(r, v);
    click(v, () -> go("Insights"));
  }

  void menu() {
    page("Mission menu", this::menu, false);
    for (String s : new String[] {"Calendar", "Moments", "Insights", "Trackers", "Free days"})
      item(body, symbol(s), s, "", () -> go(s));
    item(body, "notebook_pen", "Reviews", "", () -> review(LocalDate.now(), "Month"));
    item(body, "feather", "Calm mode", "", () -> push(() -> calm(60)));
    item(body, "settings", "Settings", "", this::settings);
    head(body, "Your commitments");
    label(body, str(m, "why"));
    for (JSONObject q : list(rules(m, today), "qs")) {
      LinearLayout l = card(body);
      label(l, str(q, "label"));
      small(l, str(q, "goal") + " · " + str(q, "schedule") + " · " + str(q, "condition"));
      if (!str(q, "description").isEmpty()) label(l, str(q, "description"));
    }
  }

  void setup(String name) {
    JSONObject n = create(name, LocalDate.now());
    put(root, "setup", n);
    if (name.isEmpty()) arr(n, "qs").put(question("General", "", "target", "Always required"));
    builder(0);
  }

  void configure(int i) {
    put(root, "setup", copy(m));
    put(sub(root, "setup"), "effective", LocalDate.now().plusDays(1).toString());
    builder(i);
  }

  String[] steps = {
    "Mission", "Goals", "Questions", "Rules & free days", "Trackers", "Routine", "Review"
  };

  void builder(int step) {
    push(() -> setupPage(step));
  }

  final String[] setupIcons = {"flag", "target", "list", "ticket", "activity", "clock", "check"};
  final String[][] guides = {
    {
      "Give your mission a name and choose its dates.",
      "Tap Mission icon to pick a symbol. Try a name like A calmer year.",
      "For a new mission, set Start first. Choose a duration or tap End for a specific date.",
      "Write a reason you can return to on difficult days. Tap Continue."
    },
    {
      "A goal groups related questions.",
      "Tap General to rename it, for example to Calm. Keep individual schedules for now if you’re"
          + " unsure.",
      "Add goal creates a blank question in that group. You’ll fill it in on the next page."
    },
    {
      "Open each card to write your daily question.",
      "Tap New question and enter a prompt like Did I stay calm? Choose Yes / No and set Yes as"
          + " success.",
      "Pick a schedule and scoring rule. Use Always required for rules that still apply on free"
          + " days.",
      "Return here and repeat for every blank card. Use Add question for another habit."
    },
    {
      "Choose how a day counts as successful.",
      "Strict requires every scored card. Minimum count uses a number. Percentage and Weighted use"
          + " a percent. Tracking only skips scoring.",
      "Mandatory misses override thresholds. Optional cards don’t count.",
      "Open an allowance group to set dates and limits. In Questions, choose Waive only for"
          + " eligible cards. Leave alcohol Always required."
    },
    {
      "Optional • Track measurements over time.",
      "Tap Add tracker for a number such as waist size. Set a unit, baseline and target.",
      "Pick how often you’ll record it. Skip this step with Continue if questions are enough."
    },
    {
      "Choose when to check in and how cards advance.",
      "Turn on Daily check-in, tap the time and choose the weekdays. For a nightly reminder, select"
          + " all seven days and 21:00.",
      "Set quiet hours and follow-ups. Choose 0 for manual advance if you like to write notes.",
      "Allow notifications when Android asks."
    },
    {
      "Check your plan before saving.",
      "Tap a question to edit it. Use the edit links below to revisit any step.",
      "Add an optional pledge. For edits, choose when the new questions take effect.",
      "Tap Start mission or Save changes when ready."
    }
  };

  void guide(LinearLayout top, String name, String... tips) {
    TextView help =
        glyph(
            top,
            "help",
            "Help with " + name,
            () -> {
              LinearLayout content = panel(name);
              Dialog dlg = panel;
              for (int i = 0; i < tips.length; i++) {
                LinearLayout r = row(content);
                r.setGravity(Gravity.TOP);
                pad(r, 0, 4);
                TextView index = text("" + (i + 1), 14, mint, true);
                index.setGravity(17);
                index.setBackground(shape(wash(), 16));
                r.addView(index, dp(32), dp(32));
                TextView line = text(tips[i], 15, ink, false);
                pad(line, 4, 4);
                flex(r, line);
              }
              primary(content, "Got it", dlg::dismiss);
            });
    help.setTag("help");
    help.setTooltipText("How this works");
  }

  void setupPage(int step) {
    JSONObject n = sub(root, "setup");
    put(root, "step", step);
    changed();
    page("Setup   ·   " + (step + 1) + " / 7", () -> setupPage(step), false);
    LinearLayout progress = row(body);
    for (int i = 0; i < steps.length; i++) {

      View bar = new View(this);
      bar.setBackground(shape(i <= step ? mint : line, 3));
      flex(progress, bar);
      bar.getLayoutParams().height = dp(4);
    }
    TextView heading = title(body, steps[step]);
    heading.setCompoundDrawables(
        step == 0 ? icon(str(n, "icon"), iconTint(n), 26) : icon(setupIcons[step], mint, 26),
        null,
        null,
        null);
    heading.setCompoundDrawablePadding(dp(12));
    small(body, guides[step][0]);
    JSONObject pref = sub(n, "prefs");
    switch (step) {
      case 0:
        field(body, n, "name", "Mission name");
        select(body, n, "icon", "Mission icon", glyphs);
        select(body, n, "color", "Icon color", palette);
        styleSave(n, m);
        if (m == null) {
          date(body, "Start", LocalDate.parse(str(n, "start")), v -> put(n, "start", v.toString()));
          action(
              body,
              "Choose duration",
              () ->
                  choose(
                      "Duration",
                      new String[] {
                        "7 days",
                        "21 days",
                        "30 days",
                        "60 days",
                        "90 days",
                        "6 months",
                        "1 year",
                        "Ongoing"
                      },
                      s -> {
                        LocalDate a = LocalDate.parse(str(n, "start"));
                        put(
                            n,
                            "end",
                            s.equals("Ongoing")
                                ? ""
                                : (s.equals("1 year")
                                        ? a.plusYears(1)
                                        : s.equals("6 months")
                                            ? a.plusMonths(6)
                                            : a.plusDays(Integer.parseInt(s.split(" ")[0])))
                                    .minusDays(1)
                                    .toString());
                        redraw();
                      }));
        }
        date(
            body,
            str(n, "end").isEmpty() ? "Set end · ongoing" : "End",
            LocalDate.parse(str(n, "end").isEmpty() ? str(n, "start") : str(n, "end")),
            v -> put(n, "end", v.toString()));
        field(body, n, "why", "Why does this matter?");
        break;
      case 1:
        small(body, "Tap a goal to rename it or set a schedule.");
        Set<String> groups = new LinkedHashSet<>();
        for (JSONObject q : list(n, "qs")) groups.add(str(q, "goal"));
        for (String g : groups) item(body, "target", g, "Edit category", () -> goal(n, g));
        action(
            body,
            "＋ Add goal",
            () ->
                prompt(
                    "Goal name",
                    "",
                    v -> {
                      if (!v.trim().isEmpty()) {
                        arr(n, "qs").put(question(v, "", "flag", "Always required"));
                        changed();
                        redraw();
                      }
                    }));
        break;
      case 2:
        for (JSONObject q : list(n, "qs"))
          item(
              body,
              q,
              str(q, "label").isEmpty() ? "New question" : str(q, "label"),
              str(q, "goal") + " · " + str(q, "schedule"),
              () -> questionPage(n, q));
        action(
            body,
            "＋ Add question",
            () -> {
              JSONObject q = question("General", "", "target", "Always required");
              arr(n, "qs").put(q);
              questionPage(n, q);
            });
        break;
      case 3:
        select(
            body,
            n,
            "mode",
            "Scoring",
            "Strict",
            "Minimum count",
            "Percentage",
            "Weighted",
            "Tracking only");
        if (!Arrays.asList("Strict", "Tracking only").contains(str(n, "mode")))
          number(body, n, "threshold", "Threshold · count or percent");
        small(body, "Mandatory misses override thresholds. Optional responses are excluded.");
        toggle(body, n, "preserve", "Keep streak on successful free days");
        head(body, "Allowance groups");
        small(
            body,
            "Use separate groups for independent exceptions. A card can belong to one group.");
        for (JSONObject g : pools(n))
          item(
              body,
              "ticket",
              str(g, "passName"),
              list(g, "periods").size() + " periods",
              () -> poolPage(n, g));
        action(
            body,
            "＋ Add allowance group",
            () -> {
              JSONObject g = obj("id", id(), "passName", "Additional pass");
              arr(n, "pools").put(g);
              poolPage(n, g);
            });
        break;
      case 4:
        for (JSONObject t : list(n, "trackers"))
          item(body, "activity", str(t, "name"), str(t, "schedule"), () -> trackerEdit(n, t));
        action(
            body,
            "＋ Add tracker",
            () -> {
              JSONObject t = tracker("", "kg", "Weekly");
              arr(n, "trackers").put(t);
              trackerEdit(n, t);
            });
        break;
      case 5:
        routine(pref);
        break;
      case 6:
        head(body, str(n, "name"));
        small(
            body, str(n, "start") + " — " + (str(n, "end").isEmpty() ? "Ongoing" : str(n, "end")));
        for (JSONObject q : list(n, "qs"))
          item(
              body,
              q,
              str(q, "label"),
              str(q, "schedule") + " · " + str(q, "exception"),
              () -> questionPage(n, q));
        field(body, n, "pledge", "Personal pledge");
        if (m != null)
          date(
              body,
              "Apply questions from",
              LocalDate.parse(str(n, "effective")),
              v -> put(n, "effective", v.toString()));
        for (int i = 0; i < 6; i++) {
          int j = i;
          item(body, setupIcons[i], steps[i], "", () -> builder(j));
        }
    }
    primary(
        body,
        step == 6 ? (m == null ? "Start mission" : "Save changes") : "Continue",
        () -> {
          try {
            if (step == 0) require(!str(n, "name").trim().isEmpty(), "Enter your mission name");
            if (step == 2)
              for (JSONObject q : list(n, "qs"))
                require(!str(q, "label").trim().isEmpty(), "Open each card and enter its question");
            if (step < 6) {
              builder(step + 1);
              return;
            }
            validate(n);
            String effective = m == null ? str(n, "start") : str(n, "effective");
            if (m != null) {
              require(effective.compareTo(today) >= 0, "Choose today or later");
              if (str(m, "start").compareTo(today) > 0) effective = str(m, "start");
              JSONArray versions = arr(n, "versions");
              if (versions.length() == 0) versions.put(snapshot(m, str(m, "start")));
              for (int i = versions.length() - 1; i >= 0; i--)
                if (str(versions.optJSONObject(i), "from").compareTo(effective) >= 0)
                  versions.remove(i);
              arr(n, "audit")
                  .put(
                      obj(
                          "at",
                          System.currentTimeMillis(),
                          "action",
                          "Rules effective " + effective));
            }
            arr(n, "versions").put(snapshot(n, effective));
            put(root, "m", n);
            root.remove("setup");
            bind();
            if (save()) {
              sync(true);
              go("Today");
            }
          } catch (Exception e) {
            toast(e.getMessage());
          }
        });
    if (m != null)
      link(
          body,
          "Discard changes",
          () -> {
            root.remove("setup");
            save();
            go("Today");
          });
  }

  void prompt(String title, String value, Consumer<String> done) {
    EditText e = new EditText(this);
    e.setText(value);
    e.setSelectAllOnFocus(true);
    new AlertDialog.Builder(this)
        .setTitle(title)
        .setView(e)
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Save", (d, i) -> done.accept(e.getText().toString()))
        .show();
  }

  void goal(JSONObject n, String g) {
    JSONObject config = obj("name", g, "schedule", "Keep individual");
    push(
        () -> {
          page("Goal", current, false);
          field(body, config, "name", "Name");
          select(
              body,
              config,
              "schedule",
              "Apply schedule",
              "Keep individual",
              "Daily",
              "Weekdays",
              "Weekends");
          primary(
              body,
              "Apply",
              () -> {
                for (JSONObject q : list(n, "qs"))
                  if (str(q, "goal").equals(g)) {
                    put(q, "goal", str(config, "name"));
                    if (!str(config, "schedule").startsWith("Keep"))
                      put(q, "schedule", str(config, "schedule"));
                  }
                onBackPressed();
              });
        });
  }

  void order(JSONObject n, String k, JSONObject q) {
    List<JSONObject> items = list(n, k);
    int i = items.indexOf(q);
    LinearLayout r = row(body);
    if (i > 0)
      flex(
          r,
          btn(
              "Move up",
              () -> {
                Collections.swap(items, i, i - 1);
                put(n, k, new JSONArray(items));
                onBackPressed();
              }));
    if (i + 1 < items.size())
      flex(
          r,
          btn(
              "Move down",
              () -> {
                Collections.swap(items, i, i + 1);
                put(n, k, new JSONArray(items));
                onBackPressed();
              }));
    action(
        body,
        "Duplicate",
        () -> {
          arr(n, k).put(put(copy(q), "id", id()));
          onBackPressed();
        });
    link(
        body,
        "Remove",
        () ->
            confirm(
                "Remove item?",
                "Past records retain their original details.",
                () -> {
                  arr(n, k).remove(i);
                  onBackPressed();
                }));
  }

  void week(JSONObject o, String k) {
    LinearLayout l = row(body);
    for (int i = 0; i < 7; i++) {
      String j = "" + i;
      boolean on = str(o, k).contains(j);
      TextView t =
          btn(
              "SMTWTFS".substring(i, i + 1),
              () -> {
                put(o, k, on ? str(o, k).replace(j, "") : str(o, k) + j);
                changed();
                redraw();
              });
      t.setContentDescription(DayOfWeek.of(i == 0 ? 7 : i).name() + (on ? " selected" : " off"));
      pad(t, 0, 0);
      if (on) {
        t.setBackground(shape(mint, 12));
        t.setTextColor(bg);
      }
      flex(l, t);
    }
  }

  void questionPage(JSONObject n, JSONObject q) {
    push(() -> drawQuestion(n, q));
  }

  void styleSave(JSONObject draft, JSONObject original) {
    if (original == null
        || str(original, "icon").equals(str(draft, "icon"))
            && str(original, "color").equals(str(draft, "color"))) return;
    action(
        body,
        "Apply icon and color now",
        () -> {
          put(original, "icon", str(draft, "icon"));
          if (draft.has("color")) put(original, "color", str(draft, "color"));
          audit("Updated icon and color · " + (original == m ? "Mission" : str(original, "label")));
          if (save()) {
            toast("Appearance saved");
            redraw();
          }
        });
  }

  JSONObject look(JSONObject q) {
    JSONObject live = m == null ? null : find(m, "qs", uid(q));
    return live == null ? q : live;
  }

  void drawQuestion(JSONObject n, JSONObject q) {
    page("Edit card", () -> drawQuestion(n, q), false);
    field(body, q, "label", "Question");
    field(body, q, "short", "Short label");
    field(body, q, "goal", "Goal");
    field(body, q, "description", "Definition");
    select(body, q, "icon", "Icon", glyphs);
    select(body, q, "color", "Icon color", palette);
    styleSave(q, m == null ? null : find(m, "qs", uid(q)));
    String type = str(q, "type");
    action(
        body,
        "Answer   ·   " + type + "   ▾",
        () ->
            choose(
                "Answer type",
                new String[] {"Yes / No", "Number", "Duration", "Rating", "Choice", "Text"},
                v -> {
                  put(q, "type", v);
                  put(
                      q,
                      "condition",
                      v.equals("Yes / No") ? "Yes" : v.equals("Choice") ? "Good" : "At least");
                  changed();
                  redraw();
                }));
    if (type.equals("Yes / No")) select(body, q, "condition", "Success", "Yes", "No");
    else if (type.equals("Choice")) {
      field(body, q, "choices", "Choices separated by commas");
      field(body, q, "condition", "Successful choices");
      toggle(body, q, "multi", "Allow multiple selections");
      small(body, "For multiple selections, every selected answer must be in the successful set.");
    } else if (!type.equals("Text")) {
      select(body, q, "condition", "Condition", "At least", "At most", "Equal", "Range");
      number(body, q, "target", "Target");
      if (str(q, "condition").equals("Range")) number(body, q, "max", "Maximum");
      field(body, q, "unit", "Unit");
    }
    select(body, q, "role", "Scoring", "Required", "Mandatory", "Optional");
    number(body, q, "weight", "Weight");
    select(
        body,
        q,
        "schedule",
        "Schedule",
        "Daily",
        "Weekdays",
        "Weekends",
        "Selected days",
        "Weekly",
        "Monthly",
        "Every N days",
        "Specific dates");
    switch (str(q, "schedule")) {
      case "Selected days":
        week(q, "week");
        break;
      case "Weekly":
        number(body, q, "day", "Weekday · Sunday 0 to Saturday 6");
        break;
      case "Monthly":
        number(body, q, "day", "Day of month");
        break;
      case "Every N days":
        number(body, q, "interval", "Interval");
        break;
      case "Specific dates":
        field(body, q, "dates", "Dates · YYYY-MM-DD, comma separated");
        break;
    }
    poolChoice(n, q);
    toggle(body, q, "notes", "Allow notes");
    toggle(body, q, "streak", "Show streak");
    primary(body, "Done", this::onBackPressed);
    order(n, "qs", q);
  }

  void poolChoice(JSONObject n, JSONObject q) {
    List<JSONObject> groups = pools(n);
    JSONObject g = str(q, "pool").isEmpty() ? n : find(n, "pools", str(q, "pool"));
    if (groups.size() > 1)
      action(
          body,
          "Group   ·   " + str(g, "passName"),
          () ->
              choose(
                  "Allowance group",
                  groups.stream().map(x -> str(x, "passName")).toArray(String[]::new),
                  s -> {
                    for (JSONObject x : groups)
                      if (str(x, "passName").equals(s)) put(q, "pool", poolId(n, x));
                    redraw();
                  }));
    select(
        body,
        q,
        "exception",
        "On free days",
        "Always required",
        "Waive",
        "Track only",
        "Replace",
        "Change target");
    if (str(q, "exception").equals("Replace"))
      field(body, q, "alternate", "Alternate yes/no question");
    if (str(q, "exception").equals("Change target"))
      number(body, q, "freeTarget", "Alternate target");
  }

  void poolPage(JSONObject n, JSONObject g) {
    push(() -> drawPool(n, g));
  }

  void drawPool(JSONObject n, JSONObject g) {
    page("Allowance group", () -> drawPool(n, g), false);
    field(body, g, "passName", "Name");
    toggle(body, g, "carry", "Carry forward once");
    toggle(body, g, "borrow", "Borrow from next period");
    if (sub(g, "uses").length() == 0)
      action(
          body,
          "Generate periods",
          () ->
              choose(
                  "Replace periods",
                  new String[] {"Weekly", "Monthly", "Quarterly", "Fixed"},
                  s -> {
                    LocalDate d = LocalDate.parse(str(n, "start")),
                        last =
                            str(n, "end").isEmpty()
                                ? d.plusYears(1).minusDays(1)
                                : LocalDate.parse(str(n, "end"));
                    JSONArray a = new JSONArray();
                    while (!d.isAfter(last) && a.length() < 520) {
                      LocalDate b =
                          s.equals("Weekly")
                              ? d.plusDays(6)
                              : s.equals("Monthly")
                                  ? d.withDayOfMonth(d.lengthOfMonth())
                                  : s.equals("Quarterly")
                                      ? d.withDayOfMonth(1)
                                          .plusMonths(3 - (d.getMonthValue() - 1) % 3)
                                          .minusDays(1)
                                      : last;
                      a.put(period(d, b.isAfter(last) ? last : b, 1));
                      d = b.plusDays(1);
                    }
                    put(g, "periods", a);
                    changed();
                    redraw();
                  }));
    List<JSONObject> ps = list(g, "periods");
    for (JSONObject x : ps) {
      LinearLayout l = card(body);
      date(l, "From", LocalDate.parse(str(x, "start")), v -> put(x, "start", v.toString()));
      date(l, "Until", LocalDate.parse(str(x, "end")), v -> put(x, "end", v.toString()));
      number(l, x, "quota", "Allowances");
      if (left(g, x) == x.optInt("quota"))
        link(
            l,
            "Remove period",
            () -> {
              arr(g, "periods").remove(ps.indexOf(x));
              changed();
              redraw();
            });
    }
    action(
        body,
        "＋ Add period",
        () -> {
          LocalDate d =
              ps.isEmpty()
                  ? LocalDate.parse(str(n, "start"))
                  : LocalDate.parse(str(ps.get(ps.size() - 1), "end")).plusDays(1);
          arr(g, "periods").put(period(d, d.withDayOfMonth(d.lengthOfMonth()), 1));
          changed();
          redraw();
        });
    head(body, "Linked questions");
    for (JSONObject q : list(n, "qs"))
      item(
          body,
          q,
          str(q, "label"),
          str(q, "pool").equals(poolId(n, g)) ? str(q, "exception") : "Different group",
          () -> questionPage(n, q));
    if (g != n && sub(g, "uses").length() == 0)
      link(
          body,
          "Remove group",
          () -> {
            for (JSONObject q : list(n, "qs"))
              if (str(q, "pool").equals(uid(g))) {
                q.remove("pool");
                put(q, "exception", "Always required");
              }
            arr(n, "pools").remove(list(n, "pools").indexOf(g));
            onBackPressed();
          });
    primary(body, "Done", this::onBackPressed);
  }

  void trackerEdit(JSONObject n, JSONObject t) {
    push(() -> drawTracker(n, t));
  }

  void drawTracker(JSONObject n, JSONObject t) {
    page("Edit tracker", () -> drawTracker(n, t), false);
    field(body, t, "name", "Name");
    field(body, t, "unit", "Unit");
    select(body, t, "schedule", "Schedule", "Daily", "Weekly", "Monthly");
    number(body, t, "baseline", "Baseline");
    number(body, t, "target", "Target");
    number(body, t, "precision", "Decimal places");
    select(body, t, "direction", "Direction", "Increase", "Decrease", "Maintain");
    time(body, t, "time", "Set reminder");
    if (!str(t, "time").isEmpty())
      link(
          body,
          "Clear reminder",
          () -> {
            t.remove("time");
            redraw();
          });
    primary(body, "Done", this::onBackPressed);
    order(n, "trackers", t);
  }

  void routine(JSONObject pref) {
    if (!pref.has("quietStart")) put(pref, "quietStart", "22:00");
    toggle(body, pref, "notify", "Daily check-in");
    time(body, pref, "time", "Reminder time");
    week(pref, "days");
    toggle(body, pref, "follow", "Follow up after one hour");
    select(body, pref, "snooze", "Snooze minutes", "10", "15", "30");
    toggle(body, pref, "quiet", "Quiet hours");
    time(body, pref, "quietStart", "Quiet from");
    if (!pref.has("quietEnd")) put(pref, "quietEnd", "07:00");
    time(body, pref, "quietEnd", "Quiet until");
    toggle(body, pref, "review", "Monthly review");
    toggle(body, pref, "opening", "New allowance period");
    toggle(body, pref, "backup", "Monthly backup reminder");
    toggle(body, pref, "list", "Checklist mode");
    select(body, pref, "delay", "Advance ms · 0 manual", "0", "500", "700", "1000", "1500");
    small(
        body,
        "Completed days skip check-in alerts. Android battery restrictions and permissions can"
            + " affect delivery.");
  }

  void check(String d) {
    if (!active(m, d) || d.compareTo(today) > 0) {
      toast("Choose an active date");
      return;
    }
    JSONObject drafts = sub(m, "drafts"), day = sub(m, "days").optJSONObject(d);
    if (!drafts.has(d)) put(drafts, d, day == null ? obj() : copy(sub(day, "a")));
    List<JSONObject> qs = cards(m, d, false);
    int i = 0;
    while (i < qs.size() && !str(sub(drafts, d), uid(qs.get(i))).isEmpty()) i++;
    int first = yes(p, "list") ? -1 : i == qs.size() ? 0 : i;
    push(() -> cardPage(d, first));
  }

  Consumer<Float> swipe;
  float downX, downY;

  public boolean dispatchTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == 0) {
      cancel();
      downX = event.getX();
      downY = event.getY();
    }
    if (event.getActionMasked() == 1
        && swipe != null
        && Math.abs(event.getX() - downX) > dp(90)
        && Math.abs(event.getY() - downY) < dp(60)) {
      swipe.accept(event.getX() - downX);
      return true;
    }
    return super.dispatchTouchEvent(event);
  }

  void cardPage(String d, int i) {
    List<JSONObject> qs = cards(m, d, false);
    JSONObject a = sub(sub(m, "drafts"), d);
    int n = qs.size();
    if (i >= n) {
      finishPage(d);
      return;
    }
    page(i < 0 ? "Daily check-in" : (i + 1) + " of " + n, () -> cardPage(d, i), false);
    LinearLayout progress = row(body);
    for (int j = 0; j < n && j < 14; j++) {
      int k = j;
      TextView t = btn("", () -> cardPage(d, k));
      t.setContentDescription("Question " + (k + 1));
      pad(t, 0, 0);
      t.setMinHeight(dp(25));
      t.setTextSize(1);
      t.setBackground(
          new InsetDrawable(
              shape(!str(a, uid(qs.get(j))).isEmpty() ? mint : j == i ? subtle : line, 4),
              0,
              dp(11),
              0,
              dp(11)));
      flex(progress, t);
    }
    glyph(progress, "list", "Switch layout", () -> cardPage(d, i < 0 ? 0 : -1));
    for (int j = 0; j < n; j++) {
      if (i >= 0 && j != i) continue;
      JSONObject q = qs.get(j);
      LinearLayout l = card(body);
      boolean focus = i >= 0;
      if (focus) {
        l.setGravity(Gravity.CENTER);
        l.setMinimumHeight(dp(365));
        final float[] origin = new float[2];
        l.setOnTouchListener(
            (v, e) -> {
              if (e.getAction() == 0) {
                origin[0] = e.getX();
                origin[1] = e.getY();
              }
              if (e.getAction() == 1) {
                float dx = e.getX() - origin[0];
                if (Math.abs(dx) > v.getWidth() * .25
                    && Math.abs(dx) > Math.abs(e.getY() - origin[1]))
                  cardPage(d, Math.max(0, i + (dx > 0 ? -1 : 1)));
              }
              return true;
            });
      }
      TextView cat = tag(l, str(q, "goal"));
      cat.setGravity(focus ? 17 : 3);
      if (focus) {
        TextView symbol = text("", 1, mint, false);
        symbol.setGravity(17);
        int tint = iconTint(look(q));
        symbol.setCompoundDrawables(null, icon(str(look(q), "icon"), tint, 46), null, null);
        pad(symbol, 0, 14);
        add(l, symbol, 12);
      }
      TextView title = add(l, text(str(q, "label"), focus ? 26 : 17, ink, true), 10);
      title.setGravity(focus ? 17 : 3);
      title.setAccessibilityLiveRegion(1);
      if (!str(q, "description").isEmpty()) small(l, str(q, "description"));
      String type = str(q, "type"), value = str(a, uid(q));
      Runnable next = () -> cardPage(d, i + 1);
      if (type.equals("Yes / No") || type.equals("Choice") || type.equals("Rating")) {
        String[] opts =
            type.equals("Choice")
                ? str(q, "choices").split("\\s*,\\s*")
                : type.equals("Rating")
                    ? new String[] {"1", "2", "3", "4", "5"}
                    : new String[] {"No", "Yes"};
        LinearLayout options = type.equals("Choice") ? l : row(l);
        boolean multi = type.equals("Choice") && yes(q, "multi");
        Set<String> chosen = new LinkedHashSet<>();
        if (multi && !value.isEmpty()) chosen.addAll(Arrays.asList(value.split("\\s*,\\s*")));
        List<TextView> buttons = new ArrayList<>();
        for (String opt : opts) {
          TextView t = btn(opt, () -> {});
          buttons.add(t);
          pad(t, 4, 12);
          if (options == l) add(l, t, 6);
          else flex(options, t);
          boolean binary = type.equals("Yes / No");
          if (binary) {
            t.setCompoundDrawablePadding(dp(8));
            t.setMinHeight(dp(focus ? 96 : 76));
          }
          Consumer<Boolean> paint =
              on -> {
                t.setSelected(on);
                t.setTextColor(on ? bg : ink);
                t.setBackground(shape(on ? mint : raised, 16));
                if (binary)
                  t.setCompoundDrawables(
                      null,
                      icon(
                          opt.equals("Yes") ? "check" : "x",
                          on ? bg : opt.equals("Yes") ? mint : coral,
                          28),
                      null,
                      null);
              };
          if (multi) {
            paint.accept(chosen.contains(opt));
            click(
                t,
                () -> {
                  if (!chosen.add(opt)) chosen.remove(opt);
                  put(a, uid(q), String.join(", ", chosen));
                  paint.accept(chosen.contains(opt));
                  save();
                  pulse();
                });
            continue;
          }
          paint.accept(value.equals(opt));
          Consumer<Boolean> answer =
              longPress -> {
                cancel();
                put(a, uid(q), opt);
                if (!save()) return;
                pulse();
                for (TextView b : buttons) {
                  b.setBackground(shape(raised, 16));
                  b.setTextColor(ink);
                  b.setSelected(false);
                  if (binary)
                    b.setCompoundDrawables(
                        null,
                        icon(b.getText().toString().equals("Yes") ? "check" : "x", ink, 24),
                        null,
                        null);
                }
                paint.accept(true);
                if (longPress) note(d, q, null, focus ? next : null);
                else if (focus && p.optInt("delay", 700) > 0 && !reduce()) {
                  advance = next;
                  handler.postDelayed(next, p.optInt("delay", 700));
                }
              };
          click(t, () -> answer.accept(false));
          if (q.optBoolean("notes", true))
            t.setOnLongClickListener(
                v -> {
                  answer.accept(true);
                  return true;
                });
        }
      } else {
        EditText e =
            edit(
                l,
                type.equals("Duration")
                    ? "Minutes"
                    : type.equals("Text") ? "Reflection" : str(q, "unit"),
                value,
                v -> {
                  put(a, uid(q), v);
                  changed();
                });
        e.setInputType(type.equals("Text") ? 131073 : 12290);
      }
      for (JSONObject x : sorted("moments"))
        if (d.equals(str(x, "d"))
            && (uid(q).equals(str(x, "qid"))
                || !str(q, "parent").isEmpty() && str(q, "parent").equals(str(x, "qid"))))
          link(l, "“" + str(x, "text") + "”", () -> note(d, q, x, null));
      if (q.optBoolean("notes", true)) {
        TextView nt =
            link(
                l,
                "Note",
                () -> note(d, q, null, focus && !str(a, uid(q)).isEmpty() ? next : null));
        nt.setCompoundDrawables(icon("pencil", mint, 16), null, null, null);
        nt.setCompoundDrawablePadding(dp(9));
        nt.setLayoutParams(new LinearLayout.LayoutParams(W, W));
      }
    }
    LinearLayout bottom = row(body);
    if (i > 0) flex(bottom, btn("Previous", () -> cardPage(d, i - 1)));
    flex(
        bottom, btn(i < 0 || i + 1 == n ? "Review" : "Next", () -> cardPage(d, i < 0 ? n : i + 1)));
  }

  void finishPage(String d) {
    page("Review", () -> finishPage(d), false);
    JSONObject a = sub(sub(m, "drafts"), d);
    int ok = evaluate(m, d, a);
    title(body, pretty(LocalDate.parse(d)));
    List<JSONObject> qs = cards(m, d, false);
    int i = 0;
    for (JSONObject q : cards(m, d, true)) {
      int j = i;
      if (!yes(q, "waived")) i++;
      String v = str(a, uid(q));
      int count = 0;
      for (JSONObject n : list(m, "moments"))
        if (str(n, "d").equals(d) && str(n, "qid").equals(uid(q))) count++;
      item(
          body,
          q,
          str(q, "label"),
          (yes(q, "waived")
                  ? "Waived"
                  : v.isEmpty() ? str(q, "role").equals("Optional") ? "Skipped" : "Pending" : v)
              + (count == 0 ? "" : "  ·  " + count + " notes"),
          () -> {
            if (!yes(q, "waived")) cardPage(d, j);
          });
    }
    link(body, "＋ Daily reflection", () -> note(d, null, null, null));
    primary(
        body,
        ok == -2 ? "Finish required cards" : "Complete day",
        () -> {
          if (ok == -2) {
            for (int j = 0; j < qs.size(); j++)
              if (!str(qs.get(j), "role").equals("Optional")
                  && str(a, uid(qs.get(j))).trim().isEmpty()) {
                cardPage(d, j);
                return;
              }
          }
          JSONObject old = sub(m, "days").optJSONObject(d);
          if (old != null) audit("Revised " + d);
          JSONObject result =
              obj(
                  "a",
                  a,
                  "at",
                  System.currentTimeMillis(),
                  "rules",
                  snapshot(rules(m, d), d),
                  "ok",
                  ok < 0 ? JSONObject.NULL : ok == 1);
          put(sub(m, "days"), d, result);
          sub(m, "drafts").remove(d);
          if (!save()) {
            put(sub(m, "days"), d, old);
            put(sub(m, "drafts"), d, a);
            return;
          }
          sync(false);
          pulse();
          history.clear();
          saved(d, ok);
        });
    if (sub(m, "days").has(d))
      link(
          body,
          "Discard revision",
          () -> {
            sub(m, "drafts").remove(d);
            onBackPressed();
          });
  }

  void strike(TextView t, boolean animate) {
    final float[] progress = {animate && !reduce() ? 0 : 1};
    t.setForeground(
        new Drawable() {
          public void setAlpha(int a) {}

          public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
          }

          public void setColorFilter(ColorFilter filter) {}

          public void draw(Canvas canvas) {
            Paint pen = new Paint(1);
            pen.setColor(t.getCurrentTextColor());
            pen.setStrokeWidth(dp(animate ? 4 : 1.8f));
            pen.setStrokeCap(Paint.Cap.ROUND);
            float cx = t.getWidth() * .5f, cy = t.getHeight() * .5f, len = Math.min(cx, cy) * .68f;
            canvas.drawLine(
                cx - len,
                cy + len,
                cx - len + len * 2 * progress[0],
                cy + len - len * 2 * progress[0],
                pen);
          }
        });
    if (progress[0] == 0) {
      android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofFloat(0, 1);
      anim.setDuration(460);
      anim.addUpdateListener(
          v -> {
            progress[0] = (Float) v.getAnimatedValue();
            t.invalidate();
          });
      anim.start();
    }
  }

  void saved(String d, int ok) {
    page("", () -> saved(d, ok), false);
    body.setGravity(Gravity.CENTER);
    TextView t = text("" + LocalDate.parse(d).getDayOfMonth(), 62, mint, true);
    t.setGravity(17);
    t.setBackground(shape(surface, 30));
    pad(t, 0, 32);
    add(body, t, 0);
    if (ok == 1) {
      if (!reduce()) {
        t.setScaleX(.88f);
        t.setScaleY(.88f);
        t.animate().scaleX(1).scaleY(1).setDuration(320).start();
      }
      strike(t, true);
    }
    title(body, ok == 1 ? "Day complete" : "Record saved").setGravity(17);
    Stats stats = stats(m, start(), end(), "");
    if (ok == 1 && Arrays.asList(str(p, "milestones").split(",")).contains("" + stats.won))
      label(body, "★ " + stats.won + " successful days").setGravity(17);
    primary(body, "Done", () -> go("Today"));
    link(body, "View calendar", () -> go("Calendar"));
  }

  void audit(String s) {
    arr(m, "audit").put(obj("at", System.currentTimeMillis(), "action", s));
  }

  List<JSONObject> sorted(String k) {
    List<JSONObject> a = list(m, k);
    a.sort(
        (x, y) -> {
          int c = str(y, "d").compareTo(str(x, "d"));
          return c == 0 ? Long.compare(y.optLong("at"), x.optLong("at")) : c;
        });
    return a;
  }

  void note(String d, JSONObject q, JSONObject old, Runnable after) {
    JSONObject x =
        old == null
            ? obj(
                "id",
                id(),
                "d",
                d,
                "at",
                System.currentTimeMillis(),
                "qid",
                uid(q),
                "label",
                str(q, "label"),
                "goal",
                str(q, "goal"))
            : copy(old);
    Runnable begin =
        () -> {
          put(m, "writing", x);
          save();
          editor(x, after);
        };
    if (!str(m.optJSONObject("writing"), "text").isEmpty())
      confirm("Replace unfinished note?", "Resume from Today to keep editing it.", begin);
    else begin.run();
  }

  void editor(JSONObject x, Runnable after) {
    push(() -> drawEditor(x, after));
  }

  void drawEditor(JSONObject x, Runnable after) {
    String d = str(x, "d");
    page("Moment", () -> drawEditor(x, after), false);
    head(body, pretty(LocalDate.parse(d)));
    action(
        body,
        uidText(x) + "   ▾",
        () -> {
          List<JSONObject> choices = cards(m, d, false);
          choices.removeIf(q -> !q.optBoolean("notes", true));
          choices.add(0, obj("label", "Daily reflection"));
          String[] names = choices.stream().map(q -> str(q, "label")).toArray(String[]::new);
          choose(
              "Link to a question",
              names,
              v -> {
                JSONObject q = choices.get(Arrays.asList(names).indexOf(v));
                put(x, "qid", uid(q));
                put(x, "label", str(q, "label"));
                put(x, "goal", str(q, "goal"));
                redraw();
              });
        });
    EditText e = field(body, x, "text", "What happened?");
    e.setInputType(131073);
    e.setMinLines(3);
    e.setGravity(Gravity.TOP);
    field(body, x, "tags", "Tags · comma separated");
    toggle(body, x, "star", "Meaningful moment");
    toggle(body, x, "private", "Hide from dashboard");
    JSONObject old = find(m, "moments", uid(x));
    primary(
        body,
        after == null ? "Save moment" : "Save & continue",
        () -> {
          if (str(x, "text").trim().isEmpty()) {
            toast("Write a note first");
            return;
          }
          if (old != null) arr(m, "moments").remove(list(m, "moments").indexOf(old));
          arr(m, "moments").put(put(x, "updated", System.currentTimeMillis()));
          m.remove("writing");
          if (!save()) return;
          if (after != null) {
            history.pop();
            after.run();
          } else onBackPressed();
        });
    link(
        body,
        "Discard changes",
        () -> {
          m.remove("writing");
          onBackPressed();
        });
    if (old != null)
      link(
          body,
          "Delete moment",
          () ->
              confirm(
                  "Delete this moment?",
                  "This also clears linked comparisons and local recovery copies.",
                  () -> {
                    arr(m, "moments").remove(list(m, "moments").indexOf(old));
                    JSONArray pairs = arr(m, "pairs");
                    for (int i = pairs.length() - 1; i >= 0; i--)
                      if (pairs.optString(i).contains(uid(old))) pairs.remove(i);
                    JSONObject reviews = sub(m, "reviews");
                    for (String k : keys(reviews))
                      if (str(reviews.optJSONObject(k), "highlight").equals(uid(old)))
                        sub(reviews, k).remove("highlight");
                    m.remove("writing");
                    purge();
                    onBackPressed();
                  }));
  }

  String uidText(JSONObject n) {
    return str(n, "label").isEmpty() ? "Daily reflection" : str(n, "label");
  }

  String answer(JSONObject n) {
    String d = str(n, "d"), q = str(n, "qid");
    JSONObject r = sub(m, "days").optJSONObject(d);
    return str(r == null ? sub(m, "drafts").optJSONObject(d) : r.optJSONObject("a"), q);
  }

  void moment(LinearLayout l, JSONObject n) {
    LinearLayout c = card(l);
    String d = str(n, "d");
    small(
        c,
        (yes(n, "star") ? "★   " : "") + pretty(LocalDate.parse(d)) + "   ·   " + str(n, "goal"));
    label(c, uidText(n) + (answer(n).isEmpty() ? "" : "   " + answer(n))).setTextColor(mint);
    label(c, str(n, "text"));
    small(
        c,
        (str(n, "tags").isEmpty() ? "" : str(n, "tags") + "   ·   ")
            + new java.text.SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                .format(new Date(n.optLong("at"))));
    LinearLayout r = row(c);
    TextView edit = btn("Edit", () -> note(d, null, n, null)), view = btn("View day", () -> day(d));
    edit.setCompoundDrawables(icon("pencil", mint, 18), null, null, null);
    view.setCompoundDrawables(icon("calendar_days", mint, 18), null, null, null);
    flex(r, edit);
    flex(r, view);
  }

  String firstPick = "";

  void journal(JSONObject f) {
    page("Moments", () -> journal(f), history.isEmpty());
    LinearLayout controls = row(body);
    if (active(m, today)) {
      TextView quick = btn("New note", () -> note(today, null, null, null));
      quick.setCompoundDrawables(icon("plus", bg, 18), null, null, null);
      quick.setTextColor(bg);
      quick.setBackground(shape(mint, 16));
      flex(controls, quick);
    }
    boolean open = yes(f, "expanded");
    int countFilters =
        ("All".equals(f.optString("kind", "All")) ? 0 : 1)
            + (str(f, "filter").isEmpty() ? 0 : 1)
            + (f.has("from") || f.has("to") ? 1 : 0);
    TextView toggle =
        btn(
            open
                ? "Hide filters"
                : "Filters" + (countFilters == 0 ? "" : " (" + countFilters + ")"),
            () -> {
              put(f, "expanded", !open);
              redraw();
            });
    toggle.setCompoundDrawables(icon(open ? "x" : "list", mint, 18), null, null, null);
    flex(controls, toggle);
    if (open) {
      if (!f.has("kind")) put(f, "kind", "All");
      select(body, f, "kind", "Show", "All", "Starred", "Wins", "Missed", "Pending", "Free days");
      action(
          body,
          str(f, "filter").isEmpty() ? "All questions" : str(f, "title"),
          () -> pickFilter(f));
      dateRange(f);
      if (countFilters > 0) link(body, "Clear filters", () -> journal(obj("text", str(f, "text"))));
    }
    if (arr(m, "pairs").length() > 0)
      link(body, "Saved comparisons", () -> push(this::comparisons));
    LinearLayout results = box(false);
    Runnable show =
        () -> {
          results.removeAllViews();
          int count = 0;
          for (JSONObject x : sorted("moments")) {
            String d = str(x, "d"),
                filter = str(f, "filter"),
                word = str(f, "text").toLowerCase(Locale.ROOT);
            if (!inRange(f, d)
                || !filter.isEmpty()
                    && !filter.equals(str(x, "qid"))
                    && !filter.equals(":" + str(x, "goal"))) continue;
            if (!(str(x, "text") + " " + str(x, "tags") + " " + str(x, "label"))
                .toLowerCase(Locale.ROOT)
                .contains(word)) continue;
            String kind = str(f, "kind");
            if (kind.equals("Starred") && !yes(x, "star")
                || kind.equals("Free days") && !used(m, d)
                || kind.equals("Pending") && !answer(x).isEmpty()) continue;
            if (kind.equals("Wins") || kind.equals("Missed")) {
              if (str(x, "qid").isEmpty()
                  || outcome(m, d, str(x, "qid")) != (kind.equals("Wins") ? 1 : 0)) continue;
            }
            if (++count > f.optInt("limit", 20)) {
              action(
                  results,
                  "More moments",
                  () -> {
                    put(f, "limit", f.optInt("limit", 20) + 20);
                    redraw();
                  });
              break;
            }
            moment(results, x);
            link(
                results,
                firstPick.equals(uid(x)) ? "Selected · cancel" : "Compare",
                () -> {
                  if (firstPick.isEmpty() || firstPick.equals(uid(x))) {
                    firstPick = firstPick.isEmpty() ? uid(x) : "";
                    redraw();
                  } else {
                    JSONObject old = find(m, "moments", firstPick);
                    firstPick = "";
                    if (old != null) push(() -> comparison(old, x, true));
                  }
                });
          }
          if (count == 0)
            small(results, "No matching moments. Try another filter or capture a note.");
        };
    EditText search =
        edit(
            body,
            "Search notes and tags",
            str(f, "text"),
            v -> {
              put(f, "text", v);
              show.run();
            });
    search.setCompoundDrawables(icon("search", subtle, 20), null, null, null);
    search.setCompoundDrawablePadding(dp(12));
    add(body, results, 5);
    show.run();
  }

  void comparison(JSONObject a, JSONObject b, boolean allow) {
    page("Then & now", () -> comparison(a, b, allow), false);
    if (find(m, "moments", uid(a)) == null || find(m, "moments", uid(b)) == null) return;
    boolean earlier = str(a, "d").compareTo(str(b, "d")) <= 0;
    moment(body, earlier ? a : b);
    head(
        body,
        Math.abs(DAYS.between(LocalDate.parse(str(a, "d")), LocalDate.parse(str(b, "d"))))
            + " days apart");
    moment(body, earlier ? b : a);
    if (allow)
      primary(
          body,
          "Save comparison",
          () -> {
            arr(m, "pairs").put(new JSONArray().put(uid(a)).put(uid(b)));
            onBackPressed();
          });
  }

  void comparisons() {
    page("Comparisons", this::comparisons, false);
    JSONArray pairs = arr(m, "pairs");
    for (int i = 0; i < pairs.length(); i++) {
      JSONArray pair = pairs.optJSONArray(i);
      if (pair == null) continue;
      JSONObject a = find(m, "moments", pair.optString(0)),
          b = find(m, "moments", pair.optString(1));
      if (a != null && b != null)
        action(
            body, str(a, "d") + "  →  " + str(b, "d"), () -> push(() -> comparison(a, b, false)));
    }
  }

  boolean inRange(JSONObject f, String d) {
    return d.compareTo(str(f, "from")) >= 0
        && (str(f, "to").isEmpty() || d.compareTo(str(f, "to")) <= 0);
  }

  void dateRange(JSONObject f) {
    date(
        body,
        "From",
        str(f, "from").isEmpty() ? start() : LocalDate.parse(str(f, "from")),
        v -> put(f, "from", v.toString()));
    date(
        body,
        "Until",
        str(f, "to").isEmpty() ? end() : LocalDate.parse(str(f, "to")),
        v -> put(f, "to", v.toString()));
  }

  void pickFilter(JSONObject f) {
    Map<String, String> names = new LinkedHashMap<>();
    names.put("All questions", "");
    for (JSONObject q : list(m, "qs")) {
      names.put("Goal · " + str(q, "goal"), ":" + str(q, "goal"));
      names.put(str(q, "label"), uid(q));
    }
    for (JSONObject n : list(m, "moments"))
      if (!str(n, "qid").isEmpty()) names.putIfAbsent(str(n, "label"), str(n, "qid"));
    choose(
        "Filter",
        names.keySet().toArray(new String[0]),
        s -> {
          put(f, "title", s);
          put(f, "filter", names.get(s));
          redraw();
        });
  }

  void calendar(LocalDate d, String kind) {
    calendar(d, kind, obj("kind", "All"));
  }

  void calendar(LocalDate d, String kind, JSONObject filters) {
    page("Calendar", () -> calendar(d, kind, filters), true);
    LinearLayout modes = row(body);
    modes.setBackground(shape(surface, 20));
    pad(modes, 4, 4);
    for (String k : new String[] {"Year", "Month", "Timeline"}) {
      TextView v = btn(k, () -> calendar(d, k, filters));
      boolean selected = k.equals(kind);
      pad(v, 2, 6);
      v.setSelected(selected);
      v.setBackground(selected ? shape(wash(), 16) : null);
      v.setTextColor(selected ? mint : subtle);
      v.setTextSize(12 * scale);
      v.setCompoundDrawables(
          null,
          icon(
              k.equals("Year") ? "grid" : k.equals("Month") ? "calendar_days" : "list",
              selected ? mint : subtle,
              18),
          null,
          null);
      v.setCompoundDrawablePadding(dp(4));
      flex(modes, v);
    }
    boolean year = kind.equals("Year");
    LinearLayout ctrl = row(body);
    Consumer<Integer> shift = j -> calendar(d.plusMonths(j * (year ? 12 : 1)), kind, filters);
    glyph(ctrl, "chevron_left", "Previous", () -> shift.accept(-1));
    TextView mid =
        text(d.format(DateTimeFormatter.ofPattern(year ? "yyyy" : "MMMM yyyy")), 19, ink, true);
    mid.setGravity(17);
    flex(ctrl, mid);
    glyph(ctrl, "chevron_right", "Next", () -> shift.accept(1));
    LocalDate first = d.withDayOfMonth(1);
    int startDay = p.optInt("week", 1);
    if (year) {
      for (int i = 0; i < 4; i++) {
        LinearLayout r = row(body);
        for (int j = 1; j <= 3; j++) {
          LocalDate a = first.withMonth(3 * i + j);
          LinearLayout v = box(false);
          v.setBackground(shape(surface, 13));
          pad(v, 6, 8);
          flex(r, v);
          add(v, text(a.format(DateTimeFormatter.ofPattern("MMM")), 13, ink, true), 0)
              .setGravity(17);
          int offset = (a.getDayOfWeek().getValue() + 7 - startDay) % 7;
          int[] colors = new int[42];
          for (int z = 0; z < a.lengthOfMonth(); z++) {
            String k = a.plusDays(z).toString();
            int score = outcome(m, k, str(filters, "filter"));
            colors[z + offset] =
                matches(k, filters)
                    ? score == 0 ? coral : used(m, k) ? gold : score == 1 ? mint : line
                    : 0;
          }
          View grid =
              new View(this) {
                protected void onDraw(Canvas c) {
                  Paint b = new Paint(1);
                  float w = getWidth() / 7f, h = getHeight() / 6f;
                  for (int k = 0; k < 42; k++) {
                    b.setColor(colors[k]);
                    c.drawCircle((k % 7 + .5f) * w, (k / 7 + .5f) * h, Math.min(w, h) * .34f, b);
                  }
                }
              };
          v.addView(grid, F, dp(79));
          click(v, () -> calendar(a, "Month", filters));
        }
      }
    } else if (kind.equals("Month")) {
      LinearLayout days = row(body);
      for (int i = 0; i < 7; i++) {
        TextView v =
            text("SMTWTFS".substring((startDay + i) % 7, (startDay + i) % 7 + 1), 12, subtle, true);
        v.setGravity(17);
        flex(days, v);
      }
      int offset = (first.getDayOfWeek().getValue() + 7 - startDay) % 7;
      LinearLayout r = null;
      for (int i = 0; i < ((first.lengthOfMonth() + offset + 6) / 7) * 7; i++) {
        if (i % 7 == 0) {
          r = row(body);
          r.setBaselineAligned(false);
          r.setTag("week");
        }
        int index = i - offset;
        if (index < 0 || index >= first.lengthOfMonth()) {
          // A plain View with wrap_content consumes the ScrollView's available height.
          flex(r, new Space(this));
          continue;
        }
        String k = first.plusDays(index).toString();
        int score = outcome(m, k, str(filters, "filter"));
        String mark = "";
        for (JSONObject n : list(m, "moments"))
          if (k.equals(str(n, "d"))) {
            mark = yes(n, "star") ? "★" : "•";
            if (mark.equals("★")) break;
          }
        boolean free = used(m, k);
        String symbols = (free ? "✦" : "") + (score == 0 ? "×" : "") + mark;
        TextView v = btn((index + 1) + (symbols.isEmpty() ? "" : "\n" + symbols), () -> day(k));
        v.setMaxLines(2);
        v.setAutoSizeTextTypeUniformWithConfiguration(
            9, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        v.setGravity(17);
        pad(v, 0, 1);
        v.setHeight(dp(52));
        v.setTextColor(
            free
                ? gold
                : score == 1 ? mint : score == 0 ? coral : k.compareTo(today) > 0 ? subtle : ink);
        if (score == 1) strike(v, false);
        GradientDrawable b = shape(score == 1 ? ((mint & 0xffffff) | 0x22000000) : surface, 10);
        if (k.equals(today)) b.setStroke(dp(2), mint);
        v.setBackground(b);
        v.setContentDescription(
            k
                + (score == 1 ? " success" : score == 0 ? " missed" : "")
                + (free ? " free day" : "")
                + (mark.isEmpty() ? "" : " note"));
        if (!matches(k, filters)) {
          v.setBackground(null);
          v.setTextColor(subtle);
          v.setContentDescription(k + (active(m, k) ? " filtered" : " outside mission"));
          v.setEnabled(false);
        }
        flex(r, v);
      }
      TextView legend = small(body, "Strike = met    × Missed    ✦ Free    • Note    ★ Starred");
      legend.setGravity(17);
      pad(legend, 0, 8);
    } else
      for (int i = first.lengthOfMonth() - 1; i >= 0; i--) {
        String k = first.plusDays(i).toString();
        if (!matches(k, filters)) continue;
        String desc =
            outcome(m, k, "") == 1
                ? "Complete"
                : sub(m, "days").has(k)
                    ? "Recorded"
                    : k.compareTo(today) > 0 ? "Upcoming" : "Unlogged";
        for (JSONObject x : list(m, "moments"))
          if (k.equals(str(x, "d"))) {
            desc = str(x, "text");
            break;
          }
        item(body, "calendar_days", pretty(LocalDate.parse(k)), desc, () -> day(k));
      }
    select(body, filters, "kind", "Show", "All", "Met", "Missed", "Notes", "Free days");
    action(
        body,
        str(filters, "title").isEmpty() ? "All questions" : str(filters, "title"),
        () -> pickFilter(filters));
    link(body, "Today", () -> calendar(LocalDate.now(), "Month"));
    swipe = dx -> shift.accept(dx > 0 ? -1 : 1);
  }

  boolean matches(String k, JSONObject f) {
    if (!active(m, k)) return false;
    int hit = outcome(m, k, str(f, "filter"));
    if (!str(f, "filter").isEmpty() && hit < 0) return false;
    switch (str(f, "kind")) {
      case "Met":
        return hit == 1;
      case "Missed":
        return hit == 0;
      case "Free days":
        return used(m, k);
      case "Notes":
        return list(m, "moments").stream().anyMatch(x -> k.equals(str(x, "d")));
      default:
        return true;
    }
  }

  void day(String d) {
    push(() -> drawDay(d));
  }

  void drawDay(String d) {
    page(pretty(LocalDate.parse(d)), () -> drawDay(d), false);
    if (getResources().getConfiguration().screenWidthDp >= 840) {
      ScrollView left = new ScrollView(this);
      LinearLayout dates = box(false);
      pad(dates, 16, 18);
      left.setBackgroundColor(surface);
      left.addView(dates, new ScrollView.LayoutParams(F, W));
      shell.addView(left, 0, new LinearLayout.LayoutParams(dp(275), F));
      pad(body, 22, 14);
      LocalDate selected = LocalDate.parse(d);
      tag(dates, "Calendar");
      head(dates, selected.format(DateTimeFormatter.ofPattern("MMMM yyyy")));
      LocalDate first = selected.withDayOfMonth(1);
      TextView target = null;
      for (int i = 0; i < selected.lengthOfMonth(); i++) {
        LocalDate date = first.plusDays(i);
        String k = date.toString();
        if (!active(m, k)) continue;
        int value = outcome(m, k, "");
        String badge = value == 1 ? "   ✓" : value == 0 ? "   ×" : "";
        TextView r =
            action(
                dates,
                date.format(DateTimeFormatter.ofPattern("EEE   d"))
                    + badge
                    + (used(m, k) ? "   ✦" : ""),
                () -> drawDay(k));
        if (k.equals(d)) {
          target = r;
          r.setBackground(shape(mint, 14));
          r.setTextColor(bg);
        }
      }
      TextView selectedRow = target;
      if (target != null)
        left.post(() -> left.scrollTo(0, Math.max(0, selectedRow.getTop() - left.getHeight() / 3)));
    }
    JSONObject day = sub(m, "days").optJSONObject(d);
    head(
        body,
        day == null
            ? d.compareTo(today) > 0 ? "Preview" : "Daily record"
            : yes(day, "ok") ? "Day complete" : "Recorded");
    if (used(m, d)) label(body, "✦ Free day").setTextColor(gold);
    Set<String> shown = new HashSet<>();
    for (JSONObject q : cards(m, d, true)) {
      LinearLayout l = card(body);
      label(l, str(q, "label"));
      String v =
          str(day == null ? sub(m, "drafts").optJSONObject(d) : day.optJSONObject("a"), uid(q));
      small(l, yes(q, "waived") ? "Waived" : v.isEmpty() ? "Pending" : v);
      for (JSONObject x : sorted("moments"))
        if (str(x, "d").equals(d) && uid(q).equals(str(x, "qid"))) {
          shown.add(uid(x));
          moment(l, x);
        }
      if (d.compareTo(today) <= 0 && q.optBoolean("notes", true))
        link(l, "Add note", () -> note(d, q, null, null));
    }
    for (JSONObject x : sorted("moments"))
      if (str(x, "d").equals(d) && !shown.contains(uid(x))) moment(body, x);
    for (JSONObject r : list(m, "readings"))
      if (d.equals(str(r, "d")))
        label(
            body,
            str(r, "name")
                + "   "
                + str(r, "value")
                + " "
                + str(r, "unit")
                + "   "
                + str(r, "note"));
    if (d.compareTo(today) <= 0) {
      primary(body, day == null ? "Check in" : "Edit record", () -> check(d));
      action(body, "Manage allowances", () -> passes(d));
    }
  }

  void passes(String d) {
    push(() -> drawPasses(d));
  }

  void drawPasses(String d) {
    page("Free days", () -> drawPasses(d), false);
    small(body, pretty(LocalDate.parse(d)));
    for (JSONObject g : pools(m)) {
      head(body, str(g, "passName"));
      JSONObject u = sub(g, "uses"), src = source(g, d);
      boolean used = u.has(d);
      LinearLayout l = card(body);
      label(
              l,
              used
                  ? "✦ Active"
                  : src == null
                      ? "No available allowance"
                      : "✦ Available through " + str(src, "end"))
          .setTextColor(gold);
      for (JSONObject q : list(rules(m, d), "qs"))
        if (str(q, "pool").equals(poolId(m, g)))
          small(
              l,
              str(q, "label")
                  + "   ·   "
                  + (str(q, "exception").equals("Replace")
                      ? str(q, "alternate")
                      : str(q, "exception")));
      if ((used || src != null) && active(m, d) && d.compareTo(today) <= 0)
        primary(
            l,
            used ? "Correct activation" : "Activate for " + d,
            () -> {
              Consumer<String> run =
                  reason -> {
                    if (reason.trim().isEmpty()) {
                      toast("Enter the reason for this correction");
                      return;
                    }
                    confirm(
                        used ? "Reverse allowance?" : "Spend one allowance?",
                        pretty(LocalDate.parse(d))
                            + " · Required commitments still apply. A completed record will reopen"
                            + " for review.",
                        () -> {
                          if (used) u.remove(d);
                          else if (!activate(g, d)) return;
                          if (sub(m, "days").has(d)) {
                            JSONObject old = sub(sub(m, "days"), d);
                            put(sub(m, "drafts"), d, sub(old, "a"));
                            sub(m, "days").remove(d);
                          }
                          audit(str(g, "passName") + " · " + d + " · " + reason);
                          save();
                          sync(false);
                          redraw();
                        });
                  };
              if (used || !d.equals(today)) prompt("Reason for correction", "", run);
              else run.accept("Activated");
            });
      for (JSONObject x : list(g, "periods")) {
        LinearLayout period = card(body);
        label(period, str(x, "start") + "   —   " + str(x, "end"));
        small(
            period,
            left(g, x) == 0
                ? "Used"
                : str(x, "end").compareTo(today) < 0
                    ? "Expired"
                    : str(x, "start").compareTo(today) > 0
                        ? "Upcoming"
                        : left(g, x) + " remaining");
        for (String k : keys(u))
          if (uid(x).equals(str(u, k))) {
            TextView v = link(period, k, () -> day(k));
            v.setPaintFlags(v.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
          }
      }
    }
    action(body, "Edit rules", () -> configure(3));
  }

  void observations(LocalDate from, LocalDate to, String filter) {
    if (!p.optBoolean("autoInsights", true)) return;
    head(body, "What stands out");
    List<Patterns.Insight> notes = Patterns.insights(m, from, to, filter, LocalDate.now());
    for (Patterns.Insight entry : notes) {
      LinearLayout box = card(body);
      add(box, text(entry.title, 17, mint, true), 0);
      label(box, entry.body);
      link(box, "Review these days", () -> push(() -> evidence(entry)));
    }
    boolean hasTracker = false;
    if (filter.isEmpty())
      for (JSONObject t : list(m, "trackers")) {
        List<Patterns.Point> points = Patterns.series(t, readings(t), from, to);
        if (points.size() >= 2) {
          hasTracker = true;
          item(
              body,
              "activity",
              str(t, "name"),
              Patterns.movement(t, points),
              () -> trackerView(t, 0));
        }
      }
    if (notes.isEmpty() && !hasTracker)
      small(
          body,
          "Insights appear after three scored days or two dated readings. Notes stay private.");
  }

  void evidence(Patterns.Insight entry) {
    page("Recorded days", () -> evidence(entry), false);
    head(body, entry.title);
    small(body, entry.body);
    for (LocalDate date = entry.to; !date.isBefore(entry.from); date = date.minusDays(1)) {
      String k = date.toString();
      int hit = outcome(m, k, entry.question);
      if (hit < 0) continue;
      String summary = hit == 1 ? "Met" : "Missed";
      JSONObject q = find(rules(m, k), "qs", entry.question);
      if (q != null) summary += "   ·   " + str(q, "label");
      item(body, hit == 1 ? "check" : "x", pretty(date), summary, () -> day(k));
    }
  }

  void insights(LocalDate from, LocalDate to, String filter) {
    page("Insights", () -> insights(from, to, filter), history.isEmpty());
    LocalDate now = LocalDate.now();
    decorate(
        action(
            body,
            pretty(from) + " — " + pretty(to),
            () ->
                choose(
                    "Period",
                    new String[] {"Week", "Month", "Quarter", "Year", "Mission", "Custom"},
                    s -> {
                      LocalDate f = now.withDayOfMonth(1);
                      switch (s) {
                        case "Week":
                          f = now.minusDays(6);
                          break;
                        case "Quarter":
                          f = f.minusMonths((f.getMonthValue() - 1) % 3);
                          break;
                        case "Year":
                          f = f.withDayOfYear(1);
                          break;
                        case "Mission":
                          f = start();
                          break;
                        case "Custom":
                          customRange(obj("from", from.toString(), "to", to.toString()), filter);
                          return;
                      }
                      insights(f.isBefore(start()) ? start() : f, now, filter);
                    })),
        "calendar_days");
    Stats st = stats(m, from, to, filter);
    LinearLayout c = card(body);
    JSONObject focus = find(m, "qs", filter);
    tag(
        c,
        filter.isEmpty()
            ? "Mission adherence"
            : filter.startsWith(":") ? filter.substring(1) : str(focus, "label"));
    add(c, text(st.rate(), 42, mint, true), 8);
    LinearLayout track = row(c);
    track.setBackground(shape(line, 6));
    View fill = new View(this);
    fill.setBackground(shape(mint, 6));
    track.setWeightSum(Math.max(1, st.total));
    track.addView(fill, new LinearLayout.LayoutParams(0, dp(8), st.won));
    small(c, st.won + " / " + st.total + " met   ·   " + percent(st.logged, st.due) + " logged");
    LinearLayout metrics = row(c);
    for (String[] pair :
        new String[][] {
          {"Current", "" + st.run}, {"Best", "" + st.best}, {"Logging", "" + st.logs}
        }) {
      LinearLayout column = box(false);
      flex(metrics, column);
      add(column, text(pair[1], 20, ink, true), 4);
      small(column, pair[0]);
    }
    observations(from, to, filter);
    if (!filter.isEmpty()) link(body, "All commitments", () -> insights(from, to, ""));
    Set<String> goals = new LinkedHashSet<>();
    for (JSONObject q : list(m, "qs")) goals.add(str(q, "goal"));
    for (String g : goals) {
      if (!filter.isEmpty() && !filter.equals(":" + g) && !g.equals(str(focus, "goal"))) continue;
      link(
          body,
          g + "   ·   " + stats(m, from, to, ":" + g).rate(),
          () -> insights(from, to, ":" + g));
      for (JSONObject q : list(m, "qs"))
        if (g.equals(str(q, "goal"))) {
          Stats v = stats(m, from, to, uid(q));
          item(
              body,
              q,
              str(q, "label"),
              v.won
                  + "/"
                  + v.total
                  + " met   ·   "
                  + v.rate()
                  + (yes(q, "streak") ? "   ·   " + v.run + " streak" : ""),
              () -> insights(from, to, uid(q)));
        }
    }
    head(body, "Milestones");
    for (String k : str(p, "milestones").split(","))
      try {
        int n = Integer.parseInt(k.trim());
        if (st.won >= n) label(body, "✓   " + n + " days met").setTextColor(mint);
        else {
          small(body, (n - st.won) + " to the next milestone");
          break;
        }
      } catch (Exception ignored) {
      }
    LinearLayout r = row(body);
    flex(r, btn("Trackers", this::trackers));
    flex(r, btn("Reviews", () -> review(to, "Month")));
    head(body, "Moments");
    int shown = 0;
    for (JSONObject n : sorted("moments"))
      if (!LocalDate.parse(str(n, "d")).isBefore(from)
          && !LocalDate.parse(str(n, "d")).isAfter(to)
          && (filter.isEmpty()
              || filter.equals(str(n, "qid"))
              || filter.equals(":" + str(n, "goal")))) {
        if (++shown > 10) {
          link(
              body,
              "See all matching moments",
              () ->
                  push(
                      () ->
                          journal(
                              obj(
                                  "from",
                                  from.toString(),
                                  "to",
                                  to.toString(),
                                  "filter",
                                  filter))));
          break;
        }
        moment(body, n);
      }
  }

  void customRange(JSONObject f, String filter) {
    push(() -> drawRange(f, filter));
  }

  void drawRange(JSONObject f, String filter) {
    page("Date range", () -> drawRange(f, filter), false);
    dateRange(f);
    primary(
        body,
        "Apply",
        () -> {
          history.clear();
          insights(LocalDate.parse(str(f, "from")), LocalDate.parse(str(f, "to")), filter);
        });
  }

  List<JSONObject> readings(JSONObject t) {
    List<JSONObject> r = sorted("readings");
    r.removeIf(x -> !uid(t).equals(str(x, "tid")));
    return r;
  }

  String latest(JSONObject t) {
    List<JSONObject> all = readings(t);
    all.removeIf(x -> !str(x, "unit").equals(str(t, "unit")));
    String value = all.isEmpty() ? str(t, "baseline") : str(all.get(0), "value");
    return value.isEmpty() ? "No readings yet" : value + " " + str(t, "unit");
  }

  void trackers() {
    push(this::drawTrackers);
  }

  void drawTrackers() {
    page("Trackers", this::drawTrackers, false);
    for (JSONObject t : list(m, "trackers"))
      item(body, "activity", str(t, "name"), latest(t), () -> trackerView(t, 0));
    action(body, "Manage trackers", () -> configure(4));
  }

  void trackerView(JSONObject t, int days) {
    push(() -> drawTrend(t, days));
  }

  void drawTrend(JSONObject t, int days) {
    page(str(t, "name"), () -> drawTrend(t, days), false);
    List<JSONObject> all = readings(t);
    title(body, latest(t));
    all.removeIf(x -> !str(x, "unit").equals(str(t, "unit")));
    if (!all.isEmpty()) {
      double base = t.optDouble("baseline", all.get(all.size() - 1).optDouble("value")),
          delta = all.get(0).optDouble("value") - base;
      small(
          body,
          "Baseline "
              + base
              + "   ·   "
              + String.format(Locale.US, "%+.2f", delta)
              + " "
              + str(t, "unit")
              + (base > 0 ? String.format(Locale.US, "   %+.1f%%", delta * 100 / base) : ""));
    }
    if (!str(t, "target").isEmpty())
      small(body, str(t, "direction") + "   ·   Target " + str(t, "target") + " " + str(t, "unit"));
    LinearLayout controls = row(body);
    for (int n : new int[] {30, 90, 180, 0}) {
      TextView v = btn(n == 0 ? "All" : n + "d", () -> drawTrend(t, n));
      if (n == days) v.setTextColor(mint);
      flex(controls, v);
    }
    LocalDate until = LocalDate.now();
    LocalDate first = days == 0 ? start() : until.minusDays(days - 1);
    List<Patterns.Point> points = Patterns.series(t, all, first, until);
    String mode = Patterns.mode(t);
    int span = Patterns.window(t);
    action(
        body,
        "Trend  ·  " + mode + "  ▾",
        () ->
            choose(
                "Smoothing",
                Patterns.MODES,
                v -> {
                  put(t, "smoothing", v);
                  save();
                  redraw();
                }));
    if (!mode.equals(Patterns.RAW)) {
      boolean ema = mode.equals(Patterns.EMA);
      action(
          body,
          (ema ? "Half-life" : "Window") + "  ·  " + span + " days  ▾",
          () ->
              choose(
                  "Calendar days",
                  new String[] {"3", "7", "14", "28", "60", "90", "180", "365"},
                  v -> {
                    put(t, "window", Integer.parseInt(v));
                    save();
                    redraw();
                  }));
      small(
          body,
          ema
              ? "Recent values carry more weight. The weight of older readings halves every "
                  + span
                  + " days."
              : mode.equals(Patterns.MEDIAN)
                  ? "Middle value of recorded days in the last "
                      + span
                      + " days. Useful when a single reading is unusual."
                  : "Average of recorded days in the last "
                      + span
                      + " days. Missing days are excluded.");
    }
    if (Double.isFinite(t.optDouble("target")))
      toggle(
          body,
          "Show target line",
          t.optBoolean("showGoal", true),
          v -> {
            put(t, "showGoal", v);
            changed();
            redraw();
          });
    if (points.isEmpty())
      small(body, "No measurements in this date range for " + str(t, "unit") + ".");
    else {
      TextView readout = text("", 14, ink, true);
      readout.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
      Consumer<Patterns.Point> detail =
          point ->
              readout.setText(
                  pretty(point.date)
                      + "   ·   "
                      + Patterns.num(t, point.value)
                      + " "
                      + str(t, "unit")
                      + (mode.equals(Patterns.RAW)
                          ? ""
                          : "\n"
                              + mode
                              + "   "
                              + Patterns.num(t, point.trend)
                              + " "
                              + str(t, "unit"))
                      + (point.gap ? "\nTrend restarted after a gap." : ""));
      TrendChart chart = new TrendChart(this, t, points, detail);
      body.addView(chart, F, dp(229));
      chart.select(points.size() - 1);
      small(
          body,
          mode.equals(Patterns.RAW)
              ? "Recorded values"
              : "Accent line · trend     Gray · recorded");
      if (Double.isFinite(chart.target)) small(body, "Dashed line · target");
      LinearLayout slider = row(body);
      glyph(slider, "chevron_left", "Earlier reading", () -> chart.select(chart.selected - 1));
      readout.setGravity(Gravity.CENTER);
      flex(slider, readout);
      glyph(slider, "chevron_right", "Later reading", () -> chart.select(chart.selected + 1));
      link(body, "Open selected day", () -> day(points.get(chart.selected).date.toString()));
      small(
          body,
          "Latest reading per day. Breaks show gaps longer than "
              + (2 * Patterns.cadence(t))
              + " days.");
      if (p.optBoolean("autoInsights", true)) label(card(body), Patterns.movement(t, points));
    }
    primary(
        body,
        "Record measurement",
        () ->
            reading(
                t,
                obj(
                    "id",
                    id(),
                    "tid",
                    uid(t),
                    "name",
                    str(t, "name"),
                    "unit",
                    str(t, "unit"),
                    "d",
                    today,
                    "at",
                    System.currentTimeMillis())));
    head(body, "Reading history");
    for (JSONObject x : readings(t))
      if (!LocalDate.parse(str(x, "d")).isBefore(first))
        item(
            body,
            "pencil",
            str(x, "d") + "    " + str(x, "value") + " " + str(x, "unit"),
            str(x, "note"),
            () -> reading(t, copy(x)));
  }

  void reading(JSONObject t, JSONObject x) {
    push(() -> drawReading(t, x));
  }

  void drawReading(JSONObject t, JSONObject x) {
    page(str(t, "name"), () -> drawReading(t, x), false);
    date(body, "Date", LocalDate.parse(str(x, "d")), d -> put(x, "d", d.toString()));
    number(body, x, "value", "Value · " + str(t, "unit"));
    field(body, x, "note", "Note");
    primary(
        body,
        "Save reading",
        () -> {
          if (!active(m, str(x, "d"))
              || str(x, "d").compareTo(today) > 0
              || !Double.isFinite(x.optDouble("value"))) {
            toast("Enter a number and a valid mission date");
            return;
          }
          JSONObject old = find(m, "readings", uid(x));
          if (old != null) arr(m, "readings").remove(list(m, "readings").indexOf(old));
          arr(m, "readings").put(x);
          onBackPressed();
        });
  }

  void review(LocalDate d, String mode) {
    push(() -> report(d, mode));
  }

  void recap(int stage) {
    page("Mission recap", () -> recap(stage), false);
    String[] sections = {
      "Your year", "Commitments", "Free days", "Measurements", "Moments", "Your reflection"
    };
    tag(body, (stage + 1) + " of " + sections.length);
    title(body, sections[stage]);
    Stats totals = stats(m, start(), end(), "");
    if (stage == 0) {
      LinearLayout hero = card(body);
      tag(hero, str(m, "name"));
      add(hero, text(totals.rate(), 42, mint, true), 8);
      label(hero, totals.won + " successful days · " + totals.logged + " recorded");
      small(hero, totals.best + " consecutive days at your best");
      String best = "";
      double high = -1;
      for (LocalDate from = start().withDayOfMonth(1);
          !from.isAfter(end()) && !from.isAfter(LocalDate.now());
          from = from.plusMonths(1)) {
        Stats month = stats(m, from, from.plusMonths(1).minusDays(1), "");
        if (month.total == 0) continue;
        String name = from.format(DateTimeFormatter.ofPattern("MMMM yyyy"));
        double score = (double) month.won / month.total;
        if (score > high) {
          high = score;
          best = name;
        }
        label(body, name + "    " + month.rate());
      }
      if (!best.isEmpty()) small(hero, "Highest recorded success rate · " + best);
      link(body, "Open calendar", () -> go("Calendar"));
    } else if (stage == 1) {
      for (JSONObject q : list(m, "qs")) {
        Stats s = stats(m, start(), end(), uid(q));
        item(
            body,
            q,
            str(q, "label"),
            s.won + " of " + s.total + " met · best streak " + s.best,
            () -> push(() -> insights(start(), end(), uid(q))));
      }
      head(body, "Milestones reached");
      for (String k : str(p, "milestones").split(","))
        try {
          if (totals.won >= Integer.parseInt(k.trim()))
            label(body, "★    " + k.trim() + " successful days");
        } catch (NumberFormatException ignored) {
        }
    } else if (stage == 2) {
      for (JSONObject pool : pools(m)) {
        JSONObject usage = sub(pool, "uses");
        head(body, str(pool, "passName") + " · " + usage.length() + " used");
        for (String k : keys(usage)) action(body, pretty(LocalDate.parse(k)), () -> day(k));
      }
    } else if (stage == 3) {
      if (list(m, "trackers").isEmpty()) small(body, "No measurements configured.");
      for (JSONObject t : list(m, "trackers")) {
        List<JSONObject> history = readings(t);
        String baseline = str(t, "baseline");
        if (baseline.isEmpty() && !history.isEmpty())
          baseline = str(history.get(history.size() - 1), "value");
        item(
            body,
            "activity",
            str(t, "name"),
            (baseline.isEmpty() ? "" : baseline + " → ") + latest(t),
            () -> trackerView(t, 0));
      }
    } else if (stage == 4) {
      Set<String> highlights = new LinkedHashSet<>();
      for (String k : keys(sub(m, "reviews"))) {
        JSONObject v = sub(sub(m, "reviews"), k);
        highlights.add(str(v, "highlight"));
        if (!str(v, "good").isEmpty()) {
          head(body, k);
          label(body, str(v, "good"));
        }
      }
      for (JSONObject n : sorted("moments"))
        if (yes(n, "star") || highlights.contains(uid(n))) moment(body, n);
      link(body, "All moments", () -> go("Moments"));
    } else {
      label(card(body), str(m, "pledge") + " " + str(m, "why"));
      field(body, m, "closingReflection", "What would you tell yourself on day one?")
          .setMinLines(3);
      primary(
          body,
          "Save reflection",
          () -> {
            if (save()) go("Today");
          });
      link(body, "Archive and backup options", () -> push(this::privacy));
    }
    if (stage < sections.length - 1)
      primary(body, "Next · " + sections[stage + 1], () -> recap(stage + 1));
    if (stage > 0) link(body, "Previous", () -> recap(stage - 1));
  }

  void report(LocalDate d, String mode) {
    page("Reviews", () -> report(d, mode), false);
    LinearLayout options = row(body);
    for (String x : new String[] {"Month", "Quarter", "Mission"}) {
      TextView v = btn(x, () -> report(d, x));
      pad(v, 4, 8);
      if (x.equals(mode)) v.setTextColor(mint);
      flex(options, v);
    }
    boolean full = mode.equals("Mission");
    int length = mode.equals("Quarter") ? 3 : 1;
    LocalDate
        from = full ? start() : d.withDayOfMonth(1).minusMonths((d.getMonthValue() - 1) % length),
        to = full ? end() : from.plusMonths(length).minusDays(1);
    if (!full) {
      LinearLayout r = row(body);
      glyph(r, "chevron_left", "Earlier", () -> report(d.minusMonths(length), mode));
      flex(r, text(from.format(DateTimeFormatter.ofPattern("MMM yyyy")), 17, ink, true));
      glyph(r, "chevron_right", "Later", () -> report(d.plusMonths(length), mode));
    }
    String key = mode + from;
    JSONObject x = sub(sub(m, "reviews"), key);
    Stats s = stats(m, from, to, "");
    title(body, s.won + " successful days");
    small(
        body,
        s.rate()
            + " met   ·   "
            + s.logged
            + " logged   ·   "
            + s.free
            + " passes   ·   "
            + s.best
            + " best streak");
    if (!full) {
      Stats prior = stats(m, from.minusMonths(length), from.minusDays(1), "");
      if (prior.total > 0) small(body, "Previous " + mode.toLowerCase() + ": " + prior.rate());
    }
    for (JSONObject q : list(m, "qs")) {
      Stats v = stats(m, from, to, uid(q));
      label(body, str(q, "label") + "    " + v.won + "/" + v.total);
    }
    for (JSONObject t : list(m, "trackers")) {
      List<JSONObject> a = readings(t);
      a.removeIf(
          r ->
              str(r, "d").compareTo(from.toString()) < 0
                  || str(r, "d").compareTo(to.toString()) > 0);
      if (!a.isEmpty())
        label(
            body,
            str(t, "name")
                + "    "
                + str(a.get(a.size() - 1), "value")
                + " → "
                + str(a.get(0), "value")
                + " "
                + str(t, "unit"));
    }
    if (full) {
      action(body, "Explore guided recap", () -> push(() -> recap(0)));
      head(body, "Your pledge");
      label(body, str(m, "pledge") + " " + str(m, "why"));
    }
    observations(from, to, "");
    field(body, x, "good", "What helped?");
    field(body, x, "next", "What will you try next?");
    JSONObject highlight = find(m, "moments", str(x, "highlight"));
    if (highlight != null) moment(body, highlight);
    action(
        body,
        "Choose highlight",
        () -> {
          List<JSONObject> notes = sorted("moments");
          notes.removeIf(
              y ->
                  str(y, "d").compareTo(from.toString()) < 0
                      || str(y, "d").compareTo(to.toString()) > 0);
          if (notes.isEmpty()) {
            toast("No notes in this period");
            return;
          }
          String[] names =
              notes.stream().map(y -> str(y, "d") + " · " + str(y, "text")).toArray(String[]::new);
          choose(
              "Highlight",
              names,
              s1 -> {
                put(x, "highlight", uid(notes.get(Arrays.asList(names).indexOf(s1))));
                changed();
                redraw();
              });
        });
    primary(
        body,
        "Save review",
        () -> {
          put(x, "saved", true);
          save();
          toast("Review saved");
        });
    head(body, "Review archive");
    for (String k : keys(sub(m, "reviews"))) {
      JSONObject v = sub(sub(m, "reviews"), k);
      if (!str(v, "good").isEmpty() || !str(v, "next").isEmpty() || yes(v, "saved")) {
        label(body, k);
        small(body, str(v, "good") + "  " + str(v, "next"));
      }
    }
  }

  void calm(int seconds) {
    page("Calm mode", () -> calm(seconds), false);
    LinearLayout r = row(body);
    for (int x : new int[] {30, 60, 180}) flex(r, btn(x + "s", () -> calm(x)));
    TextView clock = text(seconds + "s", 34, mint, true);
    clock.setGravity(17);
    clock.setBackground(shape((mint & 0xffffff) | 0x22000000, 120));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(180), dp(180));
    lp.gravity = 17;
    lp.setMargins(0, dp(66), 0, dp(56));
    body.addView(clock, lp);
    label(body, "Breathe at your own pace.").setGravity(17);
    int[] left = {seconds};
    boolean[] active = {false};
    TextView start = primary(body, "Begin", () -> {});
    Runnable task =
        new Runnable() {
          public void run() {
            if (!clock.isAttachedToWindow() || !active[0]) return;
            if (!paused) left[0]--;
            clock.setText(left[0] + "s");
            if (left[0] <= 0) {
              pulse();
              active[0] = false;
              start.setText("Restart");
              clock.animate().scaleX(1).scaleY(1);
              return;
            }
            if (!reduce()) {
              float size =
                  1f + .22f * (1 - (float) Math.cos((seconds - left[0]) * Math.PI / 4)) / 2;
              clock.animate().scaleX(size).scaleY(size).setDuration(1000);
            }
            handler.postDelayed(this, 1000);
          }
        };
    click(
        start,
        () -> {
          handler.removeCallbacks(task);
          if (left[0] <= 0) left[0] = seconds;
          active[0] = !active[0];
          start.setText(active[0] ? "Pause" : "Resume");
          if (active[0]) handler.postDelayed(task, 1000);
        });
    if (active(m, today)) link(body, "Capture a moment", () -> note(today, null, null, null));
  }

  void settings() {
    push(this::settingsPage);
  }

  LinearLayout widgetPanel;
  boolean awaitingPin;

  public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (focused
        && awaitingPin
        && body != null
        && body == widgetPanel
        && panel == null
        && !locking
        && !pinClosed) {
      awaitingPin = false;
      LinearLayout before = body;
      handler.postDelayed(
          () -> {
            if (!isDestroyed() && body == before) redraw();
          },
          400);
    }
  }

  void widgetSettings() {
    page("Home screen widgets", this::widgetSettings, false);
    widgetPanel = body;
    small(
        body,
        "Choose a widget to place it on your home screen, then hold its edges to resize. Your"
            + " launcher sets the maximum size.");
    SharedPreferences prefs = Widgets.prefs(this);
    android.appwidget.AppWidgetManager manager =
        android.appwidget.AppWidgetManager.getInstance(this);
    for (int i = 0; i < Widgets.names.length; i++) {
      int kind = i;
      String[] icons = {"check", "activity", "calendar_days"};
      String[] details = {
        "Check in or reopen today’s record",
        "See the current week at a glance",
        "Expand to fill a home screen page"
      };
      item(
          body,
          icons[i],
          Widgets.names[i],
          details[i],
          () -> {
            try {
              if (manager.isRequestPinAppWidgetSupported()
                  && manager.requestPinAppWidget(
                      new ComponentName(this, Widgets.TYPES[kind]), null, null)) {
                awaitingPin = true;
                return;
              }
            } catch (Exception ignored) {
            }
            toast("Long press the home screen, open Widgets and choose Habit Harvest.");
          });
    }
    small(
        body,
        "Green means met, coral means missed and blue means logged without a score. Gold dots mark"
            + " free days. Tap the dates to open Calendar.");
    head(body, "On your home screen");
    boolean found = false;
    for (int i = 0; i < 3; i++)
      for (int id : Widgets.ids(this, i)) {
        found = true;
        LinearLayout c = card(body);
        head(c, Widgets.names[i] + "  ·  #" + id);
        widgetOption(c, prefs, "theme" + id, "Theme", Widgets.styles);
        widgetOption(c, prefs, "link" + id, "Shortcut", Widgets.links);
        toggle(
            c,
            "Hide progress",
            prefs.getBoolean("hide" + id, false),
            enabled -> {
              prefs.edit().putBoolean("hide" + id, enabled).apply();
              Widgets.refresh(this);
            });
      }
    if (!found)
      small(body, "Add a widget first. You can change its theme, shortcut and privacy here.");
    if (Widgets.locked(this)) small(body, "App lock is on. Progress stays hidden on every widget.");
    action(
        body,
        "Refresh widgets",
        () -> {
          Widgets.refresh(this);
          redraw();
        });
  }

  void widgetOption(
      LinearLayout c, SharedPreferences pref, String key, String name, String[] opts) {
    String value = pref.getString(key, opts[0]);
    action(
        c,
        name + "  ·  " + value,
        () ->
            choices(
                name,
                opts,
                value,
                s -> {
                  pref.edit().putString(key, s).apply();
                  Widgets.refresh(this);
                  redraw();
                }));
  }

  void settingsPage() {
    page("Settings", this::settingsPage, false);
    head(body, "Mission");
    for (int i = 0; i < 5; i++) {
      int j = i;
      item(
          body,
          i == 0
              ? str(m, "icon")
              : new String[] {"flag", "target", "list", "ticket", "activity"}[i],
          steps[i],
          "",
          () -> configure(j),
          i == 0 ? iconTint(m) : mint);
    }
    item(
        body,
        "clock",
        "Reminders & check-in",
        yes(p, "notify") ? str(p, "time") : "Daily reminders off",
        () -> push(this::reminders));
    item(body, "sun", "Appearance & motion", str(p, "theme"), () -> push(this::appearance));
    item(body, "menu", "Dashboard & navigation", "", () -> push(this::layout));
    item(
        body,
        "grid",
        "Home screen widgets",
        "Today, Week and Month",
        () -> push(this::widgetSettings));
    item(
        body,
        "lock",
        "Privacy & data",
        "Backups, recovery and archives",
        () -> push(this::privacy));
    item(
        body,
        "lc_file_clock",
        "Change history",
        "Version " + version() + " · Check for updates",
        () -> push(this::versions));
  }

  String version() {
    try {
      return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (Exception e) {
      return "Unknown";
    }
  }

  static int compareVersions(String a, String b) {
    String[] x = a.replaceFirst("^v", "").split("-", 2), y = b.replaceFirst("^v", "").split("-", 2);

    for (int i = 0; i < 3; i++) {
      int c =
          Integer.compare(
              Integer.parseInt(x[0].split("[.]")[i]), Integer.parseInt(y[0].split("[.]")[i]));
      if (c != 0) return c;
    }
    if (x.length != y.length) return x.length == 1 ? 1 : -1;
    if (x.length == 1) return 0;
    return Integer.compare(
        Integer.parseInt(x[1].substring(x[1].lastIndexOf('.') + 1)),
        Integer.parseInt(y[1].substring(y[1].lastIndexOf('.') + 1)));
  }

  static final String REPO = "https://github.com/Parad0x008/habit-harvest";

  static String newest(JSONArray releases, boolean beta) {
    String best = "";
    for (int i = 0; i < releases.length(); i++) {
      JSONObject r = releases.optJSONObject(i);
      if (r == null || yes(r, "draft") || !beta && yes(r, "prerelease")) continue;
      String tag = str(r, "tag_name");
      if (!tag.matches("v[0-9]{1,6}[.][0-9]{1,6}[.][0-9]{1,6}(-beta[.][0-9]{1,6})?")
          || !beta && tag.contains("-")) continue;
      boolean apk = false;
      for (JSONObject f : list(r, "assets")) if (str(f, "name").endsWith(".apk")) apk = true;
      if (apk && (best.isEmpty() || compareVersions(tag, best) > 0)) best = tag;
    }
    return best;
  }

  void openRelease(String suffix) {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO + "/releases" + suffix)));
    } catch (Exception e) {
      toast("Install a browser to open GitHub");
    }
  }

  void versions() {
    page("Change history", this::versions, false);
    String installed = version();
    boolean beta = installed.contains("-");
    LinearLayout c = card(body);
    tag(c, beta ? "Testing · Pre-release" : "Stable");
    head(c, "Habit Harvest " + installed);
    TextView status =
        small(c, "Checks public GitHub releases on request. No journal data is sent.");
    TextView download = action(c, "View on GitHub", () -> openRelease(""));
    download.setVisibility(View.GONE);
    TextView check = primary(c, "Check for updates", () -> {});
    click(
        check,
        () -> {
          check.setEnabled(false);
          status.setText("Checking GitHub…");
          download.setVisibility(View.GONE);
          new Thread(
                  () -> {
                    try {
                      java.net.HttpURLConnection conn =
                          (java.net.HttpURLConnection)
                              new java.net.URL(
                                      "https://api.github.com/repos/Parad0x008/habit-harvest/releases?per_page=30")
                                  .openConnection();
                      conn.setConnectTimeout(8000);
                      conn.setReadTimeout(10000);
                      conn.setInstanceFollowRedirects(false);
                      conn.setUseCaches(false);
                      conn.setRequestProperty("User-Agent", "Habit-Harvest-Android");
                      StringBuilder json = new StringBuilder();
                      try (Reader reader = new InputStreamReader(conn.getInputStream(), "UTF-8")) {
                        char[] chars = new char[4096];
                        int n;
                        while ((n = reader.read(chars)) > 0) {
                          json.append(chars, 0, n);
                          if (json.length() > 4000000) throw new IOException();
                        }
                      } finally {
                        conn.disconnect();
                      }
                      String tag = newest(new JSONArray(json.toString()), beta);
                      if (tag.isEmpty()) throw new IOException();
                      boolean newer = compareVersions(tag, installed) > 0;
                      runOnUiThread(
                          () -> {
                            check.setEnabled(true);
                            status.setText(
                                newer
                                    ? "Available · "
                                        + tag
                                        + (tag.contains("-") ? " (testing)" : " (stable)")
                                    : "Up to date · " + installed);
                            if (newer) {
                              download.setVisibility(View.VISIBLE);
                              click(download, () -> openRelease("/tag/" + tag));
                            }
                          });
                    } catch (Exception e) {
                      runOnUiThread(
                          () -> {
                            check.setEnabled(true);
                            status.setText(
                                "Unable to check GitHub. Check your connection or try again"
                                    + " later.");
                          });
                    }
                  })
              .start();
        });
    link(c, "Browse all releases", () -> openRelease(""));
    String[][] entries = {
      {
        "2.4.0",
        "Today shows Monday through Sunday. Icon and color fixes, drag-to-reorder dashboard, daily"
            + " backups, version history and GitHub update checks. Add resizable Today, Week and"
            + " Month widgets from Settings."
      },
      {"2.3.0", "Habit Harvest branding, searchable icons and 20 colors."},
      {"2.2", "Setup guides, visual pickers and complete monthly calendars."},
      {"2.1", "Offline insights and chart smoothing."},
      {"2.0", "Native Android screens and encrypted records."}
    };
    for (String[] entry : entries) {
      head(body, entry[0]);
      label(body, entry[1]);
    }
    head(body, "Mission activity");
    List<JSONObject> logs = list(m, "audit");
    Collections.reverse(logs);
    if (logs.isEmpty()) small(body, "Rule edits and corrections will appear here.");
    for (JSONObject x : logs) small(body, new Date(x.optLong("at")) + " · " + str(x, "action"));
  }

  void appearance() {
    page("Appearance", this::appearance, false);
    if (!p.has("scale")) put(p, "scale", "1");
    if (!p.has("accent")) put(p, "accent", light ? "#086952" : "#68e6b4");
    select(body, p, "theme", "Theme", "Daylight", "Midnight", "Device");
    select(body, p, "scale", "Text scale", "1", "1.15", "1.3", "1.5", "2");
    select(
        body,
        p,
        "accent",
        "Accent",
        light
            ? new String[] {"#086952", "#1e5496", "#73327a", "#884110"}
            : new String[] {"#68e6b4", "#91bdff", "#f2c66d", "#ff9797"});
    toggle(body, p, "haptic", "Haptics");
    toggle(body, p, "reduced", "Reduce motion");
    toggle(
        body,
        "Start week on Monday",
        p.optInt("week", 1) == 1,
        on -> {
          put(p, "week", on ? 1 : 0);
          changed();
        });
    field(body, p, "milestones", "Milestone day counts, comma separated");
    primary(body, "Done", this::onBackPressed);
  }

  void moveWidget(List<String> order, String key, int to) {
    order.remove(key);
    order.add(to, key);
    put(p, "widgets", new JSONArray(order));
    changed();
    redraw();
  }

  void layout() {
    page("Dashboard", this::layout, false);
    select(body, p, "resurface", "Revisit notes", "Off", "Recent", "Wins", "Starred");
    List<String> w = new ArrayList<>(widgets());
    for (String option : widgetOptions)
      toggle(
          body,
          option,
          w.contains(option),
          on -> {
            if (on) w.add(option);
            else w.remove(option);
            put(p, "widgets", new JSONArray(w));
            changed();
            redraw();
          });
    head(body, "Widget sizes");
    JSONObject sizes = sub(p, "sizes");
    for (String option : w) {
      if (!sizes.has(option)) put(sizes, option, "Standard");
      select(body, sizes, option, "Compact", "Standard", "Expanded");
    }
    toggle(
        body,
        "Automated insights",
        p.optBoolean("autoInsights", true),
        on -> {
          put(p, "autoInsights", on);
          changed();
        });
    head(body, "Dashboard order");
    small(body, "Drag the handle to reorder. Tap a row to move it to the top.");
    LinearLayout group = add(body, box(false), 4);
    for (String key : w) {
      int start = w.indexOf(key);
      LinearLayout line = row(group);
      line.setBackground(shape(surface, 16));
      line.setMinimumHeight(dp(56));
      TextView name = text(key, 15, ink, true);
      pad(name, 12, 8);
      String[] images = {
        "ticket", "activity", "notebook_pen", "feather", "heart", "book", "flame", "star"
      };
      int idx = Arrays.asList(widgetOptions).indexOf(key);
      name.setCompoundDrawables(icon(idx < 0 ? "list" : images[idx], mint, 21), null, null, null);
      name.setCompoundDrawablePadding(dp(12));
      flex(line, name);
      Runnable top = () -> moveWidget(w, key, 0);
      click(line, top);
      line.setContentDescription(key + ", move to top");
      TextView grip =
          glyph(
              line,
              "lc_grip_vertical",
              "Reorder " + key,
              () ->
                  choose(
                      "Move " + key,
                      w.toArray(new String[0]),
                      target -> moveWidget(w, key, w.indexOf(target))));
      grip.setTag("drag" + start);
      grip.setOnTouchListener(
          new View.OnTouchListener() {
            float down;
            boolean dragging;
            int target;

            public boolean onTouch(View v, MotionEvent event) {
              switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                  down = event.getRawY();
                  target = start;
                  dragging = false;
                  v.getParent().requestDisallowInterceptTouchEvent(true);
                  break;
                case MotionEvent.ACTION_MOVE:
                  float delta = event.getRawY() - down;
                  if (!dragging
                      && Math.abs(delta) < ViewConfiguration.get(Main.this).getScaledTouchSlop())
                    return true;
                  dragging = true;
                  line.setElevation(dp(8));
                  line.setBackground(shape(raised, 16));
                  int[] loc = new int[2];
                  scroll.getLocationOnScreen(loc);
                  if (event.getRawY() < loc[1] + dp(42)) scroll.scrollBy(0, -dp(10));
                  if (event.getRawY() > loc[1] + scroll.getHeight() - dp(42))
                    scroll.scrollBy(0, dp(10));
                  group.getLocationOnScreen(loc);
                  float at = event.getRawY() - loc[1];
                  line.setTranslationY(
                      Math.max(
                          -line.getTop(),
                          Math.min(
                              group.getHeight() - line.getBottom(),
                              at - line.getTop() - line.getHeight() / 2)));
                  target = 0;
                  for (int i = 0; i < w.size(); i++)
                    if (at >= group.getChildAt(i).getTop()) target = i;
                  for (int i = 0; i < w.size(); i++)
                    if (i != start)
                      group
                          .getChildAt(i)
                          .setTranslationY(
                              (i > start && i <= target ? -1 : i < start && i >= target ? 1 : 0)
                                  * (line.getHeight() + dp(8)));
                  break;
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_UP:
                  v.getParent().requestDisallowInterceptTouchEvent(false);
                  boolean cancelled = event.getActionMasked() == MotionEvent.ACTION_CANCEL;
                  if (cancelled || dragging) {
                    int dest = target;
                    handler.post(
                        () -> {
                          if (!line.isAttachedToWindow()) return;
                          if (cancelled) redraw();
                          else moveWidget(w, key, dest);
                        });
                  } else v.performClick();
                  break;
              }
              return true;
            }
          });
    }
    head(body, "Navigation");
    if (!p.has("dock"))
      put(p, "dock", new JSONArray(Arrays.asList("Calendar", "Moments", "Insights")));
    JSONArray a = arr(p, "dock");
    for (int i = 0; i < 3; i++) {
      int j = i;
      action(
          body,
          "Slot " + (i + 1) + "   ·   " + a.optString(i),
          () ->
              choose(
                  "Shortcut",
                  new String[] {"Calendar", "Moments", "Insights", "Trackers", "Free days"},
                  s -> {
                    try {
                      for (int k = 0; k < 3; k++)
                        if (a.optString(k).equals(s)) a.put(k, a.optString(j));
                      a.put(j, s);
                    } catch (Exception ignored) {
                    }
                    changed();
                    redraw();
                  }));
    }
  }

  void reminders() {
    page("Reminders", this::reminders, false);
    routine(p);
    primary(
        body,
        "Save & enable",
        () -> {
          save();
          sync(true);
          redraw();
        });
    small(
        body,
        (getSystemService(NotificationManager.class).areNotificationsEnabled()
                ? "Notifications allowed"
                : "Notifications blocked")
            + " · "
            + ZoneId.systemDefault()
            + "\n"
            + (Build.VERSION.SDK_INT >= 31
                    && !getSystemService(AlarmManager.class).canScheduleExactAlarms()
                ? "Approximate"
                : "Exact access")
            + " · Next "
            + sp.getString("next", "—"));
    action(body, "Test notification", () -> Alarm.show(this, "Reminder test", "home"));
    action(
        body,
        "Notification settings",
        () ->
            startActivity(
                new Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                    .putExtra("android.provider.extra.APP_PACKAGE", getPackageName())));
    if (Build.VERSION.SDK_INT >= 31)
      action(
          body,
          "Android alarm timing",
          () -> {
            try {
              startActivity(
                  new Intent(
                      "android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                      Uri.parse("package:" + getPackageName())));
            } catch (Exception ex) {
              toast("See Alarms & reminders in Android settings");
            }
          });
  }

  AlertDialog pinDialog;
  boolean pinClosed = false;
  int pinEpoch = 0;

  void configurePin() {
    if (sp.contains("pin")) {
      confirm(
          "Remove app PIN?",
          "You can still use Android device unlock.",
          () -> {
            sp.edit().remove("pin").remove("retry").remove("misses").commit();
            Widgets.refresh(this);
            if (!sp.getBoolean("lock", false))
              getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            redraw();
          });
      return;
    }
    LinearLayout l = box(false);
    pad(l, 22, 10);
    EditText pin = new EditText(this), repeat = new EditText(this);
    for (EditText v : new EditText[] {pin, repeat}) {
      v.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
      v.setFilters(new InputFilter[] {new InputFilter.LengthFilter(8)});
      v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
      add(l, v, 4);
    }
    pin.setHint("6 to 8 digits");
    repeat.setHint("Repeat PIN");
    AlertDialog setup =
        new AlertDialog.Builder(this)
            .setTitle("Set app PIN")
            .setMessage(
                "Keep your PIN safe. Without it you may need to reinstall and restore a backup.")
            .setView(l)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Set PIN", null)
            .create();
    setup.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    setup.show();
    setup
        .getButton(-1)
        .setOnClickListener(
            v -> {
              String value = pin.getText().toString();
              if (!value.matches("[0-9]{6,8}") || !value.equals(repeat.getText().toString())) {
                repeat.setError("Enter matching 6 to 8 digit PINs");
                return;
              }
              setup.dismiss();
              async(
                  () -> Vault.seal(Vault.encrypt("mission-pin", value)),
                  token -> {
                    if (!sp.edit().putString("pin", token).commit()) {
                      toast("Could not save PIN");
                      return;
                    }
                    Widgets.refresh(this);
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                    toast("PIN enabled");
                    redraw();
                  });
            });
  }

  void gate() {
    if (!sp.contains("pin") || pinDialog != null) return;
    pinClosed = true;
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    shell.setVisibility(View.INVISIBLE);
    EditText field = new EditText(this);
    field.setHint("App PIN");
    field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(8)});
    int epoch = ++pinEpoch;
    pinDialog =
        new AlertDialog.Builder(this)
            .setTitle("Unlock Habit Harvest")
            .setCancelable(false)
            .setView(field)
            .setPositiveButton("Unlock", null)
            .setNegativeButton("Close", (x, i) -> finish())
            .create();
    pinDialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    pinDialog.show();
    pinDialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              long wait = sp.getLong("retry", 0) - System.currentTimeMillis();
              if (wait > 0) {
                field.setError("Try again in " + (1 + wait / 1000) + " seconds");
                return;
              }
              String input = field.getText().toString();
              if (input.length() < 6) {
                field.setError("Enter your PIN");
                return;
              }
              v.setEnabled(false);
              String token = sp.getString("pin", "");
              new Thread(
                      () -> {
                        boolean ok = false;
                        try {
                          ok = Vault.decrypt(parse(Vault.open(token)), input).equals("mission-pin");
                        } catch (Exception ignored) {
                        }
                        final boolean verified = ok;
                        if (!verified) {
                          int attempts = sp.getInt("misses", 0) + 1;
                          sp.edit()
                              .putInt("misses", attempts)
                              .putLong(
                                  "retry",
                                  System.currentTimeMillis() + (attempts >= 5 ? 30000L : 0))
                              .commit();
                        }
                        runOnUiThread(
                            () -> {
                              if (epoch != pinEpoch || isDestroyed() || pinDialog == null) return;
                              v.setEnabled(true);
                              if (!verified) {
                                field.setText("");
                                field.setError("Incorrect PIN");
                                return;
                              }
                              sp.edit().remove("misses").remove("retry").apply();
                              pinClosed = false;
                              pinDialog.dismiss();
                              pinDialog = null;
                              shell.setVisibility(View.VISIBLE);
                            });
                      })
                  .start();
            });
  }

  public static class Daily extends android.app.job.JobService {
    static final int ID = 7422;
    static final String KEY = "dailyCopies";

    static File dir(Context c) {
      return new File(c.getNoBackupFilesDir(), "daily");
    }

    static List<String> dates(Context c) {
      List<String> names = new ArrayList<>();
      String[] files = dir(c).list();
      if (files != null)
        for (String name : files) if (name.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) names.add(name);
      Collections.sort(names, Collections.reverseOrder());
      return names;
    }

    static void schedule(Context c, boolean enabled) {
      android.app.job.JobScheduler scheduler =
          c.getSystemService(android.app.job.JobScheduler.class);
      if (!enabled) {
        scheduler.cancel(ID);
        return;
      }
      if (scheduler.getPendingJob(ID) == null) {
        android.app.job.JobInfo job =
            new android.app.job.JobInfo.Builder(ID, new ComponentName(c, Daily.class))
                .setPersisted(true)
                .setPeriodic(86400000L)
                .build();
        require(scheduler.schedule(job) == 1, "Cannot schedule daily backup");
      }
    }

    static synchronized void clear(Context c) {
      for (String name : dates(c)) new android.util.AtomicFile(new File(dir(c), name)).delete();
      c.getSharedPreferences("mission", 0).edit().remove("dailyStamp").apply();
    }

    static synchronized void write(Context c, String encrypted, String date) throws Exception {
      require(
          encrypted.startsWith("M2.") && parse(Vault.open(encrypted)).has("m"), "No saved mission");
      File directory = dir(c);
      if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException();
      android.util.AtomicFile file = new android.util.AtomicFile(new File(directory, date));
      FileOutputStream stream = file.startWrite();
      try {
        stream.write(encrypted.getBytes("UTF-8"));
        file.finishWrite(stream);
      } catch (Exception e) {
        file.failWrite(stream);
        throw e;
      }
      List<String> names = dates(c);
      for (int i = 7; i < names.size(); i++)
        new android.util.AtomicFile(new File(directory, names.get(i))).delete();
      c.getSharedPreferences("mission", 0)
          .edit()
          .putString("dailyStamp", date)
          .remove("dailyError")
          .apply();
    }

    static synchronized boolean backup(Context c, boolean manual) {
      SharedPreferences prefs = c.getSharedPreferences("mission", 0);
      String date = LocalDate.now().toString();
      if (!manual
          && (!prefs.getBoolean(KEY, false) || date.equals(prefs.getString("dailyStamp", ""))))
        return true;
      try (SQLiteDatabase db =
          SQLiteDatabase.openDatabase(
              c.getDatabasePath("daily").getPath(), null, SQLiteDatabase.OPEN_READONLY)) {
        StringBuilder data = new StringBuilder();
        try (Cursor row =
            db.rawQuery("SELECT substr(data,1,100000),length(data) FROM state WHERE id=1", null)) {
          if (!row.moveToFirst()) return false;
          data.append(row.getString(0));
          int length = row.getInt(1);
          for (int i = 100001; i <= length; i += 100000)
            try (Cursor chunk =
                db.rawQuery(
                    "SELECT substr(data,?,100000) FROM state WHERE id=1", new String[] {"" + i})) {
              if (!chunk.moveToFirst()) return false;
              data.append(chunk.getString(0));
            }
        }
        write(c, data.toString(), date);
        return true;
      } catch (Exception problem) {
        prefs.edit().putBoolean("dailyError", true).apply();
        return false;
      }
    }

    public boolean onStartJob(android.app.job.JobParameters params) {
      new Thread(() -> jobFinished(params, !backup(this, false))).start();
      return true;
    }

    public boolean onStopJob(android.app.job.JobParameters params) {
      return true;
    }
  }

  void makeDaily() {
    if (!save()) return;
    LinearLayout screen = body;
    new Thread(
            () -> {
              boolean ok = Daily.backup(getApplicationContext(), true);
              runOnUiThread(
                  () -> {
                    if (!isDestroyed() && screen == body) {
                      toast(ok ? "Daily backup saved" : "Backup failed. Check device storage.");
                      redraw();
                    }
                  });
            })
        .start();
  }

  void backupControls() {
    head(body, "Backup & restore");
    toggle(
        body,
        "Automatic daily backup",
        sp.getBoolean(Daily.KEY, false),
        enabled -> {
          try {
            Daily.schedule(this, enabled);
            sp.edit().putBoolean(Daily.KEY, enabled).apply();
            if (enabled) makeDaily();
            else redraw();
          } catch (Exception e) {
            toast("Could not schedule backup");
            redraw();
          }
        });
    small(
        body,
        "Seven encrypted daily copies on this phone. Android may delay a backup. Uninstalling"
            + " removes these copies. Export an encrypted backup to keep it separately.");
    if (sp.getBoolean("dailyError", false))
      small(body, "Last backup failed. Check storage and try again.").setTextColor(coral);
    item(
        body,
        "lc_archive",
        "Back up now",
        sp.contains("dailyStamp")
            ? "Last saved " + sp.getString("dailyStamp", "")
            : "No daily copies yet",
        this::makeDaily);
  }

  void dailyCopies() {
    List<String> dates = Daily.dates(this);
    if (dates.isEmpty()) return;
    head(body, "Daily copies");
    for (String date : dates)
      item(
          body,
          "calendar_days",
          pretty(LocalDate.parse(date)),
          "Review and restore",
          () -> {
            try {
              preview(
                  unpack(
                      new String(
                          new android.util.AtomicFile(new File(Daily.dir(this), date)).readFully(),
                          "UTF-8")));
            } catch (Exception e) {
              toast("Could not read this copy");
            }
          });
    link(
        body,
        "Delete daily copies",
        () ->
            confirm(
                "Delete all daily copies?",
                "Your current mission stays on this phone.",
                () -> {
                  Daily.clear(this);
                  redraw();
                }));
  }

  void privacy() {
    page("Privacy & data", this::privacy, false);
    action(body, sp.contains("pin") ? "Remove app PIN" : "Set app PIN", this::configurePin);
    toggle(
        body,
        "Use device unlock",
        sp.getBoolean("lock", false),
        enabled -> {
          if (enabled && !getSystemService(KeyguardManager.class).isDeviceSecure()) {
            toast("Configure a screen lock first");
            redraw();
            return;
          }
          sp.edit().putBoolean("lock", enabled).apply();
          Widgets.refresh(this);
          if (enabled) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
          else if (!sp.contains("pin"))
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        });
    small(
        body,
        "Local records are encrypted with a device key. Export before clearing storage or"
            + " uninstalling.");
    backupControls();
    primary(
        body,
        "Encrypted backup",
        () ->
            password(
                pass -> {
                  String data = copy(put(root, "format", 1)).toString();
                  async(() -> Vault.encrypt(data, pass), s -> export("Backup", s));
                }));
    action(
        body,
        "Plain JSON backup",
        () ->
            confirm(
                "Unencrypted file",
                "Includes your personal notes and history.",
                () -> export("Full", put(root, "format", 1).toString())));
    action(
        body,
        "Export template",
        () ->
            confirm(
                "Share settings only?",
                "Check custom question wording before sharing. Notes, measurements and pass use are"
                    + " excluded.",
                () -> export("Template", obj("format", 1, "template", template(m)).toString())));
    action(
        body,
        "CSV report",
        () ->
            choose(
                "Include journal text?",
                new String[] {"Records only", "Include notes"},
                v -> export("CSV", csv(v.startsWith("Include")))));
    recovery();
    action(
        body,
        "Archive mission",
        () ->
            confirm(
                "Archive mission?",
                "Reopen it or duplicate its configuration from setup.",
                () -> {
                  arr(root, "archives").put(m);
                  root.remove("m");
                  root.remove("setup");
                  bind();
                  save();
                  sync(false);
                  go("Today");
                }));
    link(
            body,
            "Reset all data",
            () ->
                prompt(
                    "Type RESET to delete all missions",
                    "",
                    s -> {
                      if (!s.equals("RESET")) return;
                      root = obj();
                      sp.edit()
                          .remove("pin")
                          .remove("lock")
                          .remove("retry")
                          .remove("misses")
                          .apply();
                      purge();
                      bind();
                      save();
                      sync(false);
                      go("Today");
                    }))
        .setTextColor(coral);
  }

  void recovery() {
    action(body, "Import or restore", this::importFile);
    dailyCopies();
    head(body, "Recovery snapshots");
    small(body, "Two recent daily copies plus a safety copy before restore.");
    for (int i = 2; i <= 4; i++) {
      int j = i;
      if (!read(j).isEmpty())
        action(
            body,
            j == 4 ? "Before restore" : j == 2 ? "Most recent snapshot" : "Earlier snapshot",
            () -> {
              try {
                preview(unpack(read(j)));
              } catch (Exception ex) {
                toast("Cannot open snapshot");
              }
            });
    }
  }

  void password(Consumer<String> fn) {
    EditText e = new EditText(this);
    e.setInputType(129);
    new AlertDialog.Builder(this)
        .setTitle("Backup password")
        .setMessage("Use at least 8 characters. A lost password cannot be recovered.")
        .setView(e)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Continue",
            (d, i) -> {
              String s = e.getText().toString();
              if (s.length() >= 8) fn.accept(s);
              else toast("Use at least 8 characters");
            })
        .show();
  }

  void async(Callable<String> work, Consumer<String> then) {
    toast("Working…");
    new Thread(
            () -> {
              try {
                String result = work.call();
                runOnUiThread(
                    () -> {
                      if (!isDestroyed()) then.accept(result);
                    });
              } catch (Exception e) {
                runOnUiThread(() -> toast("Check your password and backup file"));
              }
            })
        .start();
  }

  String csv(boolean notes) {
    StringBuilder s = new StringBuilder("Date,Question,Value,Unit\r\n");
    for (String d : keys(sub(m, "days")))
      for (JSONObject q : cards(m, d, false))
        csvRow(s, d, str(q, "label"), str(sub(sub(sub(m, "days"), d), "a"), uid(q)), "");
    for (JSONObject r : list(m, "readings"))
      csvRow(s, str(r, "d"), str(r, "name"), str(r, "value"), str(r, "unit"));
    if (notes)
      for (JSONObject n : list(m, "moments"))
        csvRow(s, str(n, "d"), uidText(n), str(n, "text"), "");
    return s.toString();
  }

  void csvRow(StringBuilder s, String... cells) {
    int i = 0;
    for (String v : cells) {
      if (i++ > 0) s.append(",");
      s.append('"');
      if (v.matches("(?s)^[=+@\\-\\t\\r].*")) s.append("'");
      s.append(v.replace("\"", "\"\"")).append('"');
    }
    s.append("\r\n");
  }

  void export(String name, String data) {
    exportText = data;
    boolean csv = name.equals("CSV");
    startActivityForResult(
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .setType(csv ? "text/csv" : "application/json")
            .putExtra(Intent.EXTRA_TITLE, "Habit-Harvest-" + name + (csv ? ".csv" : ".json")),
        1);
  }

  void importFile() {
    startActivityForResult(
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE),
        2);
  }

  protected void onActivityResult(int code, int result, Intent data) {
    super.onActivityResult(code, result, data);
    if (code == 3) {
      locking = false;
      if (result == RESULT_OK) {
        if (sp.contains("pin")) gate();
        else shell.setVisibility(View.VISIBLE);
      } else finish();
      return;
    }
    if (result != RESULT_OK || data == null || data.getData() == null) {
      exportText = null;
      return;
    }
    try {
      if (code == 1 && exportText != null) {
        try (OutputStream os = getContentResolver().openOutputStream(data.getData())) {
          os.write(exportText.getBytes("UTF-8"));
        }
        exportText = null;
        toast("File saved");
      }
      if (code == 2) {
        StringBuilder b = new StringBuilder();
        try (Reader r =
            new InputStreamReader(getContentResolver().openInputStream(data.getData()), "UTF-8")) {
          char[] buf = new char[8192];
          int n;
          while ((n = r.read(buf)) > 0) {
            b.append(buf, 0, n);
            require(b.length() < 32000000, "File too large");
          }
        }
        JSONObject x = parse(b.toString());
        if (x.has("encrypted"))
          password(pass -> async(() -> Vault.decrypt(x, pass), s -> preview(parse(s))));
        else if (x.optInt("format") == 1) preview(x);
        else toast("Unsupported format");
      }
    } catch (Exception e) {
      toast("Unable to open file. Data unchanged.");
    }
  }

  void preview(JSONObject x) {
    try {
      boolean template = x.has("template");
      JSONObject v = x.optJSONObject(template ? "template" : "m");
      validate(v);
      if (!template) for (JSONObject z : list(x, "archives")) validate(z);
      confirm(
          template ? "Import template?" : "Restore full backup?",
          str(v, "name")
              + " · "
              + str(v, "start")
              + "\n"
              + sub(v, "days").length()
              + " days · "
              + list(v, "moments").size()
              + " moments\n"
              + (template
                  ? "Current mission will be archived."
                  : "Current records will be replaced."),
          () -> {
            JSONObject old = root;
            if (ready) backupSnapshot();
            ready = true;
            if (template) {
              if (m != null) arr(root, "archives").put(m);
              root.remove("m");
              put(root, "setup", put(template(v), "id", id()));
              bind();
              sync(false);
              go("Today");
              builder(0);
              save();
            } else {
              root = x;
              bind();
              if (!save()) {
                root = old;
                bind();
                return;
              }
              sync(true);
              go("Today");
            }
          });
    } catch (Exception e) {
      toast("Invalid backup. Nothing changed.");
    }
  }

  public static class Alarm extends BroadcastReceiver {
    static int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;

    static SharedPreferences prefs(Context c) {
      return c.getSharedPreferences("mission", 0);
    }

    static PendingIntent pi(Context c, String action) {
      return PendingIntent.getBroadcast(c, 0, new Intent(c, Alarm.class).setAction(action), flags);
    }

    static void plan(Context c) {
      SharedPreferences sp = prefs(c);
      AlarmManager am = c.getSystemService(AlarmManager.class);
      am.cancel(pi(c, "fire"));
      sp.edit().remove("next").apply();
      try {
        JSONObject o = parse(sp.getString("config", "{}"));
        if (!o.has("start")) {
          c.getSystemService(NotificationManager.class).cancel(365);
          return;
        }
        if (arr(o, "done").toString().contains(LocalDate.now().toString())
            && sp.getBoolean("dailyShowing", false))
          c.getSystemService(NotificationManager.class).cancel(365);
        Map.Entry<LocalDateTime, Set<String>> next =
            Schedule.next(o, LocalDateTime.now(), sp.getLong("snooze", 0));
        if (next == null) return;
        long when = next.getKey().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        String dest = next.getValue().size() == 1 ? next.getValue().iterator().next() : "group";
        sp.edit()
            .putString("next", next.getKey().toString())
            .putString("dest", dest)
            .putString("group", String.join(",", next.getValue()))
            .commit();
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
          am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi(c, "fire"));
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi(c, "fire"));
      } catch (Exception e) {
        sp.edit().putString("next", "Check reminder settings").apply();
      }
    }

    static void show(Context c, String title, String dest) {
      NotificationManager nm = c.getSystemService(NotificationManager.class);
      nm.createNotificationChannel(new NotificationChannel("daily", "Mission reminders", 3));
      Intent i =
          new Intent(c, Main.class)
              .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      boolean daily = dest.equals("daily");
      i.putExtra("date", daily ? LocalDate.now().toString() : dest);
      Notification.Builder b =
          new Notification.Builder(c, "daily")
              .setSmallIcon(R.drawable.mark)
              .setContentTitle(title)
              .setContentText("Open Habit Harvest")
              .setAutoCancel(true)
              .setContentIntent(PendingIntent.getActivity(c, 1, i, flags));
      if (daily)
        b.addAction(new Notification.Action.Builder(null, "Snooze", pi(c, "later")).build());
      prefs(c).edit().putBoolean("dailyShowing", daily).apply();
      if (nm.areNotificationsEnabled()) nm.notify(365, b.build());
    }

    public void onReceive(Context c, Intent i) {
      SharedPreferences sp = prefs(c);
      Widgets.refresh(c);
      if ("later".equals(i.getAction())) {
        int delay = parse(sp.getString("config", "{}")).optInt("snooze", 15);
        sp.edit().putLong("snooze", System.currentTimeMillis() + delay * 60000L).apply();
        c.getSystemService(NotificationManager.class).cancel(365);
      }
      if ("fire".equals(i.getAction())
          && sp.getString("next", "").startsWith(LocalDate.now().toString())) {
        String d = sp.getString("dest", "home");
        sp.edit().putString("deliveredGroup", sp.getString("group", "")).apply();
        show(
            c,
            d.equals("daily")
                ? "Time for your check-in"
                : d.equals("review")
                    ? "Monthly review"
                    : d.equals("tracker")
                        ? "Record a measurement"
                        : d.equals("backup")
                            ? "Back up your mission"
                            : d.equals("pass") ? "New allowance period" : "Your reminders",
            d);
      }
      plan(c);
    }
  }
}
