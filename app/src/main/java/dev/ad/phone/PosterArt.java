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
 boolean loading;
 void apply(CallPosters.Result result){
  loading=false;
  depth=result.depth();
  depthMode=result.mode();
  depthCut=result.cut();
  textPos=result.textPos();
  textSize=result.textSize();
  textSpacing=result.textSpacing();
  update(result.photo());
 }
 boolean depth=true;
 int depthMode=Posters.MODE_AUTO;
 float depthCut=Posters.DEFAULT_CUT;
 float textPos=Posters.DEFAULT_TEXT_POS;
 float textSize=Posters.DEFAULT_TEXT_SIZE;
 float textSpacing=Posters.DEFAULT_TEXT_SPACING;
 Bitmap cachedSourceMatte,cachedSourceDepth,cachedMask;
 float cachedAutoCut=Posters.DEFAULT_CUT;
 int cachedMode=-1;
 float cachedCut=-1f;
 int[] pixels;
 final boolean incoming,showTitle,dimScrim;
 PosterArt(String name,boolean incoming){this(name,incoming,incoming,!incoming);}
 PosterArt(String name,boolean incoming,boolean showTitle,boolean dimScrim){
  this.name=name;this.incoming=incoming;this.showTitle=showTitle;this.dimScrim=dimScrim;
 }
 void update(Posters.Photo next){photo=next;invalidateSelf();}
 Bitmap resolveMask(Posters.Photo p){
  Bitmap m=p.mask();
  Bitmap d=p.depth();
  if(m==null&&d==null)return null;
  if(d!=cachedSourceDepth){
   cachedSourceDepth=d;
   cachedAutoCut=d==null?Posters.DEFAULT_CUT:Posters.computeAutoCut(d);
   cachedMode=-1;
  }
  if(m!=cachedSourceMatte){
   cachedSourceMatte=m;
   cachedMode=-1;
  }
  float effectiveCut=(depthMode==Posters.MODE_MANUAL)?depthCut:cachedAutoCut;
  if(cachedMask==null||cachedMode!=depthMode||Math.abs(effectiveCut-cachedCut)>0.002f){
   cachedMask=Posters.fuseMask(m,d,depthMode,effectiveCut,Posters.DEFAULT_SOFT);
   cachedMode=depthMode;
   cachedCut=effectiveCut;
   pixels=null;
  }
  return cachedMask;
 }
 public void draw(Canvas c){
  float w=getBounds().width(),h=getBounds().height();
  if(w<=0||h<=0)return;
  if(loading)c.drawColor(0xff15161b);
  else if(photo==null){
  paint.setShader(new LinearGradient(0,0,w*.25f,h,new int[]{0xff7395d8,0xff656bc0,0xff313b7b,0xff131731},new float[]{0,.34f,.68f,1},Shader.TileMode.CLAMP));
  c.drawRect(0,0,w,h,paint);
  glow(c,w,h,.06f,.38f,.51f,0xff6ac9cf);
  glow(c,w,h,1.09f,.29f,.44f,0xf5e99dbb);
  glow(c,w,h,.92f,.57f,.36f,0xde805cbe);
  glow(c,w,h,-.04f,.89f,.44f,0x99406292);
  }
  paint.setShader(null);
  RectF dst=new RectF();
  Bitmap mask=null;
  float crown=1;
  if(photo!=null){
   var image=photo.image();
   mask=depth&&(showTitle||ended!=null)?resolveMask(photo):null;
   float scale=Math.max(w/image.getWidth(),h/image.getHeight());
   float dw=image.getWidth()*scale,dh=image.getHeight()*scale;
   float x=(w-dw)/2,y=(h-dh)*.24f;
   if(photo.crop()!=null){
    RectF frame=photo.crop().bounds(image,w,h);
    x=frame.left;y=frame.top;dw=frame.width();dh=frame.height();
   }
   if(mask!=null){
    int mw=mask.getWidth(),mh=mask.getHeight();
    if(pixels==null||pixels.length!=mw*mh){
     pixels=new int[mw*mh];
     mask.getPixels(pixels,0,mw,0,0,mw,mh);
    }
    int rows=0;
    for(int j=0;j<mh;j++){
     int hits=0;
     for(int i=0;i<mw;i++){
      float px=x+i*dw/mw;
      if(px>w*.14f&&px<w*.86f&&Color.alpha(pixels[j*mw+i])>175)hits++;
     }
     rows=hits>Math.max(2,mw*.07f*w/dw)?rows+1:0;
     if(rows==4){crown=(float)(j-3)/mh;break;}
    }
   }
   if(photo.crop()==null&&mask!=null&&crown<1){
    y=Math.max(h-dh,Math.min(0f,.208f*h-crown*dh));
   }else{
    y=Math.max(h-dh,Math.min(0f,y));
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
  title.setLetterSpacing(textSpacing);
  float baseSize=Math.min(w*.164f,h*.094f);title.setTextSize(baseSize);
  baseSize*=Math.max(.56f,Math.min(1f,.9f*w/Math.max(1,title.measureText(name))));
  float size=Math.max(h*.032f,Math.min(h*.16f,baseSize*textSize));
  title.setTextSize(size);title.setLetterSpacing(textSpacing);
  String label=TextUtils.ellipsize(name,title,w*.94f,TextUtils.TruncateAt.END).toString();
  float baseline=.21f*h;
  if(crown<1)baseline=Math.max(.155f*h,Math.min(.35f*h,dst.top+crown*dst.height()+size*.12f));
  baseline=Math.max(.12f*h,Math.min(.55f*h,baseline+textPos*h));
  title.setShadowLayer(w*.022f,0,w*.004f,photo==null?0x22000000:0x65000000);
  // Layer 2: full caller name text on top of Layer 3 (original background photo + scrim).
  c.drawText(label,w*.5f,baseline,title);
  // Layer 1: true aligned foreground subject cutout on top of text (no horizontal clip slice).
  if(mask!=null&&photo!=null){
   int fgLayer=c.saveLayer(0,0,w,h,null);
   c.drawBitmap(photo.image(),null,dst,paint);
   paint.setBlendMode(BlendMode.DST_IN);
   c.drawBitmap(mask,null,dst,paint);
   paint.setBlendMode(null);
   c.restoreToCount(fgLayer);
  }
  if(incoming||ended!=null){
   title.setTypeface(Typeface.DEFAULT);title.setLetterSpacing(0);title.setTextSize(Math.min(w*.048f,h*.03f));
   title.setColor(0xeaffffff);
   float subY=Math.max(.075f*h,baseline-size*.82f-h*.014f);
   c.drawText(ended!=null?ended:"Incoming call",w*.5f,subY,title);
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
