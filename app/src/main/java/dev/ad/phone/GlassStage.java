package dev.ad.phone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.view.View;
import android.widget.FrameLayout;

final class GlassStage extends FrameLayout {
 final RenderNode backdrop = new RenderNode("backdrop");
 final RenderNode blurLayer = new RenderNode("blurLayer");
 final Path clipPath = new Path();
 final RectF rect = new RectF();
 View content, overlay, pill, search;
 float blurRadius;

 GlassStage(Context ctx) {
  super(ctx);
 }

 void attach(View content, View overlay, View pill, View search, float blurRadiusPx) {
  this.content = content;
  this.overlay = overlay;
  this.pill = pill;
  this.search = search;
  this.blurRadius = blurRadiusPx;
  blurLayer.setRenderEffect(RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP));
  invalidate();
 }

 private boolean boundsInStage(View target, RectF out) {
  if (target == null || !target.isShown() || target.getVisibility() != VISIBLE || target.getAlpha() <= 0.01f) return false;
  int tw = target.getWidth(), th = target.getHeight();
  if (tw <= 0 || th <= 0) return false;
  float x = 0f, y = 0f;
  View v = target;
  while (v != null && v != this) {
   x += v.getLeft() + v.getTranslationX();
   y += v.getTop() + v.getTranslationY();
   if (v.getParent() instanceof View parent) {
    x -= parent.getScrollX();
    y -= parent.getScrollY();
    v = parent;
   } else {
    break;
   }
  }
  float sx = target.getScaleX(), sy = target.getScaleY();
  float cx = x + tw * 0.5f, cy = y + th * 0.5f;
  float hw = tw * 0.5f * sx, hh = th * 0.5f * sy;
  out.set(cx - hw, cy - hh, cx + hw, cy + hh);
  return out.width() > 1f && out.height() > 1f;
 }

 private void drawBlurredBehind(Canvas canvas, View target) {
  if (!boundsInStage(target, rect)) return;
  int pad = Math.round(blurRadius * 1.5f);
  int bw = Math.round(rect.width()) + pad * 2;
  int bh = Math.round(rect.height()) + pad * 2;
  if (bw <= 0 || bh <= 0) return;

  blurLayer.setPosition(0, 0, bw, bh);
  RecordingCanvas brc = blurLayer.beginRecording(bw, bh);
  brc.translate(-rect.left + pad, -rect.top + pad);
  brc.drawRenderNode(backdrop);
  blurLayer.endRecording();

  canvas.save();
  clipPath.rewind();
  float r = Math.min(rect.width(), rect.height()) * 0.5f;
  clipPath.addRoundRect(rect, r, r, Path.Direction.CW);
  canvas.clipPath(clipPath);
  canvas.translate(rect.left - pad, rect.top - pad);
  canvas.drawRenderNode(blurLayer);
  canvas.restore();
 }

 @Override
 protected void dispatchDraw(Canvas canvas) {
  if (!canvas.isHardwareAccelerated() || content == null || overlay == null) {
   super.dispatchDraw(canvas);
   return;
  }
  int w = getWidth(), h = getHeight();
  if (w <= 0 || h <= 0) return;

  backdrop.setPosition(0, 0, w, h);
  RecordingCanvas rc = backdrop.beginRecording(w, h);
  content.draw(rc);
  backdrop.endRecording();

  canvas.drawRenderNode(backdrop);
  long drawingTime = getDrawingTime();
  if (overlay.getVisibility() == VISIBLE) {
   drawBlurredBehind(canvas, pill);
   drawBlurredBehind(canvas, search);
   drawChild(canvas, overlay, drawingTime);
  }
  for (int i = 0; i < getChildCount(); i++) {
   View child = getChildAt(i);
   if (child != content && child != overlay && child.getVisibility() == VISIBLE) {
    drawChild(canvas, child, drawingTime);
   }
  }
 }
}
