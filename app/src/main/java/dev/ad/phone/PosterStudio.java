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
 Dialog full;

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
  var prefs=p.getSharedPreferences("depth",0);
  art.depth=fresh||prefs.getBoolean(id,true);
  art.depthMode=fresh?Posters.MODE_AUTO:prefs.getInt("mode:"+id,prefs.getBoolean("manual:"+id,false)?Posters.MODE_MANUAL:Posters.MODE_AUTO);
  art.depthCut=fresh?Posters.DEFAULT_CUT:prefs.getFloat("cut:"+id,Posters.DEFAULT_CUT);
  art.textPos=fresh?Posters.DEFAULT_TEXT_POS:prefs.getFloat("textPos:"+id,Posters.DEFAULT_TEXT_POS);
  art.textSize=fresh?Posters.DEFAULT_TEXT_SIZE:prefs.getFloat("textSize:"+id,Posters.DEFAULT_TEXT_SIZE);
  art.textSpacing=fresh?Posters.DEFAULT_TEXT_SPACING:prefs.getFloat("textSpacing:"+id,Posters.DEFAULT_TEXT_SPACING);
  preview=new View(p){
   protected boolean verifyDrawable(android.graphics.drawable.Drawable d){return d==art||super.verifyDrawable(d);}
   protected void onDraw(Canvas canvas){
    Rect size=callSize();
    int saved=canvas.save();
    canvas.scale((float)getWidth()/size.width(),(float)getHeight()/size.height());
    art.setBounds(size);
    art.draw(canvas);
    canvas.restoreToCount(saved);
   }
  };
  art.setCallback(preview);
  preview.setOutlineProvider(new ViewOutlineProvider(){
   public void getOutline(View v,Outline outline){outline.setRoundRect(0,0,v.getWidth(),v.getHeight(),u.dp(25));}
  });
  preview.setClipToOutline(true);
  var stage=new FrameLayout(p);
  stage.addView(preview,new FrameLayout.LayoutParams(1,1,Gravity.CENTER));
  stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
   var bounds=callSize();
   float ratio=(float)bounds.width()/bounds.height();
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
   var tools=new LinearLayout(p);tools.setGravity(Gravity.CENTER_VERTICAL);
   tools.addView(u.label("Pinch to zoom · Drag to move",13,0xffbfbfc8),new LinearLayout.LayoutParams(0,-2,1));
   tools.addView(button("Preview",0x32ffffff,this::showPreview),u.dp(92),u.dp(40));
   root.addView(tools,-1,u.dp(46));

   var tabRow=new LinearLayout(p);tabRow.setOrientation(LinearLayout.HORIZONTAL);
   tabRow.setGravity(Gravity.CENTER);tabRow.setBackground(u.rounded(0x22ffffff,18));
   tabRow.setPadding(u.dp(3),u.dp(3),u.dp(3),u.dp(3));
   var photoTab=u.label("Photo",14,Color.WHITE);
   var textTab=u.label("Text",14,Color.WHITE);
   tabRow.addView(photoTab,new LinearLayout.LayoutParams(u.dp(86),u.dp(32)));
   tabRow.addView(textTab,new LinearLayout.LayoutParams(u.dp(86),u.dp(32)));
   var tlp=new LinearLayout.LayoutParams(-2,-2);tlp.topMargin=u.dp(2);tlp.bottomMargin=u.dp(4);
   root.addView(tabRow,tlp);

   var photoPanel=new LinearLayout(p);photoPanel.setOrientation(LinearLayout.VERTICAL);
   var textPanel=new LinearLayout(p);textPanel.setOrientation(LinearLayout.VERTICAL);
   textPanel.setVisibility(View.GONE);

   var zoom=new LinearLayout(p);zoom.setGravity(Gravity.CENTER_VERTICAL);
   zoom.addView(amount,u.dp(44),-2);
   zoom.addView(stepButton("−",()->move(Math.max(1f,crop().zoom()-0.1f)/crop().zoom(),preview.getWidth()/2f,preview.getHeight()/2f,0,0)),u.dp(30),u.dp(30));
   zoom.addView(slider,new LinearLayout.LayoutParams(0,u.dp(44),1));
   zoom.addView(stepButton("+",()->move(Math.min(5f,crop().zoom()+0.1f)/crop().zoom(),preview.getWidth()/2f,preview.getHeight()/2f,0,0)),u.dp(30),u.dp(30));
   var zr=button("Reset",0x25ffffff,()->apply(null));zr.setTextSize(13);
   var zrlp=new LinearLayout.LayoutParams(u.dp(56),u.dp(34));zrlp.leftMargin=u.dp(6);
   zoom.addView(zr,zrlp);
   photoPanel.addView(zoom,-1,u.dp(46));
   slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar s,int progress,boolean user){
     if(user)move((1+progress/100f)/crop().zoom(),preview.getWidth()/2f,preview.getHeight()/2f,0,0);
    }
    public void onStartTrackingTouch(SeekBar s){}
    public void onStopTrackingTouch(SeekBar s){}
   });
   apply(photo.crop());
   if(photo.hasAnyMask()){
    var depthControls=new LinearLayout(p);depthControls.setOrientation(LinearLayout.VERTICAL);
    depthControls.setGravity(Gravity.CENTER_HORIZONTAL);
    var depth=new Switch(p);depth.setText("Depth Effect   ");depth.setTextColor(Color.WHITE);
    depth.setChecked(art.depth);
    var modeRow=new LinearLayout(p);modeRow.setOrientation(LinearLayout.HORIZONTAL);
    modeRow.setGravity(Gravity.CENTER);modeRow.setBackground(u.rounded(0x28ffffff,18));
    modeRow.setPadding(u.dp(3),u.dp(3),u.dp(3),u.dp(3));
    String[] modeLabels={"Auto","Matte","Depth","Manual"};
    TextView[] modeBtns=new TextView[4];
    var cutRow=new LinearLayout(p);cutRow.setOrientation(LinearLayout.HORIZONTAL);
    cutRow.setGravity(Gravity.CENTER_VERTICAL);
    var cutLabel=u.label("Depth",14,0xffbfbfc8);
    var cutSlider=new SeekBar(p);cutSlider.setMax(70);
    cutSlider.setProgress(Math.round((art.depthCut-0.15f)*100f));
    cutRow.addView(cutLabel,u.dp(46),-2);
    cutRow.addView(stepButton("−",()->{
     art.depthCut=Math.max(0.15f,art.depthCut-0.01f);
     art.depthMode=Posters.MODE_MANUAL;
     cutSlider.setProgress(Math.round((art.depthCut-0.15f)*100f));
     art.invalidateSelf();
    }),u.dp(30),u.dp(30));
    cutRow.addView(cutSlider,new LinearLayout.LayoutParams(0,u.dp(40),1));
    cutRow.addView(stepButton("+",()->{
     art.depthCut=Math.min(0.85f,art.depthCut+0.01f);
     art.depthMode=Posters.MODE_MANUAL;
     cutSlider.setProgress(Math.round((art.depthCut-0.15f)*100f));
     art.invalidateSelf();
    }),u.dp(30),u.dp(30));
    Runnable syncMode=()->{
     boolean showModes=art.depth&&photo.hasDepth();
     modeRow.setVisibility(showModes?View.VISIBLE:View.GONE);
     cutRow.setVisibility(showModes&&art.depthMode==Posters.MODE_MANUAL?View.VISIBLE:View.GONE);
     for(int i=0;i<4;i++){
      if(modeBtns[i]!=null)modeBtns[i].setBackground(art.depthMode==i?u.rounded(0xff007aff,15):null);
     }
    };
    for(int i=0;i<4;i++){
     int mode=i;
     var btn=u.label(modeLabels[i],13,Color.WHITE);
     btn.setOnClickListener(v->{
      art.depthMode=mode;
      if(!art.depth){art.depth=true;depth.setChecked(true);}
      syncMode.run();art.invalidateSelf();
     });
     modeBtns[i]=btn;
     modeRow.addView(btn,new LinearLayout.LayoutParams(u.dp(66),u.dp(32)));
    }
    cutSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
     public void onProgressChanged(SeekBar s,int progress,boolean user){
      if(user){
       art.depthCut=0.15f+progress/100f;
       art.depthMode=Posters.MODE_MANUAL;
       syncMode.run();
       art.invalidateSelf();
      }
     }
     public void onStartTrackingTouch(SeekBar s){}
     public void onStopTrackingTouch(SeekBar s){}
    });
    depth.setOnCheckedChangeListener((v,on)->{
     art.depth=on;syncMode.run();art.invalidateSelf();
    });
    depthControls.addView(depth,-2,u.dp(40));
    var mlp=new LinearLayout.LayoutParams(-2,-2);mlp.topMargin=u.dp(2);
    depthControls.addView(modeRow,mlp);
    depthControls.addView(cutRow,new LinearLayout.LayoutParams(-1,u.dp(40)));
    syncMode.run();
    photoPanel.addView(depthControls,-1,-2);
   }else{
    var hint=new android.widget.TextView(p);
    hint.setText("For depth, try a clear portrait with space above the head.");
    hint.setTextColor(Color.WHITE);hint.setGravity(android.view.Gravity.CENTER);
    photoPanel.addView(hint,-1,u.dp(46));
   }

   // Text controls: Position, Font Size, Letter Spacing — each with its own individual Reset button.
   var posSlider=new SeekBar(p);posSlider.setMax(36);
   var posVal=u.label("",13,Color.WHITE);
   Runnable syncPos=()->{
    int prog=Math.round((art.textPos+0.12f)*100f);
    posSlider.setProgress(Math.max(0,Math.min(36,prog)));
    posVal.setText(String.format(java.util.Locale.getDefault(),"%+d%%",Math.round(art.textPos*100f)));
   };
   posSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar s,int progress,boolean user){
     if(user){art.textPos=-0.12f+progress/100f;syncPos.run();art.invalidateSelf();}
    }
    public void onStartTrackingTouch(SeekBar s){}
    public void onStopTrackingTouch(SeekBar s){}
   });
   syncPos.run();
   textPanel.addView(controlRow("Position",posVal,posSlider,
    ()->{art.textPos=Math.max(-0.12f,art.textPos-0.01f);syncPos.run();art.invalidateSelf();},
    ()->{art.textPos=Math.min(0.24f,art.textPos+0.01f);syncPos.run();art.invalidateSelf();},
    ()->{art.textPos=Posters.DEFAULT_TEXT_POS;syncPos.run();art.invalidateSelf();}),-1,u.dp(46));

   var sizeSlider=new SeekBar(p);sizeSlider.setMax(85);
   var sizeVal=u.label("",13,Color.WHITE);
   Runnable syncSize=()->{
    int prog=Math.round((art.textSize-0.60f)*100f);
    sizeSlider.setProgress(Math.max(0,Math.min(85,prog)));
    sizeVal.setText(String.format(java.util.Locale.getDefault(),"%.2f×",art.textSize));
   };
   sizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar s,int progress,boolean user){
     if(user){art.textSize=0.60f+progress/100f;syncSize.run();art.invalidateSelf();}
    }
    public void onStartTrackingTouch(SeekBar s){}
    public void onStopTrackingTouch(SeekBar s){}
   });
   syncSize.run();
   textPanel.addView(controlRow("Size",sizeVal,sizeSlider,
    ()->{art.textSize=Math.max(0.60f,art.textSize-0.05f);syncSize.run();art.invalidateSelf();},
    ()->{art.textSize=Math.min(1.45f,art.textSize+0.05f);syncSize.run();art.invalidateSelf();},
    ()->{art.textSize=Posters.DEFAULT_TEXT_SIZE;syncSize.run();art.invalidateSelf();}),-1,u.dp(46));

   var spaceSlider=new SeekBar(p);spaceSlider.setMax(56);
   var spaceVal=u.label("",13,Color.WHITE);
   Runnable syncSpace=()->{
    int prog=Math.round((art.textSpacing+0.10f)/0.005f);
    spaceSlider.setProgress(Math.max(0,Math.min(56,prog)));
    spaceVal.setText(String.format(java.util.Locale.getDefault(),"%+.2f",art.textSpacing));
   };
   spaceSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar s,int progress,boolean user){
     if(user){art.textSpacing=-0.10f+progress*0.005f;syncSpace.run();art.invalidateSelf();}
    }
    public void onStartTrackingTouch(SeekBar s){}
    public void onStopTrackingTouch(SeekBar s){}
   });
   syncSpace.run();
   textPanel.addView(controlRow("Spacing",spaceVal,spaceSlider,
    ()->{art.textSpacing=Math.max(-0.10f,art.textSpacing-0.005f);syncSpace.run();art.invalidateSelf();},
    ()->{art.textSpacing=Math.min(0.18f,art.textSpacing+0.005f);syncSpace.run();art.invalidateSelf();},
    ()->{art.textSpacing=Posters.DEFAULT_TEXT_SPACING;syncSpace.run();art.invalidateSelf();}),-1,u.dp(46));

   Runnable[] showTab=new Runnable[2];
   showTab[0]=()->{
    photoTab.setBackground(u.rounded(0xff007aff,15));textTab.setBackground(null);
    photoPanel.setVisibility(View.VISIBLE);textPanel.setVisibility(View.GONE);
   };
   showTab[1]=()->{
    textTab.setBackground(u.rounded(0xff007aff,15));photoTab.setBackground(null);
    textPanel.setVisibility(View.VISIBLE);photoPanel.setVisibility(View.GONE);
   };
   photoTab.setOnClickListener(v->showTab[0].run());
   textTab.setOnClickListener(v->showTab[1].run());
   showTab[0].run();

   root.addView(photoPanel,-1,-2);
   root.addView(textPanel,-1,-2);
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
 Rect callSize(){
  int w=u.root.getWidth(),h=u.root.getHeight();
  if(w>0&&h>0)return new Rect(0,0,w,h);
  var bounds=p.getWindowManager().getCurrentWindowMetrics().getBounds();
  return new Rect(0,0,bounds.width(),bounds.height());
 }
 LinearLayout callPreview(){
  var screen=new LinearLayout(p);
  screen.setOrientation(LinearLayout.VERTICAL);
  screen.setForceDarkAllowed(false);
  screen.setPadding(u.root.getPaddingLeft(),u.root.getPaddingTop(),u.root.getPaddingRight(),u.root.getPaddingBottom());
  var poster=new PosterArt(art.name,true);
  poster.apply(new CallPosters.Result(art.photo,art.depth,art.depthMode,art.depthCut,art.textPos,art.textSize,art.textSpacing));
  screen.setBackground(poster);
  Incoming.preview(u,screen);
  return screen;
 }
 void showPreview(){
  if(full!=null&&full.isShowing())return;
  var dialog=new Dialog(p,android.R.style.Theme_Material_NoActionBar);
  full=dialog;
  var screen=callPreview();
  screen.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  var frame=new FrameLayout(p);
  frame.addView(screen,-1,-1);
  var close=new View(p);
  close.setContentDescription("Close incoming call preview");
  close.setOnClickListener(v->dialog.dismiss());
  frame.addView(close,-1,-1);
  dialog.setContentView(frame);
  dialog.getWindow().setDecorFitsSystemWindows(false);
  dialog.getWindow().setLayout(-1,-1);
  dialog.show();
  p.message("Incoming call preview · Tap anywhere to edit");
 }
 @Override public void dismiss(){
  if(full!=null)full.dismiss();
  super.dismiss();
 }
 TextView stepButton(String symbol,Runnable action){
  var b=u.label(symbol,18,Color.WHITE);
  b.setBackground(u.rounded(0x28ffffff,15));
  Motion.attachPress(b,.88f,.75f);
  b.setOnClickListener(v->action.run());
  return b;
 }
 LinearLayout controlRow(String name,TextView value,SeekBar bar,Runnable onMinus,Runnable onPlus,Runnable onReset){
  var row=new LinearLayout(p);row.setGravity(Gravity.CENTER_VERTICAL);
  var lbl=u.label(name,12,0xffbfbfc8);lbl.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  row.addView(lbl,u.dp(48),-2);
  value.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
  value.setTextSize(12);
  row.addView(value,u.dp(42),-2);
  var mlp=new LinearLayout.LayoutParams(u.dp(30),u.dp(30));mlp.leftMargin=u.dp(4);
  row.addView(stepButton("−",onMinus),mlp);
  row.addView(bar,new LinearLayout.LayoutParams(0,u.dp(42),1));
  row.addView(stepButton("+",onPlus),u.dp(30),u.dp(30));
  var r=button("Reset",0x25ffffff,onReset);r.setTextSize(13);
  var rlp=new LinearLayout.LayoutParams(u.dp(56),u.dp(32));rlp.leftMargin=u.dp(6);
  row.addView(r,rlp);
  return row;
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
  int mode=art.depthMode;
  float cut=art.depthCut;
  float textPos=art.textPos;
  float textSize=art.textSize;
  float textSpacing=art.textSpacing;
  dismiss();
  Posters.worker.execute(()->{
   try{
    if(photo==null)Posters.file(p,id).delete();
    else if(draft)Posters.save(p,id,photo);
    else Posters.saveMasks(p,id,photo.mask(),photo.depth());
    PosterCrop.write(p,id,photo==null?null:photo.crop());
    var edit=p.getSharedPreferences("depth",0).edit();
    if(photo==null){
     edit.remove(id).remove("mode:"+id).remove("manual:"+id).remove("cut:"+id).remove("isDepth:"+id)
      .remove("textPos:"+id).remove("textSize:"+id).remove("textSpacing:"+id);
    }else{
     edit.putBoolean(id,depth).putInt("mode:"+id,mode).putFloat("cut:"+id,cut)
      .putFloat("textPos:"+id,textPos).putFloat("textSize:"+id,textSize).putFloat("textSpacing:"+id,textSpacing);
    }
    edit.apply();
    if(id.startsWith(CallPosters.SLOT)){
     var prefs=CallFilter.prefs(p);
     if(photo!=null)prefs.edit().putString("background",id).apply();
     else if(id.equals(prefs.getString("background","")))prefs.edit().remove("background").apply();
    }
    CallPosters.clear();
    p.runOnUiThread(()->{
     if(p.isDestroyed())return;
     if(p.details!=null&&id.equals(p.details.resolvedId))p.details.displayPhoto(photo);
     if(p.settingsPage!=null&&id.startsWith(CallPosters.SLOT))p.settingsPage.rebuild();
     p.message(photo==null?"Poster removed":"Contact poster saved");
    });
   }catch(Exception error){p.runOnUiThread(()->p.message("Couldn’t save poster"));}
  });
 }
}
