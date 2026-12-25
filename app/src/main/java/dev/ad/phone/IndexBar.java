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
 final int[] letterPos = new int[LETTERS.length()];
 final int baseColor;
 final float baseSize;
 int active = -1;
 Listener listener;

 interface Listener {
  void onLetter(char letter, int adapterPos, float yFraction);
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
  Arrays.fill(letterPos, -1);
 }

 void index(String[] rows, int start, int end) {
  Arrays.fill(letterPos, -1);
  for (int i = start; i < end && i < rows.length; i++) {
   String line = rows[i];
   if (line.startsWith("alpha\t") && line.length() > 6) {
    char ch = Character.toUpperCase(line.charAt(6));
    int idx = LETTERS.indexOf(ch);
    if (idx < 0) idx = LETTERS.length() - 1;
    if (letterPos[idx] < 0) letterPos[idx] = i - start;
   }
  }
  invalidate();
 }

 private int nearestPos(int idx) {
  if (letterPos[idx] >= 0) return letterPos[idx];
  for (int d = 1; d < LETTERS.length(); d++) {
   if (idx + d < LETTERS.length() && letterPos[idx + d] >= 0) return letterPos[idx + d];
   if (idx - d >= 0 && letterPos[idx - d] >= 0) return letterPos[idx - d];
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
   paint.setAlpha(isActive ? 255 : (letterPos[i] >= 0 ? 235 : 130));
   float cy = pad + step * (i + 0.5f);
   c.drawText(LETTERS, i, i + 1, cx, cy + baselineOffset, paint);
  }
 }

 @Override
 public boolean onTouchEvent(MotionEvent e) {
  int action = e.getActionMasked();
  if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
   int h = getHeight();
   if (h <= 0) return true;
   float pad = baseSize * 0.8f;
   float usable = Math.max(1f, h - pad * 2f);
   float frac = Math.max(0f, Math.min(1f, (e.getY() - pad) / usable));
   int idx = Math.max(0, Math.min(LETTERS.length() - 1, (int) (frac * LETTERS.length())));
   if (idx != active) {
    active = idx;
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    if (listener != null) listener.onLetter(LETTERS.charAt(idx), nearestPos(idx), frac);
    invalidate();
   }
   return true;
  }
  if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
   active = -1;
   invalidate();
   if (listener != null) listener.onRelease();
   return true;
  }
  return super.onTouchEvent(e);
 }
}
