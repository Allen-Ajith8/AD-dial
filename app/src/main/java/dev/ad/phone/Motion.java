package dev.ad.phone;

import android.graphics.drawable.GradientDrawable;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import java.util.HashMap;
import java.util.Map;

final class Motion {
 static final float STIFF_TAP = 650f, DAMP_TAP = 0.66f;
 static final float STIFF_ROW = 520f, DAMP_ROW = 0.78f;
 static final float STIFF_PILL = 310f, DAMP_PILL = 0.76f;
 static final float STIFF_SHEET = 320f, DAMP_SHEET = 0.84f;
 static final float STIFF_POP = 460f, DAMP_POP = 0.70f;

 // The view owns its springs. No static collection can keep a detached hierarchy alive.
 private static final int SPRINGS_TAG = 0x7f0b0001;
 @SuppressWarnings("unchecked")
 private static Map<String, Spring> springs(View v) {
  Map<String, Spring> map = (Map<String, Spring>) v.getTag(SPRINGS_TAG);
  if (map == null) {
   map = new HashMap<>();
   v.setTag(SPRINGS_TAG, map);
  }
  return map;
 }

 interface FloatConsumer {
  void accept(float value);
 }

 static final class Spring implements Choreographer.FrameCallback {
  final View view;
  final float threshold;
  final FloatConsumer onUpdate;
  float value, velocity, target, stiffness = STIFF_TAP, dampingRatio = DAMP_TAP;
  boolean running;
  long lastNanos;
  int frames;
  Runnable onEnd;

  Spring(View view, float init, float threshold, FloatConsumer onUpdate) {
   this.view = view;
   this.value = init;
   this.target = init;
   this.threshold = threshold;
   this.onUpdate = onUpdate;
  }

  void to(float nextTarget, float nextStiffness, float nextDamping) {
   to(nextTarget, nextStiffness, nextDamping, null);
  }

  void to(float nextTarget, float nextStiffness, float nextDamping, Runnable end) {
   target = nextTarget;
   stiffness = nextStiffness;
   dampingRatio = nextDamping;
   onEnd = end;
   if (!running) {
    running = true;
    lastNanos = 0;
    frames = 0;
    Choreographer.getInstance().postFrameCallback(this);
   }
  }

  void snap(float v) {
   if (running) {
    Choreographer.getInstance().removeFrameCallback(this);
    running = false;
   }
   onEnd = null;
   value = v;
   target = v;
   velocity = 0f;
   onUpdate.accept(v);
  }

  void kick(float extraVelocity) {
   velocity += extraVelocity;
  }

  @Override
  public void doFrame(long frameTimeNanos) {
   if (!running) return;
   if (frames > 2 && !view.isAttachedToWindow()) {
    running = false;
    onEnd = null;
    return;
   }
   float dt = lastNanos == 0 ? 0.016f : Math.min(0.032f, (frameTimeNanos - lastNanos) / 1_000_000_000f);
   lastNanos = frameTimeNanos;
   frames++;

   float subDt = dt * 0.5f;
   float c = 2f * dampingRatio * (float) Math.sqrt(stiffness);
   for (int i = 0; i < 2; i++) {
    float force = -stiffness * (value - target) - c * velocity;
    velocity += force * subDt;
    value += velocity * subDt;
   }

   if (Math.abs(value - target) < threshold && Math.abs(velocity) < threshold * 12f) {
    running = false;
    value = target;
    velocity = 0f;
    onUpdate.accept(value);
    Runnable done = onEnd;
    onEnd = null;
    if (done != null) done.run();
    return;
   }

   onUpdate.accept(value);
   Choreographer.getInstance().postFrameCallback(this);
  }
 }

 static Spring of(View v, String key, float init, float threshold, FloatConsumer onUpdate) {
  Map<String, Spring> map = springs(v);
  Spring s = map.get(key);
  if (s == null) {
   s = new Spring(v, init, threshold, onUpdate);
   map.put(key, s);
  }
  return s;
 }

 static Spring scaleSpring(View v) {
  return of(v, "scale", v.getScaleX(), 0.0015f, val -> {
   v.setScaleX(val);
   v.setScaleY(val);
  });
 }

 static Spring alphaSpring(View v) {
  return of(v, "alpha", v.getAlpha(), 0.004f, v::setAlpha);
 }

 static Spring txSpring(View v) {
  return of(v, "tx", v.getTranslationX(), 0.3f, v::setTranslationX);
 }

 static Spring tySpring(View v) {
  return of(v, "ty", v.getTranslationY(), 0.3f, v::setTranslationY);
 }

 static void springScale(View v, float target, float stiffness, float damping) {
  scaleSpring(v).to(target, stiffness, damping);
 }

