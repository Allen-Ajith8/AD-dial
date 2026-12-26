package dev.ad.phone;
import android.app.Dialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.List;

final class PosterStudio extends Dialog {
 final Phone p;
 final Ui u;
 final String id;
 final PosterArt art;
 final View preview;
 final SeekBar slider;
 final TextView amount;
 final boolean draft;
 final Posters.Photo original;
 float lastX,lastY;
 boolean dragging;

 PosterStudio(Phone phone,String key,String name,Posters.Photo photo,boolean fresh){
  super(phone,android.R.style.Theme_Material_NoActionBar);
  p=phone;u=p.ui;id=key;original=photo;draft=fresh;
  var root=new LinearLayout(p);root.setOrientation(1);root.setGravity(Gravity.CENTER_HORIZONTAL);
  root.setBackgroundColor(0xff0e0e12);root.setForceDarkAllowed(false);
  root.setOnApplyWindowInsetsListener((v,w)->{
   var in=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   v.setPadding(in.left+u.dp(14),in.top+u.dp(8),in.right+u.dp(14),in.bottom+u.dp(10));return w;
  });
  var bar=new LinearLayout(p);bar.setGravity(Gravity.CENTER_VERTICAL);
  bar.addView(button("Cancel",0x32ffffff,this::dismiss),u.dp(78),u.dp(44));
  var header=u.label("Contact Poster",17,Color.WHITE);header.setTypeface(Typeface.DEFAULT_BOLD);
  bar.addView(header,new LinearLayout.LayoutParams(0,-2,1));
  bar.addView(button(photo==null?"Photo":"Save",0xff007aff,photo==null?this::choose:this::save),u.dp(78),u.dp(44));
  root.addView(bar,-1,u.dp(54));
  art=new PosterArt(name,true);
  art.update(photo);
  art.depth=fresh||p.getSharedPreferences("depth",0).getBoolean(id,true);
  preview=new View(p);
  preview.setBackground(art);
  preview.setOutlineProvider(new ViewOutlineProvider(){
   public void getOutline(View v,Outline outline){outline.setRoundRect(0,0,v.getWidth(),v.getHeight(),u.dp(25));}
  });
  preview.setClipToOutline(true);
  var stage=new FrameLayout(p);
  stage.addView(preview,new FrameLayout.LayoutParams(1,1,Gravity.CENTER));
  stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   var bounds=p.getWindowManager().getCurrentWindowMetrics().getBounds();
   float ratio=(float)Math.min(bounds.width(),bounds.height())/Math.max(bounds.width(),bounds.height());
   int h=Math.max(1,Math.min(b-t-u.dp(12),Math.round((r-l)/ratio)));
   var lp=preview.getLayoutParams();int w=Math.round(h*ratio);
   if(lp.width!=w||lp.height!=h){lp.width=w;lp.height=h;preview.setLayoutParams(lp);}
  });
  root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
  slider=new SeekBar(p);slider.setMax(400);slider.setContentDescription("Poster zoom");
  amount=u.label("",15,Color.WHITE);
  if(photo!=null){
   preview.setContentDescription("Drag or pinch to frame photo");
   gestures();
   root.addView(u.label("Pinch to zoom · Drag to move",14,0xffbfbfc8),-1,u.dp(26));
   var zoom=new LinearLayout(p);zoom.setGravity(Gravity.CENTER_VERTICAL);
   zoom.addView(amount,u.dp(52),-2);
   zoom.addView(slider,new LinearLayout.LayoutParams(0,u.dp(48),1));
   zoom.addView(button("Reset",0x25ffffff,()->apply(null)),u.dp(70),u.dp(40));
   root.addView(zoom,-1,u.dp(52));
   slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar s,int progress,boolean user){
     if(user)move((1+progress/100f)/crop().zoom(),preview.getWidth()/2f,preview.getHeight()/2f,0,0);
    }
    public void onStartTrackingTouch(SeekBar s){}
    public void onStopTrackingTouch(SeekBar s){}
   });
   apply(photo.crop());
   if(photo.mask()!=null){
    var depth=new Switch(p);depth.setText("Depth Effect   ");depth.setTextColor(Color.WHITE);
    depth.setChecked(art.depth);depth.setOnCheckedChangeListener((v,on)->{art.depth=on;art.invalidateSelf();});
    root.addView(depth,-2,u.dp(46));
   }else{
    var hint=new android.widget.TextView(p);
    hint.setText("For depth, try a clear portrait with space above the head.");
    hint.setTextColor(Color.WHITE);hint.setGravity(android.view.Gravity.CENTER);
    root.addView(hint,-1,u.dp(46));
   }
  }
  var footer=new LinearLayout(p);footer.setGravity(Gravity.CENTER);
  footer.addView(button(photo==null?"Choose Photo":"Change Photo",0x32ffffff,this::choose),u.dp(154),u.dp(48));
  if(photo!=null&&!fresh){
   var remove=button("Remove",0x28ff453a,()->{
    var sheet=new ActionSheet(p,"Remove this contact poster?",null,List.of(
     ActionSheet.Option.destructive("Remove Poster",()->{if(isShowing())persist(null);})));
    p.showSheet(sheet);
   });
   remove.setTextColor(0xffff655e);
   var lp=new LinearLayout.LayoutParams(u.dp(100),u.dp(48));lp.leftMargin=u.dp(10);footer.addView(remove,lp);
  }
  root.addView(footer,-1,u.dp(58));
  setContentView(root);
 }
 TextView button(String text,int tint,Runnable action){
  var button=u.label(text,16,Color.WHITE);
  button.setBackground(u.rounded(tint,26));Motion.attachPress(button,.94f,.8f);
  button.setOnClickListener(v->action.run());
  return button;
 }
 void choose(){dismiss();p.editor.choose();}
 PosterCrop crop(){return art.photo.crop()==null?PosterCrop.CENTER:art.photo.crop();}
 void apply(PosterCrop crop){
  art.update(original.frame(crop));
  float zoom=crop().zoom();
  slider.setProgress(Math.round(100*(zoom-1)));
  amount.setText(String.format(java.util.Locale.getDefault(),"%.1f×",zoom));
 }
 void move(float scale,float fx,float fy,float dx,float dy){
  apply(crop().move(original.image(),preview.getWidth(),preview.getHeight(),scale,fx,fy,dx,dy));
 }
 void gestures(){
  var pinch=new ScaleGestureDetector(p,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
   public boolean onScale(ScaleGestureDetector d){
    move(d.getScaleFactor(),d.getFocusX(),d.getFocusY(),0,0);return true;
   }
  });
  preview.setOnTouchListener((v,event)->{
   pinch.onTouchEvent(event);
   float x=event.getX(),y=event.getY();
   if(event.getActionMasked()==MotionEvent.ACTION_DOWN)dragging=true;
   else if(event.getPointerCount()>1||pinch.isInProgress())dragging=false;
   else if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
    if(dragging)move(1,lastX,lastY,x-lastX,y-lastY);
    dragging=true;
   }else if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL){
    dragging=false;
   }
   lastX=x;lastY=y;return true;
  });
 }
 void save(){persist(art.photo);}
 void persist(Posters.Photo photo){
  boolean depth=art.depth;
  dismiss();
  Posters.worker.execute(()->{
   try{
    if(photo==null)Posters.file(p,id).delete();
    else if(draft)Posters.save(p,id,photo);
    else Posters.saveMask(p,id,photo.mask());
    PosterCrop.write(p,id,photo==null?null:photo.crop());
    var edit=p.getSharedPreferences("depth",0).edit();
    if(photo==null)edit.remove(id);else edit.putBoolean(id,depth);
    edit.apply();
    CallPosters.clear();
    p.runOnUiThread(()->{
     if(p.isDestroyed())return;
     if(p.details!=null&&id.equals(p.details.resolvedId))p.details.displayPhoto(photo);
     p.message(photo==null?"Poster removed":"Contact poster saved");
    });
   }catch(Exception error){p.runOnUiThread(()->p.message("Couldn’t save poster"));}
  });
 }
}
