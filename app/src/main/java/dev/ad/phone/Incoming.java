package dev.ad.phone;
import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.telecom.Call;

final class Incoming {
 static void show(Ui u,String name){
  Phone p=u.p;
  Telecom service=Telecom.instance;
  Call call=service==null?null:service.primary;
  String number=Telecom.number(call);
  u.root.setContentDescription("Incoming call from "+name);

  u.root.addView(new Space(p),new LinearLayout.LayoutParams(-1,0,1));
  for(String row:u.rows)if(row.startsWith("waiting\t")){
   String[] fields=row.split("\t",-1);
   var box=new LinearLayout(p);box.setOrientation(1);
   box.setPadding(u.dp(12),u.dp(14),u.dp(12),u.dp(12));
   box.setBackground(u.rounded(0xb2222533,28));
   boolean pending=fields[1].equals("pending");
   box.addView(u.label(pending?"Switching calls…":"Current call · "+fields[2],15,Color.WHITE),-1,u.dp(42));
   if(fields[1].equals("hold"))choice(u,box,"Hold & Accept","answer",0xff23884b,service,call);
   if(!pending&&!fields[1].equals("protected"))choice(u,box,"End & Accept","endanswer",0x45ffffff,service,call);
   if(!pending)choice(u,box,"Decline","reject",0xffcc302b,service,call);
   u.root.addView(box,-1,-2);
   u.root.addView(new Space(p),-1,u.dp(32));
   return;
  }
  controls(u,u.root,service,call,number,false);
 }

 static void preview(Ui u,LinearLayout root){
  root.addView(new Space(u.p),new LinearLayout.LayoutParams(-1,0,1));
  controls(u,root,null,null,"",true);
 }