 static void springAlpha(View v, float target) {
  alphaSpring(v).to(target, 420f, 0.95f);
 }

 static void springToX(View v, float targetX) {
  txSpring(v).to(targetX, STIFF_PILL, 0.74f);
 }

 static void attachButton(View touchTarget, View flashTarget, float pressedScale, int radiusPx) {
  GradientDrawable fg = new GradientDrawable();
  fg.setColor(0xffffffff);
  fg.setCornerRadius(radiusPx);
  fg.setAlpha(0);
  flashTarget.setForeground(fg);
  touchTarget.setOnTouchListener((a, e) -> {
   int action = e.getActionMasked();
   Spring fgSpring = of(flashTarget, "btnFg", fg.getAlpha(), 0.6f,
     val -> fg.setAlpha(Math.max(0, Math.min(255, Math.round(val)))));
   if (action == MotionEvent.ACTION_DOWN) {
    fgSpring.snap(76f);
    scaleSpring(flashTarget).to(pressedScale, 840f, 0.85f);
   } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
    scaleSpring(flashTarget).to(1f, STIFF_TAP, 0.62f);
    fgSpring.to(0f, 150f, 1.0f);
   }
   return false;
  });
 }

 static void attachPress(View v, float pressedScale, float pressedAlpha) {
  attachButton(v, v, pressedScale, 1000);
 }

 static void attachPress(View v, float pressedScale, int radiusPx) {
  attachButton(v, v, pressedScale, radiusPx);
 }

 static void attachRow(View v, int highlightColor, int radiusPx) {
  boolean isDark = ((highlightColor >> 16) & 0xff) < 128;
  float targetAlpha = isDark ? 46f : 28f;
  GradientDrawable fg = new GradientDrawable();
  fg.setColor(isDark ? 0xffffffff : 0xff000000);
  fg.setCornerRadius(radiusPx);
  fg.setAlpha(0);
  v.setForeground(fg);
  v.setOnTouchListener((a, e) -> {
   int action = e.getActionMasked();
   Spring fgSpring = of(a, "fg", fg.getAlpha(), 0.6f, val -> fg.setAlpha(Math.max(0, Math.min(255, Math.round(val)))));
   if (action == MotionEvent.ACTION_DOWN) {
    fgSpring.snap(targetAlpha);
    scaleSpring(a).to(0.965f, 820f, 0.88f);
   } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
    fgSpring.to(0f, 160f, 1.0f);
    scaleSpring(a).to(1f, STIFF_TAP, DAMP_TAP);
   }
   return false;
  });
 }

 static void attachKey(View v, int flashColor, int radiusPx) {
  GradientDrawable fg = new GradientDrawable();
  fg.setColor(flashColor & 0x00ffffff | 0xff000000);
  fg.setCornerRadius(radiusPx);
  fg.setAlpha(0);
  v.setForeground(fg);
  v.setOnTouchListener((a, e) -> {
   int action = e.getActionMasked();
   Spring fgSpring = of(a, "fg", fg.getAlpha(), 0.6f, val -> fg.setAlpha(Math.max(0, Math.min(255, Math.round(val)))));
   if (action == MotionEvent.ACTION_DOWN) {
    fgSpring.snap(125f);
    scaleSpring(a).to(0.93f, 700f, 0.85f);
   } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
    scaleSpring(a).to(1f, STIFF_TAP, DAMP_TAP);
    fgSpring.to(0f, 140f, 1.0f);
   }
   return false;
  });
 }

 static boolean isPillRunning(View pill) {
  Map<String, Spring> map = springs(pill);
  Spring s = map.get("pillX");
  return s != null && s.running;
 }

 static void liquidPill(View pill, float targetX, boolean animate) {
  Map<String, Spring> map = springs(pill);
  Spring[] ref = new Spring[1];
  Spring s = map.get("pillX");
  if (s == null) {
   s = new Spring(pill, pill.getTranslationX(), 0.35f, val -> {
    pill.setTranslationX(val);
    float vel = ref[0] != null ? ref[0].velocity : 0f;
    float stretch = Math.min(0.14f, Math.abs(vel) / 9500f);
    pill.setScaleX(1f + stretch);
    pill.setScaleY(1f - stretch * 0.45f);
   });
   map.put("pillX", s);
  }
  ref[0] = s;
  if (animate) {
   alphaSpring(pill).to(1f, STIFF_POP, 0.90f);
   s.to(targetX, STIFF_PILL, DAMP_PILL, () -> {
    pill.setScaleX(1f);
    pill.setScaleY(1f);
   });
  } else {
   s.snap(targetX);
   alphaSpring(pill).snap(1f);
   pill.setScaleX(1f);
   pill.setScaleY(1f);
  }
 }

 static void hidePill(View pill, boolean animate) {
  if (animate) {
   alphaSpring(pill).to(0f, STIFF_POP, 0.95f);
   scaleSpring(pill).to(0.9f, STIFF_POP, 0.85f);
  } else {
   alphaSpring(pill).snap(0f);
   scaleSpring(pill).snap(0.9f);
  }
 }

 static void bounceIcon(View v) {
  Spring s = scaleSpring(v);
  s.snap(0.86f);
  s.kick(1.2f);
  s.to(1f, STIFF_TAP, 0.58f);
 }

 static void pulseText(View v) {
  Spring s = scaleSpring(v);
  s.snap(1.035f);
  s.to(1f, STIFF_TAP, 0.68f);
 }

 static void springSlideIn(View v, float fromX, float fromY, float fromScale, long delayMs) {
  if (delayMs > 0) {
   v.setAlpha(0f);
   v.setTranslationX(fromX);
   v.setTranslationY(fromY);
   v.setScaleX(fromScale);
   v.setScaleY(fromScale);
   v.postDelayed(() -> runSpringSlideIn(v, fromX, fromY, fromScale), delayMs);
  } else {
   runSpringSlideIn(v, fromX, fromY, fromScale);
  }
 }

 private static void runSpringSlideIn(View v, float fromX, float fromY, float fromScale) {
  txSpring(v).snap(fromX);
  tySpring(v).snap(fromY);
  scaleSpring(v).snap(fromScale);
  alphaSpring(v).snap(0f);
  txSpring(v).to(0f, STIFF_SHEET, DAMP_SHEET);
  tySpring(v).to(0f, STIFF_SHEET, DAMP_SHEET);
  scaleSpring(v).to(1f, STIFF_SHEET, DAMP_SHEET);
  alphaSpring(v).to(1f, 440f, 0.95f);
 }

 static void springPopIn(View v) {
  v.setPivotX(v.getWidth());
  v.setPivotY(0f);
  scaleSpring(v).snap(0.84f);
  alphaSpring(v).snap(0f);
  scaleSpring(v).to(1f, STIFF_POP, DAMP_POP);
  alphaSpring(v).to(1f, 520f, 0.95f);
 }

 static void springPopOut(View v, Runnable end) {
  v.setPivotX(v.getWidth());
  v.setPivotY(0f);
  scaleSpring(v).to(0.86f, 520f, 0.95f);
  alphaSpring(v).to(0f, 520f, 0.95f, end);
 }

 static void springSlideOut(View v, float toX, float toY, float toScale, Runnable end) {
  txSpring(v).to(toX, 380f, 0.94f);
  tySpring(v).to(toY, 380f, 0.94f);
  scaleSpring(v).to(toScale, 380f, 0.94f);
  alphaSpring(v).to(0f, 420f, 0.95f, end);
 }

 static void pushInRight(View page, float fromX) {
  txSpring(page).snap(fromX);
  alphaSpring(page).snap(1f);
  scaleSpring(page).snap(1f);
  txSpring(page).to(0f, 300f, 0.88f);
 }

 static void popOutRight(View page, float toX, Runnable end) {
  txSpring(page).snap(page.getTranslationX());
  alphaSpring(page).to(0.85f, 340f, 0.95f);
  txSpring(page).to(toX, 340f, 0.92f, end);
 }

 static void toggleSpring(View v, boolean show) {
  if (v == null) return;
  if (show) {
   if (v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.99f) {
    v.setVisibility(View.VISIBLE);
    scaleSpring(v).to(1f, STIFF_POP, 0.76f);
    alphaSpring(v).to(1f, 520f, 0.95f);
   }
  } else if (v.getVisibility() == View.VISIBLE) {
   scaleSpring(v).to(0.82f, STIFF_POP, 0.88f);
   alphaSpring(v).to(0f, 520f, 0.95f, () -> v.setVisibility(View.INVISIBLE));
  }
 }

 static void enterSheet(View page, float fromY) {
  page.setPivotX(page.getWidth() * 0.5f);
  page.setPivotY(page.getHeight() * 0.5f);
  tySpring(page).snap(fromY);
  scaleSpring(page).snap(0.94f);
  alphaSpring(page).snap(0f);
  tySpring(page).to(0f, STIFF_SHEET, DAMP_SHEET);
  scaleSpring(page).to(1f, STIFF_SHEET, DAMP_SHEET);
  alphaSpring(page).to(1f, 480f, 0.95f);
 }

 static void exitSheet(View page, float toY, Runnable end) {
  page.setPivotX(page.getWidth() * 0.5f);
  page.setPivotY(page.getHeight() * 0.5f);
  scaleSpring(page).to(0.95f, 440f, 0.92f);
  alphaSpring(page).to(0f, 440f, 0.95f);
  tySpring(page).to(toY, 440f, 0.92f, end);
 }
}
