package dev.ad.phone;
import android.content.*;
import android.graphics.*;
import android.widget.ImageView;

// Image-space focal point, independent of preview or display dimensions.
record PosterCrop(float zoom,float cx,float cy) {
 static final PosterCrop CENTER=new PosterCrop(1,.5f,.5f);
 static float clamp(float x,float min,float max){return Math.max(min,Math.min(x,max));}
 RectF bounds(Bitmap image,float w,float h){
  float scale=Math.max(w/image.getWidth(),h/image.getHeight())*zoom;
  float dw=image.getWidth()*scale,dh=image.getHeight()*scale;
  float left=clamp(w/2-cx*dw,w-dw,0),top=clamp(h/2-cy*dh,h-dh,0);
  return new RectF(left,top,left+dw,top+dh);
 }
 PosterCrop move(Bitmap image,float w,float h,float factor,float fx,float fy,float dx,float dy){
  if(w<=0||h<=0)return this;
  RectF old=bounds(image,w,h);
  float next=clamp(zoom*factor,1,5);
  float dw=old.width()*next/zoom,dh=old.height()*next/zoom;
  float left=clamp(fx+dx-(fx-old.left)*next/zoom,w-dw,0);
  float top=clamp(fy+dy-(fy-old.top)*next/zoom,h-dh,0);
  return new PosterCrop(next,(w/2-left)/dw,(h/2-top)/dh);
 }
 static PosterCrop read(Context ctx,String id){
  var prefs=ctx.getSharedPreferences("posterFrame",0);
  if(!prefs.contains(id+".zoom"))return null;
  return new PosterCrop(prefs.getFloat(id+".zoom",1),prefs.getFloat(id+".x",.5f),prefs.getFloat(id+".y",.5f));
 }
 static void write(Context ctx,String id,PosterCrop crop){
  var edit=ctx.getSharedPreferences("posterFrame",0).edit();
  if(crop==null)edit.remove(id+".zoom").remove(id+".x").remove(id+".y");
  else edit.putFloat(id+".zoom",crop.zoom).putFloat(id+".x",crop.cx).putFloat(id+".y",crop.cy);
  edit.apply();
 }
 static void show(ImageView v,Posters.Photo photo){
  show(v,photo,null);
 }
 static void show(ImageView v,Posters.Photo photo,android.view.View callRoot){
  v.setScaleType(ImageView.ScaleType.MATRIX);
  Bitmap b=photo.image();
  v.setImageBitmap(b);
  v.post(()->{
   if(v.getWidth()==0||v.getHeight()==0||!(v.getDrawable() instanceof android.graphics.drawable.BitmapDrawable image)||image.getBitmap()!=b)return;
   var d=v.getDrawable();
   float w=v.getWidth(),h=v.getHeight();
   // A short contact banner is a slice of the phone poster. Keep the avatar independent.
   float frameH=callRoot!=null&&callRoot.getWidth()>0?Math.max(h,w*callRoot.getHeight()/callRoot.getWidth()):h;
   var crop=photo.crop()==null?CENTER:photo.crop();
   RectF dst=crop.bounds(b,w,frameH);
   float focus=dst.top+crop.cy()*dst.height();
   dst.offset(0,-clamp(focus-h/2,0,frameH-h));
   Matrix matrix=new Matrix();
   matrix.setRectToRect(new RectF(0,0,d.getIntrinsicWidth(),d.getIntrinsicHeight()),dst,Matrix.ScaleToFit.FILL);
   v.setImageMatrix(matrix);
  });
 }
}
