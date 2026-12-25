package dev.ad.phone;
import android.graphics.*;
import android.graphics.drawable.Drawable;


final class Glyph extends Drawable {
 final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
 final String name;
 final Path handset=new Path(){{moveTo(4f,2f);quadTo(2f,2f,2f,5f);cubicTo(2f,12f,12f,22f,19f,22f);quadTo(22f,22f,22f,19f);lineTo(22f,17f);quadTo(22f,16f,20f,15f);lineTo(16.8f,13.6f);quadTo(15.6f,13f,14.6f,14.1f);lineTo(13.4f,15.5f);quadTo(9.9f,14.2f,8.5f,10.5f);lineTo(10f,9f);quadTo(11f,8f,10.3f,6.8f);lineTo(8.6f,3f);quadTo(8f,2f,7f,2f);close();}};
 Glyph(String name,int color,int size){
  this.name=name;setBounds(0,0,size,size);
  ink.setColor(color);ink.setStrokeWidth(2);ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);
 }
 public int getIntrinsicWidth(){return getBounds().width();}
 public int getIntrinsicHeight(){return getBounds().height();}
 public void draw(Canvas c){
  Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
  ink.setStyle(Paint.Style.FILL);
  switch(name){
   case "Contacts":
    c.drawCircle(12,12,11,ink);
    int color=ink.getColor();
    ink.setColor(Color.luminance(color)>.55?0xff262629:0xffeeeeef);
    c.drawCircle(12,9,3.7f,ink);c.drawArc(5,14,19,24,180,180,true,ink);ink.setColor(color);break;
   case "Keypad":
    for(int x=5;x<=19;x+=7)for(int y=5;y<=19;y+=7)c.drawCircle(x,y,2.7f,ink);break;
   case "Search":
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.5f);c.drawCircle(10,10,7.4f,ink);c.drawLine(15.6f,15.6f,21.5f,21.5f,ink);break;
   case "menu":
    c.drawLine(3,6,21,6,ink);c.drawLine(6,12,18,12,ink);c.drawLine(9,18,15,18,ink);break;
   case "add":c.drawLine(3,12,21,12,ink);c.drawLine(12,3,12,21,ink);break;
   case "del":
    ink.setStyle(Paint.Style.STROKE);
    c.drawPath(new Path(){{moveTo(1f,12f);lineTo(8f,4f);lineTo(21f,4f);quadTo(23f,4f,23f,6f);lineTo(23f,18f);quadTo(23f,20f,21f,20f);lineTo(8f,20f);close();moveTo(11f,9f);lineTo(17f,15f);moveTo(11f,15f);lineTo(17f,9f);}},ink);break;
   case "message":
    c.drawOval(1,2,23,20,ink);c.drawPath(new Path(){{moveTo(5,15);lineTo(3,22);lineTo(13,18);close();}},ink);break;
   case "remind":
    ink.setStyle(Paint.Style.STROKE);c.drawCircle(12,13,8,ink);c.drawLine(12,8,12,13,ink);c.drawLine(12,13,16,15,ink);c.drawLine(2,6,6,2,ink);c.drawLine(18,2,22,6,ink);break;
   case "back":case "next":
    if(name.equals("next"))c.rotate(180,12,12);
    ink.setStrokeWidth(2.8f);c.drawLine(15,4,7,12,ink);c.drawLine(7,12,15,20,ink);break;
   case "share":
    ink.setStyle(Paint.Style.STROKE);
    c.drawPath(new Path(){{moveTo(7,9);lineTo(4,9);lineTo(4,22);lineTo(20,22);lineTo(20,9);lineTo(17,9);moveTo(12,15);lineTo(12,2);moveTo(7,7);lineTo(12,2);lineTo(17,7);}},ink);break;
   case "more":
    for(int x=5;x<=19;x+=7)c.drawCircle(x,12,2,ink);break;
   case "hold":case "disabled":
    c.drawRoundRect(5,3,10,21,1,1,ink);c.drawRoundRect(14,3,19,21,1,1,ink);break;
   case "resume":c.drawPath(new Path(){{moveTo(5,2);lineTo(21,12);lineTo(5,22);close();}},ink);break;
   case "sim":ink.setStyle(Paint.Style.STROKE);c.drawRoundRect(5,2,19,22,3,3,ink);c.drawRoundRect(8,10,16,18,1,1,ink);break;
   case "mute":
    c.drawRoundRect(9,2,15,15,3,3,ink);ink.setStyle(Paint.Style.STROKE);
    c.drawArc(5,5,19,18,0,180,false,ink);c.drawLine(12,18,12,22,ink);c.drawLine(2,2,22,22,ink);break;
   case "audio":
    c.drawPath(new Path(){{moveTo(1f,8f);lineTo(5f,8f);lineTo(11f,3f);lineTo(11f,21f);lineTo(5f,16f);lineTo(1f,16f);close();}},ink);
    ink.setStyle(Paint.Style.STROKE);c.drawArc(8,6,17,18,-55,110,false,ink);c.drawArc(4,2,22,22,-55,110,false,ink);break;
   case "end":case "reject":c.rotate(135,12,12);c.drawPath(handset,ink);break;
   default:c.drawPath(handset,ink);
  }
  c.restore();
 }
 public void setAlpha(int a){ink.setAlpha(a);}
 public void setColorFilter(ColorFilter f){ink.setColorFilter(f);}
 public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
