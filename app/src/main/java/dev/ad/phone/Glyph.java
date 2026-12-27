package dev.ad.phone;
import android.graphics.*;
import android.graphics.drawable.Drawable;

final class Glyph extends Drawable {
 final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
 final String name;
 final Path handset=new Path(){{
  moveTo(4.2f,2.2f);quadTo(2.2f,2.2f,2.2f,4.9f);
  cubicTo(2.2f,12.2f,11.8f,21.8f,19.1f,21.8f);quadTo(21.8f,21.8f,21.8f,19.8f);
  lineTo(21.8f,17.2f);quadTo(21.8f,15.9f,20.0f,15.0f);
  lineTo(16.9f,13.6f);quadTo(15.6f,13.0f,14.6f,14.1f);
  lineTo(13.5f,15.3f);quadTo(10.0f,14.0f,8.7f,10.5f);
  lineTo(9.9f,9.4f);quadTo(11.0f,8.4f,10.4f,7.1f);
  lineTo(9.0f,4.0f);quadTo(8.1f,2.2f,6.8f,2.2f);close();
 }};

 Glyph(String name,int color,int size){
  this.name=name;setBounds(0,0,size,size);
  ink.setColor(color);ink.setStrokeWidth(2.1f);ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);
 }
 public int getIntrinsicWidth(){return getBounds().width();}
 public int getIntrinsicHeight(){return getBounds().height();}

 public void draw(Canvas c){
  Rect b=getBounds();
  c.save();
  c.translate(b.left,b.top);
  c.scale(b.width()/24f,b.height()/24f);
  ink.setStyle(Paint.Style.FILL);
  ink.setBlendMode(null);
  switch(name){
   case "settings":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.2f);
    c.drawCircle(12,12,3,ink);
    c.drawCircle(12,12,8,ink);
    ink.setStrokeWidth(3.3f);
    for(int i=0;i<8;i++){c.drawLine(12,3.5f,12,2,ink);c.rotate(45,12,12);}
    break;
   }
   case "Contacts":{
    int layer=c.saveLayer(0,0,24,24,null);
    c.drawCircle(12f,12f,10.5f,ink);
    ink.setBlendMode(BlendMode.DST_OUT);
    c.drawCircle(12f,9.2f,3.5f,ink);
    c.drawArc(5.2f,14.2f,18.8f,25.0f,180f,180f,true,ink);
    ink.setBlendMode(null);
    c.restoreToCount(layer);
    break;
   }
   case "Keypad":{
    float[] pos={5.2f,12f,18.8f};
    for(float x:pos)for(float y:pos)c.drawCircle(x,y,2.4f,ink);
    break;
   }
   case "Search":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.35f);
    c.drawCircle(10.5f,10.5f,6.7f,ink);
    c.drawLine(15.4f,15.4f,20.6f,20.6f,ink);
    break;
   }
   case "menu":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.3f);
    c.drawLine(4f,6.5f,20f,6.5f,ink);
    c.drawLine(6.5f,12f,17.5f,12f,ink);
    c.drawLine(9f,17.5f,15f,17.5f,ink);
    break;
   }
   case "add":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.4f);
    c.drawLine(4.5f,12f,19.5f,12f,ink);
    c.drawLine(12f,4.5f,12f,19.5f,ink);
    break;
   }
   case "del":{
    int layer=c.saveLayer(0,0,24,24,null);
    Path badge=new Path();
    badge.moveTo(2.8f,11.1f);
    badge.lineTo(7.0f,5.6f);badge.quadTo(7.8f,4.6f,9.2f,4.6f);
    badge.lineTo(19.6f,4.6f);badge.quadTo(22.2f,4.6f,22.2f,7.2f);
    badge.lineTo(22.2f,16.8f);badge.quadTo(22.2f,19.4f,19.6f,19.4f);
    badge.lineTo(9.2f,19.4f);badge.quadTo(7.8f,19.4f,7.0f,18.4f);
    badge.lineTo(2.8f,12.9f);badge.quadTo(2.1f,12.0f,2.8f,11.1f);badge.close();
    c.drawPath(badge,ink);
    ink.setBlendMode(BlendMode.DST_OUT);
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.1f);
    c.drawLine(11.4f,9.2f,16.8f,14.8f,ink);
    c.drawLine(16.8f,9.2f,11.4f,14.8f,ink);
    ink.setBlendMode(null);
    c.restoreToCount(layer);
    break;
   }
   case "message":{
    c.drawOval(2f,3f,22f,19f,ink);
    Path tail=new Path();
    tail.moveTo(6.2f,16.2f);
    tail.cubicTo(5.6f,18.8f,4.2f,20.8f,2.6f,21.6f);
    tail.cubicTo(5.6f,21.4f,8.8f,20.2f,10.6f,18.2f);
    tail.close();
    c.drawPath(tail,ink);
    break;
   }
   case "silence":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(1.9f);
    Path bell=new Path();bell.moveTo(9,5);bell.cubicTo(13,2,18,6,18,11);bell.lineTo(18,14);
    bell.moveTo(6.2f,8.5f);bell.lineTo(6,13);bell.lineTo(4,17);bell.lineTo(15,17);
    c.drawPath(bell,ink);c.drawArc(10,18,14,21,0,180,false,ink);
    c.drawLine(3,3,21,21,ink);break;
   }
   case "remind":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.1f);
    c.drawCircle(12f,13.2f,7.3f,ink);
    c.drawLine(12f,9.2f,12f,13.2f,ink);
    c.drawLine(12f,13.2f,15.0f,14.8f,ink);
    Path lBell=new Path();lBell.moveTo(3.0f,6.4f);lBell.quadTo(4.0f,3.4f,7.2f,3.0f);
    Path rBell=new Path();rBell.moveTo(21.0f,6.4f);rBell.quadTo(20.0f,3.4f,16.8f,3.0f);
    c.drawPath(lBell,ink);c.drawPath(rBell,ink);
    break;
   }
   case "back":case "next":{
    if(name.equals("next"))c.rotate(180f,12f,12f);
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.6f);
    Path chev=new Path();
    chev.moveTo(14.8f,4.8f);chev.lineTo(8.0f,12.0f);chev.lineTo(14.8f,19.2f);
    c.drawPath(chev,ink);
    break;
   }
   case "share":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.1f);
    Path box=new Path();
    box.moveTo(8.0f,9.4f);box.lineTo(6.6f,9.4f);quadTo(box,4.4f,9.4f,4.4f,11.6f);
    box.lineTo(4.4f,19.2f);quadTo(box,4.4f,21.4f,6.6f,21.4f);
    box.lineTo(17.4f,21.4f);quadTo(box,19.6f,21.4f,19.6f,19.2f);
    box.lineTo(19.6f,11.6f);quadTo(box,19.6f,9.4f,17.4f,9.4f);
    box.lineTo(16.0f,9.4f);
    c.drawPath(box,ink);
    c.drawLine(12f,14.5f,12f,2.8f,ink);
    Path arrow=new Path();arrow.moveTo(8.2f,6.6f);arrow.lineTo(12f,2.8f);arrow.lineTo(15.8f,6.6f);
    c.drawPath(arrow,ink);
    break;
   }
   case "more":{
    float[] xs={5.2f,12.0f,18.8f};
    for(float x:xs)c.drawCircle(x,12f,2.15f,ink);
    break;
   }
   case "hold":case "disabled":{
    c.drawRoundRect(5.6f,4.2f,10.2f,19.8f,1.8f,1.8f,ink);
    c.drawRoundRect(13.8f,4.2f,18.4f,19.8f,1.8f,1.8f,ink);
    break;
   }
   case "resume":{
    Path play=new Path();
    play.moveTo(6.5f,4.8f);
    play.quadTo(6.5f,3.0f,8.2f,3.9f);
    play.lineTo(19.4f,10.5f);
    play.quadTo(21.0f,12.0f,19.4f,13.5f);
    play.lineTo(8.2f,20.1f);
    play.quadTo(6.5f,21.0f,6.5f,19.2f);
    play.close();
    c.drawPath(play,ink);
    break;
   }
   case "sim":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.0f);
    Path card=new Path();
    card.moveTo(7.4f,2.6f);card.lineTo(14.4f,2.6f);card.lineTo(19.2f,7.4f);
    card.lineTo(19.2f,19.0f);card.quadTo(19.2f,21.4f,16.8f,21.4f);
    card.lineTo(7.4f,21.4f);card.quadTo(5.0f,21.4f,5.0f,19.0f);
    card.lineTo(5.0f,5.0f);card.quadTo(5.0f,2.6f,7.4f,2.6f);card.close();
    c.drawPath(card,ink);
    c.drawRoundRect(8.4f,10.6f,15.6f,17.8f,1.4f,1.4f,ink);
    break;
   }
   case "mute":{
    int layer=c.saveLayer(0,0,24,24,null);
    c.drawRoundRect(8.8f,2.6f,15.2f,14.2f,3.2f,3.2f,ink);
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.0f);
    c.drawArc(5.4f,5.2f,18.6f,17.8f,0f,180f,false,ink);
    c.drawLine(12f,17.8f,12f,21.2f,ink);
    c.drawLine(8.6f,21.2f,15.4f,21.2f,ink);
    ink.setBlendMode(BlendMode.DST_OUT);
    ink.setStrokeWidth(3.8f);
    c.drawLine(3.2f,3.2f,20.8f,20.8f,ink);
    ink.setBlendMode(null);
    ink.setStrokeWidth(2.1f);
    c.drawLine(3.2f,3.2f,20.8f,20.8f,ink);
    c.restoreToCount(layer);
    break;
   }
   case "earpiece":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(1.95f);
    c.drawRoundRect(5.6f,1.8f,18.4f,22.2f,3,3,ink);
    c.drawLine(10,4.7f,14,4.7f,ink);c.drawLine(10,19.4f,14,19.4f,ink);
    break;
   }
   case "headphones":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.3f);
    c.drawArc(2.5f,3,21.5f,22,180,180,false,ink);
    c.drawLine(2.5f,12,2.5f,17,ink);c.drawLine(21.5f,12,21.5f,17,ink);
    ink.setStyle(Paint.Style.FILL);c.drawRoundRect(1.5f,12,7.5f,21,2.5f,2.5f,ink);
    c.drawRoundRect(16.5f,12,22.5f,21,2.5f,2.5f,ink);
    break;
   }
   case "car":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.1f);
    var roof=new Path();roof.moveTo(3,11);roof.lineTo(6,4.7f);roof.lineTo(18,4.7f);roof.lineTo(21,11);
    c.drawPath(roof,ink);c.drawRoundRect(2,10,22,18,2,2,ink);
    c.drawLine(4,18,4,20,ink);c.drawLine(20,18,20,20,ink);
    c.drawLine(5,14,7,14,ink);c.drawLine(17,14,19,14,ink);break;
   }
   case "bluetooth":{
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2);
    var path=new Path();path.moveTo(5,6);path.lineTo(18,17);path.lineTo(11,22);
    path.lineTo(11,2);path.lineTo(18,7);path.lineTo(5,18);c.drawPath(path,ink);break;
   }
   case "audio":{
    Path spk=new Path();
    spk.moveTo(2.4f,9.2f);spk.lineTo(6.2f,9.2f);spk.lineTo(11.0f,4.6f);
    spk.quadTo(12.2f,3.6f,12.2f,5.4f);spk.lineTo(12.2f,18.6f);
    spk.quadTo(12.2f,20.4f,11.0f,19.4f);spk.lineTo(6.2f,14.8f);
    spk.lineTo(2.4f,14.8f);spk.quadTo(1.2f,14.8f,1.2f,13.6f);
    spk.lineTo(1.2f,10.4f);spk.quadTo(1.2f,9.2f,2.4f,9.2f);spk.close();
    c.drawPath(spk,ink);
    ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2.1f);
    c.drawArc(9.6f,7.2f,16.8f,16.8f,-52f,104f,false,ink);
    c.drawArc(6.2f,3.8f,21.4f,20.2f,-52f,104f,false,ink);
    break;
   }
   case "end":case "reject":{
    c.rotate(135f,12f,12f);
    c.drawPath(handset,ink);
    break;
   }
   default:
    c.drawPath(handset,ink);
  }
  c.restore();
 }

 private static void quadTo(Path p,float cx,float cy,float x,float y){
  p.quadTo(cx,cy,x,y);
 }

 public void setAlpha(int a){ink.setAlpha(a);}
 public void setColorFilter(ColorFilter f){ink.setColorFilter(f);}
 public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
