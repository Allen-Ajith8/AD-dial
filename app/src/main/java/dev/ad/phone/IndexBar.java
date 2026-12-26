package dev.ad.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.Arrays;

final class IndexBar extends View {
 static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ#";
 final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
 final int[] letterStart = new int[LETTERS.length()];
 final int[] letterEnd = new int[LETTERS.length()];
 final int baseColor;
 final float baseSize;
 int active = -1;
 int lastPos = -1;
 Listener listener;

 interface Listener {
  void onScrub(char letter, int adapterPos, float fingerY);
  void onRelease();
 }

 IndexBar(Context ctx, int color, float textSizePx) {
  super(ctx);
  baseColor = color;
  baseSize = textSizePx;
  paint.setColor(color);
  paint.setTextAlign(Paint.Align.CENTER);
  paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
  paint.setTextSize(textSizePx);
  Arrays.fill(letterStart, -1);
  Arrays.fill(letterEnd, -1);
 }

 void index(String[] rows, int start, int end) {
  Arrays.fill(letterStart, -1);
  Arrays.fill(letterEnd, -1);
  int count = Math.max(0, end - start);
  for (int i = start; i < end && i < rows.length; i++) {
   String line = rows[i];
   if (line.startsWith("alpha\t") && line.length() > 6) {
    char ch = Character.toUpperCase(line.charAt(6));
    int idx = LETTERS.indexOf(ch);
    if (idx < 0) idx = LETTERS.length() - 1;
    if (letterStart[idx] < 0) letterStart[idx] = i - start;
   }
  }
  int prevIdx = -1;
  for (int i = 0; i < LETTERS.length(); i++) {
   if (letterStart[i] >= 0) {
    if (prevIdx >= 0) letterEnd[prevIdx] = Math.max(letterStart[prevIdx], letterStart[i] - 1);
    prevIdx = i;
   }
  }
  if (prevIdx >= 0) letterEnd[prevIdx] = Math.max(letterStart[prevIdx], count - 1);
  invalidate();
 }

 private int nearestBoundary(int idx) {
  if (letterStart[idx] >= 0) return letterStart[idx];
  for (int d = 1; d < LETTERS.length(); d++) {
   if (idx + d < LETTERS.length() && letterStart[idx + d] >= 0) return letterStart[idx + d];
   if (idx - d >= 0 && letterEnd[idx - d] >= 0) return letterEnd[idx - d];
  }
  return -1;
 }

 @Override
 protected void onDraw(Canvas c) {
  int h = getHeight(), w = getWidth();
  if (h <= 0 || w <= 0) return;
  float pad = baseSize * 0.8f;
  float usable = Math.max(1f, h - pad * 2f);
  float step = usable / LETTERS.length();
  float cx = w * 0.5f;
  Paint.FontMetrics fm = paint.getFontMetrics();
  float baselineOffset = -(fm.ascent + fm.descent) * 0.5f;
  for (int i = 0; i < LETTERS.length(); i++) {
   boolean isActive = (i == active);
   paint.setTextSize(isActive ? baseSize * 1.35f : baseSize);
   paint.setColor(baseColor);
   paint.setAlpha(isActive ? 255 : (letterStart[i] >= 0 ? 235 : 130));
   float cy = pad + step * (i + 0.5f);
   c.drawText(LETTERS, i, i + 1, cx, cy + baselineOffset, paint);
  }
 }

 @Override
 public boolean onTouchEvent(MotionEvent e) {
  int action = e.getActionMasked();
  if (action == MotionEvent.ACTION_DOWN) {
   if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
   lastPos = -1;
  }
  if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
   int h = getHeight();
   if (h <= 0) return true;
   float pad = baseSize * 0.8f;
   float usable = Math.max(1f, h - pad * 2f);
   float frac = Math.max(0f, Math.min(0.9999f, (e.getY() - pad) / usable));
   float exact = frac * LETTERS.length();
   int idx = Math.max(0, Math.min(LETTERS.length() - 1, (int) exact));
   float within = Math.max(0f, Math.min(1f, exact - idx));
   int pos;
   if (letterStart[idx] >= 0) {
    pos = letterStart[idx] + Math.round(within * Math.max(0, letterEnd[idx] - letterStart[idx]));
   } else {
    pos = nearestBoundary(idx);
   }
   boolean letterChanged = (idx != active);
   if (letterChanged) {
    active = idx;
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    invalidate();
   }
   if (listener != null && (letterChanged || pos != lastPos || action == MotionEvent.ACTION_MOVE)) {
    lastPos = pos;
    listener.onScrub(LETTERS.charAt(idx), pos, e.getY());
   }
   return true;
  }
  if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
   if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
   active = -1;
   lastPos = -1;
   invalidate();
   if (listener != null) listener.onRelease();
   return true;
  }
  return super.onTouchEvent(e);
 }
}
