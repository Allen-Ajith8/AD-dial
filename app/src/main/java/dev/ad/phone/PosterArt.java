package dev.ad.phone;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.TextUtils;

final class PosterArt extends Drawable {
 final String name;
 final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 final TextPaint title=new TextPaint(Paint.ANTI_ALIAS_FLAG);
 Posters.Photo photo;
 String ended;
 boolean depth=true;
 final boolean incoming,showTitle,dimScrim;
 PosterArt(String name,boolean incoming){this(name,incoming,incoming,!incoming);}
 PosterArt(String name,boolean incoming,boolean showTitle,boolean dimScrim){
  this.name=name;this.incoming=incoming;this.showTitle=showTitle;this.dimScrim=dimScrim;
 }
 void update(Posters.Photo next){photo=next;invalidateSelf();}
 public void draw(Canvas c){
  float w=getBounds().width(),h=getBounds().height();
  if(w<=0||h<=0)return;
  paint.setShader(new LinearGradient(0,0,w*.25f,h,new int[]{0xff7395d8,0xff656bc0,0xff313b7b,0xff131731},new float[]{0,.34f,.68f,1},Shader.TileMode.CLAMP));
  c.drawRect(0,0,w,h,paint);
  glow(c,w,h,.06f,.38f,.51f,0xff6ac9cf);
  glow(c,w,h,1.09f,.29f,.44f,0xf5e99dbb);
  glow(c,w,h,.92f,.57f,.36f,0xde805cbe);
  glow(c,w,h,-.04f,.89f,.44f,0x99406292);
  paint.setShader(null);
  RectF dst=new RectF();
  Bitmap mask=null;
  if(photo!=null){
   var image=photo.image();mask=depth&&(showTitle||ended!=null)?photo.mask():null;
   float scale=Math.max(w/image.getWidth(),h/image.getHeight());
   float dw=image.getWidth()*scale,dh=image.getHeight()*scale;
   float x=(w-dw)/2,y=(h-dh)*.24f;
   if(photo.crop()!=null){
    RectF frame=photo.crop().bounds(image,w,h);
    x=frame.left;y=frame.top;dw=frame.width();dh=frame.height();
   }else if(mask!=null){
    // Give a tightly framed portrait enough headroom to overlap the title.
    float crown=1;
    for(int j=0;j<mask.getHeight();j++){
     int hits=0;
     for(int i=0;i<mask.getWidth();i++){
      float px=x+i*dw/mask.getWidth();
      if(px>w*.12f&&px<w*.88f&&Color.alpha(mask.getPixel(i,j))>160)hits++;
     }
     if(hits>mask.getWidth()*.025f){crown=(float)j/mask.getHeight();break;}
    }
    if(crown<1)y=Math.min(.21f*h,Math.max(y,.208f*h-crown*dh));
    if(y>0){
     var shader=new BitmapShader(image,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
     Matrix transform=new Matrix();transform.setScale(scale,scale);transform.postTranslate(x,y);
     shader.setLocalMatrix(transform);paint.setShader(shader);c.drawRect(0,0,w,y+1,paint);paint.setShader(null);
     long red=0,green=0,blue=0;
     for(int i=0;i<64;i++){
      int pixel=image.getPixel(image.getWidth()*i/64,0);
      red+=Color.red(pixel);green+=Color.green(pixel);blue+=Color.blue(pixel);
     }
     int tint=Color.rgb((int)(red/64),(int)(green/64),(int)(blue/64));
     paint.setShader(new LinearGradient(0,y*.1f,0,y,new int[]{tint,tint,tint&0xffffff},new float[]{0,.33f,1},Shader.TileMode.CLAMP));
     c.drawRect(0,0,w,y,paint);paint.setShader(null);
    }
   }
   dst.set(x,y,x+dw,y+dh);
   c.drawBitmap(image,null,dst,paint);
   if(dimScrim&&!showTitle){
    c.drawColor(0x68000000);
   }else{
    int[] scrimColors=dimScrim
      ? new int[]{0x8a000000,0x26000000,0x5c000000,0xd8000000}
      : new int[]{0x80000000,0x12000000,0x09000000,0xac000000};
    paint.setShader(new LinearGradient(0,0,0,h,scrimColors,new float[]{0,.32f,.55f,1},Shader.TileMode.CLAMP));
    c.drawRect(0,0,w,h,paint);paint.setShader(null);
   }
  }else if(dimScrim){
   paint.setShader(new LinearGradient(0,h*.42f,0,h,new int[]{0x00000000,0x44000000,0x8a000000},new float[]{0,.48f,1},Shader.TileMode.CLAMP));
   c.drawRect(0,0,w,h,paint);paint.setShader(null);
  }
  if(!showTitle&&ended==null)return;
  title.setTextAlign(Paint.Align.CENTER);title.setColor(Color.WHITE);
  title.setTypeface(Typeface.create(Typeface.SANS_SERIF,650,false));
  title.setLetterSpacing(-.035f);
  float size=Math.min(w*.164f,h*.094f);title.setTextSize(size);
  size*=Math.max(.56f,Math.min(1f,.9f*w/Math.max(1,title.measureText(name))));
  title.setTextSize(size);title.setLetterSpacing(-.035f);
  String label=TextUtils.ellipsize(name,title,w*.92f,TextUtils.TruncateAt.END).toString();
  float baseline=.22f*h;
  if(mask!=null){
   // Place the lower edge of the name just behind the crown when framing permits.
   for(int j=0;j<mask.getHeight();j++){
    int hits=0;
    for(int i=0;i<mask.getWidth();i++){
     float px=dst.left+i*dst.width()/mask.getWidth();
     if(px>w*.12f&&px<w*.88f&&Color.alpha(mask.getPixel(i,j))>160)hits++;
    }
    if(hits>mask.getWidth()*.025f){
     baseline=Math.max(.19f*h,Math.min(.36f*h,dst.top+j*dst.height()/mask.getHeight()+size*.18f));break;
    }
   }
  }
  title.setShadowLayer(w*.022f,0,w*.004f,photo==null?0x22000000:0x65000000);
  int layer=c.saveLayer(0,0,w,h,null);
  c.drawText(label,w*.5f,baseline,title);
  if(mask!=null){
   c.save();c.clipRect(0,baseline-size*.19f,w,h);
   paint.setBlendMode(BlendMode.DST_OUT);c.drawBitmap(mask,null,dst,paint);paint.setBlendMode(null);c.restore();
  }
  c.restoreToCount(layer);
  if(incoming||ended!=null){
   title.setTypeface(Typeface.DEFAULT);title.setLetterSpacing(0);title.setTextSize(Math.min(w*.048f,h*.03f));
   title.setColor(0xeaffffff);c.drawText(ended!=null?ended:"Incoming call",w*.5f,baseline-size*.86f-h*.012f,title);
  }
 }
 void glow(Canvas c,float w,float h,float x,float y,float r,int color){
  paint.setShader(new RadialGradient(w*x,h*y,h*r,new int[]{color,color&0xffffff},null,Shader.TileMode.CLAMP));
  c.drawRect(0,0,w,h,paint);
 }
 public void setAlpha(int a){}
 public void setColorFilter(ColorFilter f){}
 public int getOpacity(){return PixelFormat.OPAQUE;}
}
