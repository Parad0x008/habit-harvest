package app.mission365.daily;

import static app.mission365.daily.Patterns.*;
import static java.time.temporal.ChronoUnit.DAYS;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.view.*;
import java.time.format.*;
import java.util.*;
import org.json.JSONObject;

final class TrendChart extends View {
  final Main ui;
  final List<Point> data;
  final JSONObject tracker;
  final boolean smooth;
  final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
  double low, high, target;
  int selected;
  float left, right, top, bottom;
  final java.util.function.Consumer<Point> change;

  TrendChart(
      Main ui, JSONObject tracker, List<Point> data, java.util.function.Consumer<Point> change) {
    super(ui);
    this.ui = ui;
    this.tracker = tracker;
    this.data = data;
    this.change = change;
    selected = data.size() - 1;
    smooth = !mode(tracker).equals(RAW);
    target = tracker.optBoolean("showGoal", true) ? tracker.optDouble("target") : Double.NaN;
    low = Double.POSITIVE_INFINITY;
    high = Double.NEGATIVE_INFINITY;
    for (Point point : data) {
      low = Math.min(low, Math.min(point.value, point.trend));
      high = Math.max(high, Math.max(point.value, point.trend));
    }
    if (Double.isFinite(target)) {
      low = Math.min(low, target);
      high = Math.max(high, target);
    }
    double pad = high == low ? Math.max(1, Math.abs(high) * .03) : (high - low) * .12;
    low -= pad;
    high += pad;
    setBackground(ui.shape(ui.surface, 18));
    setFocusable(true);
    setClickable(true);
    setContentDescription("Measurements by date. Tap a point or use the date controls below.");
  }

  float x(int i) {
    long span = DAYS.between(data.get(0).date, data.get(data.size() - 1).date);
    return span == 0
        ? (left + right) / 2
        : left + (right - left) * DAYS.between(data.get(0).date, data.get(i).date) / span;
  }

  float y(double v) {
    return (float) (bottom - (v - low) / (high - low) * (bottom - top));
  }

  void select(int i) {
    selected = Math.max(0, Math.min(data.size() - 1, i));
    change.accept(data.get(selected));
    invalidate();
  }

  protected void onDraw(Canvas c) {
    super.onDraw(c);
    pen.setTypeface(ui.regular);
    pen.setTextSize(ui.dp(11));
    pen.setStrokeCap(Paint.Cap.ROUND);
    left =
        Math.min(
            getWidth() * .35f,
            ui.dp(20)
                + Math.max(
                    pen.measureText(num(tracker, high)), pen.measureText(num(tracker, low))));
    right = getWidth() - ui.dp(18);
    top = ui.dp(22);
    bottom = getHeight() - ui.dp(38);
    pen.setTextAlign(Paint.Align.RIGHT);
    for (int i = 0; i <= 3; i++) {
      double tick = low + (high - low) * i / 3;
      float ty = y(tick);
      pen.setStrokeWidth(ui.dp(1));
      pen.setColor(ui.line);
      c.drawLine(left, ty, right, ty, pen);
      pen.setColor(ui.subtle);
      c.drawText(num(tracker, tick), left - ui.dp(9), ty + ui.dp(4), pen);
    }
    DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM d");
    pen.setTextAlign(Paint.Align.LEFT);
    c.drawText(data.get(0).date.format(fmt), left, bottom + ui.dp(23), pen);
    pen.setTextAlign(Paint.Align.RIGHT);
    if (data.size() > 1)
      c.drawText(data.get(data.size() - 1).date.format(fmt), right, bottom + ui.dp(23), pen);
    if (Double.isFinite(target)) {
      pen.setColor(ui.gold);
      pen.setStrokeWidth(ui.dp(1.5f));
      pen.setPathEffect(new DashPathEffect(new float[] {ui.dp(5), ui.dp(4)}, 0));
      c.drawLine(left, y(target), right, y(target), pen);
      pen.setPathEffect(null);
    }
    pen.setColor(ui.subtle);
    pen.setAlpha(115);
    pen.setStrokeWidth(ui.dp(1));
    c.drawLine(x(selected), top, x(selected), bottom, pen);
    for (int layer = 0; layer <= (smooth ? 1 : 0); layer++) {
      float last = 0;
      pen.setColor(layer == 0 && smooth ? ui.subtle : ui.mint);
      pen.setAlpha(layer == 0 && smooth ? 145 : 255);
      pen.setStrokeWidth(ui.dp(layer == 0 && smooth ? 1 : 2.5f));
      for (int i = 0; i < data.size(); i++) {
        Point pt = data.get(i);
        float ty = y(layer == 0 ? pt.value : pt.trend);
        if (i > 0 && !pt.gap) c.drawLine(x(i - 1), last, x(i), ty, pen);
        if (data.size() < 75 || pt.gap || i == selected)
          c.drawCircle(x(i), ty, ui.dp(i == selected ? 5 : 2.5f), pen);
        last = ty;
      }
    }
  }

  public boolean onTouchEvent(MotionEvent event) {
    if (event.getActionMasked() == MotionEvent.ACTION_DOWN
        || event.getActionMasked() == MotionEvent.ACTION_MOVE
        || event.getActionMasked() == MotionEvent.ACTION_UP) {
      int closest = 0;
      float pointer = event.getX();
      for (int i = 1; i < data.size(); i++)
        if (Math.abs(x(i) - pointer) < Math.abs(x(closest) - pointer)) closest = i;
      if (closest != selected) select(closest);
    }
    if (event.getActionMasked() == MotionEvent.ACTION_UP) performClick();
    return true;
  }

  public boolean performClick() {
    super.performClick();
    change.accept(data.get(selected));
    return true;
  }
}
