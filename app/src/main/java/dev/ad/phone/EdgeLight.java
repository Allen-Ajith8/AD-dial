package dev.ad.phone;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

final class EdgeLight extends Drawable {
 static final String[] names={"Blue","Mint","Violet","Rose","Amber"};
 static final int[] colors={0xff308cff,0xff27edb7,0xffa97cff,0xffff5179,0xffffae28};
 final Paint line=new Paint(Paint.ANTI_ALIAS_FLAG);
 final float unit;
 final int color;
 final long start=SystemClock.uptimeMillis();
 EdgeLight(View view){
  unit=view.getResources().getDisplayMetrics().density;
  color=colors[view.getContext().getSharedPreferences("calling",0).getInt("edgeColor",0)];
  line.setStyle(Paint.Style.STROKE);
 }
 public void draw(Canvas c){
  var b=getBounds();
  boolean motion=android.animation.ValueAnimator.areAnimatorsEnabled();
  float pulse=motion?.7f+.3f*(float)Math.sin((SystemClock.uptimeMillis()-start)*Math.PI/1050):1;
  line.setColor(color);
  for(int i=9;i>=1;i--){
   line.setStrokeWidth(unit*i*3);line.setAlpha((int)(pulse*182/(i*i)));
   c.drawRoundRect(0,0,b.width(),b.height(),unit*36,unit*36,line);
  }
  if(motion&&getCallback() instanceof View view&&view.isShown())view.postInvalidateDelayed(32);
 }
 public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 public void setAlpha(int alpha){}
 public void setColorFilter(ColorFilter filter){line.setColorFilter(filter);}
}