 private static void controls(Ui u,LinearLayout root,Telecom service,Call call,String number,boolean preview){
  Phone p=u.p;
  LinearLayout actions=new LinearLayout(p);actions.setGravity(17);
  for(String action:new String[]{"remind","silence","message"}){
   String text=action.equals("remind")?"Remind Me":action.equals("silence")?"Silence":"Message";
   var item=new LinearLayout(p);item.setOrientation(1);item.setGravity(17);
   var icon=u.image(action,null,23,Color.WHITE);icon.setBackground(u.glass(0x483c485f));
   item.addView(icon,u.dp(48),u.dp(48));item.addView(u.label(text,13,Color.WHITE),-1,u.dp(28));
   if(action.equals("message")&&number.isEmpty()&&call!=null)item.setAlpha(.45f);
   else if(!preview){
    Motion.attachButton(item,icon,0.88f,u.dp(48));
    item.setOnClickListener(v->{
     v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
     if(action.equals("silence"))p.silenceIncoming(service,call,true);
     else p.dispatch(action);
    });
   }
   actions.addView(item,new LinearLayout.LayoutParams(0,-2,1));
  }
  root.addView(actions,-1,-2);
  FrameLayout track=new FrameLayout(p);
  track.setBackground(u.glass(0x454c5570));
  var caption=u.label("slide to answer",19,Color.WHITE);
  caption.setPadding(u.dp(48),0,0,0);
  track.addView(caption,-1,-1);
  caption.setLetterSpacing(.01f);
  ValueAnimator shimmer=ValueAnimator.ofFloat(-0.6f,1.6f);
  shimmer.setDuration(2200);shimmer.setRepeatCount(ValueAnimator.INFINITE);
  shimmer.addUpdateListener(anim->{
   int w=caption.getWidth();
   if(w<=0)return;
   float pos=(float)anim.getAnimatedValue()*w;
   float band=w*0.32f;
   caption.getPaint().setShader(new LinearGradient(pos-band,0,pos+band,0,
     new int[]{0x88ffffff,0xffffffff,0x88ffffff},new float[]{0f,0.5f,1f},Shader.TileMode.CLAMP));
   caption.invalidate();
  });
  caption.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   public void onViewAttachedToWindow(View v){shimmer.start();}
   public void onViewDetachedFromWindow(View v){shimmer.cancel();}
  });
  var handle=u.image("answer",null,29,0xff29be55);
  handle.setBackground(u.glass(Color.WHITE));
  var lp=new FrameLayout.LayoutParams(u.dp(60),u.dp(60),Gravity.LEFT|Gravity.CENTER_VERTICAL);
  lp.leftMargin=u.dp(5);track.addView(handle,lp);
  track.setContentDescription("Answer call");track.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
  track.setFocusable(!preview);
  if(!preview)installGestures(track,handle,caption,action->{
   if(service!=null&&service==Telecom.instance&&service.primary==call&&call!=null&&Telecom.state(call)==Call.STATE_RINGING)p.dispatch(action);
  });
  var row=new LinearLayout.LayoutParams(-1,u.dp(70));row.setMargins(u.dp(5),u.dp(28),u.dp(5),u.dp(12));
  root.addView(track,row);
  root.addView(new Space(p),-1,u.dp(48));
 }

 static void choice(Ui u,LinearLayout box,String text,String command,int color,Telecom service,Call call){
  var button=u.label(text,18,Color.WHITE);
  button.setBackground(u.glass(color));
  Motion.attachPress(button,.94f,.8f);
  button.setOnClickListener(v->{
   if(service!=null&&service==Telecom.instance&&service.primary==call&&call!=null&&Telecom.state(call)==Call.STATE_RINGING)
    u.p.dispatch(command);
  });
  var lp=new LinearLayout.LayoutParams(-1,u.dp(54));lp.topMargin=u.dp(8);
  box.addView(button,lp);
 }
 static void installGestures(View track,View handle,View caption,java.util.function.Consumer<String> dispatch){
  track.setOnClickListener(v->dispatch.accept("answer"));
  track.setOnLongClickListener(v->{dispatch.accept("reject");return true;});
  track.setAccessibilityDelegate(new View.AccessibilityDelegate(){
   public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
    super.onInitializeAccessibilityNodeInfo(v,info);
    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
      android.view.accessibility.AccessibilityNodeInfo.ACTION_LONG_CLICK,"Decline call"));
   }
  });
  track.setOnTouchListener(new View.OnTouchListener(){
   final int slop=ViewConfiguration.get(track.getContext()).getScaledTouchSlop();
   float downX,downY,offset;
   boolean tracking,moved,second,answered,armed;
   long lastUp=-1;
   final Runnable decline=()->{
    if(tracking&&!moved&&!answered&&track.isShown()&&track.hasWindowFocus()){
     tracking=false;
     track.performLongClick();
    }
   };
   void haptic(View v,boolean heavy){
    try{
     var vib=v.getContext().getSystemService(android.os.Vibrator.class);
     if(vib!=null&&vib.hasVibrator()){
      vib.vibrate(android.os.VibrationEffect.createPredefined(
        heavy?android.os.VibrationEffect.EFFECT_HEAVY_CLICK:android.os.VibrationEffect.EFFECT_CLICK));
      return;
     }
    }catch(RuntimeException ignored){}
    v.performHapticFeedback(
      heavy?HapticFeedbackConstants.CONFIRM:HapticFeedbackConstants.CONTEXT_CLICK,
      HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
   }
   void answerNow(View v,float limit){
    if(answered)return;
    answered=true;
    tracking=false;
    v.removeCallbacks(decline);
    haptic(v,true);
    Motion.springScale(handle,1f,Motion.STIFF_TAP,Motion.DAMP_TAP);
    Motion.txSpring(handle).to(limit,950f,0.88f);
    caption.setAlpha(0f);
    v.performClick();
   }
   public boolean onTouch(View v,MotionEvent e){
    int event=e.getActionMasked();
    float limit=v.getWidth()-handle.getWidth()-2*handle.getLeft();
    if(answered)return true;
    if(event==MotionEvent.ACTION_DOWN){
     v.removeCallbacks(decline);
     downX=e.getX();downY=e.getY();
     float dx=downX-handle.getX()-handle.getWidth()/2f;
     float dy=downY-handle.getY()-handle.getHeight()/2f;
     tracking=limit>0&&Math.hypot(dx,dy)<=handle.getWidth()*0.75f;
     moved=false;
     armed=false;
     second=lastUp>=0&&e.getEventTime()-lastUp<=ViewConfiguration.getDoubleTapTimeout();
     lastUp=-1;
     if(tracking){
      offset=handle.getTranslationX();
      Motion.springScale(handle,1.06f,Motion.STIFF_TAP,0.8f);
      v.postDelayed(decline,ViewConfiguration.getLongPressTimeout());
     }
     return true;
    }
    if(!tracking)return true;
    if(event==MotionEvent.ACTION_MOVE){
     if(Math.hypot(e.getX()-downX,e.getY()-downY)>slop)moved=true;
     if(moved){
      v.removeCallbacks(decline);
      float x=Math.max(0,Math.min(limit,offset+e.getX()-downX));
      handle.setTranslationX(x);caption.setAlpha(Math.max(0,1-2*x/limit));
      boolean nowArmed=limit>0&&x>=limit*.75f;
      if(nowArmed&&!armed){
       haptic(v,false);
      }
      armed=nowArmed;
     }
     return true;
    }
    tracking=false;
    v.removeCallbacks(decline);
    if(event==MotionEvent.ACTION_UP){
     if(moved&&limit>0){
      float x=Math.max(0,Math.min(limit,offset+e.getX()-downX));
      if(x>=limit*.75f){
       answerNow(v,limit);
       return true;
      }
     }else if(!moved){
      if(second)v.performLongClick();
      else lastUp=e.getEventTime();
     }
    }
    armed=false;
    Motion.springScale(handle,1f,Motion.STIFF_TAP,Motion.DAMP_TAP);
    Motion.springToX(handle,0f);
    Motion.springAlpha(caption,1f);
    return true;
   }
  });
 }
}
