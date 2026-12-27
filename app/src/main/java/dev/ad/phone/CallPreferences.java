package dev.ad.phone;

import android.os.*;
import android.telecom.*;
import java.util.*;

final class CallPreferences {
 final Telecom t;
 final Set<Call> answered=Collections.newSetFromMap(new IdentityHashMap<>());
 final Set<Call> routed=Collections.newSetFromMap(new IdentityHashMap<>());
 Call pending,attempted;
 CallPreferences(Telecom service){t=service;}
 boolean on(String key){return t.getSharedPreferences("calling",0).getBoolean(key,false);}
 static boolean external(AudioOutputs.Kind k){
  return k==AudioOutputs.Kind.BLUETOOTH||k==AudioOutputs.Kind.CAR||k==AudioOutputs.Kind.HEADSET;
 }
 boolean canAnswer(Call c){
  if(c==null||t!=Telecom.instance||c!=t.primary||t.live.size()!=1||c==t.silenced||c==attempted
    ||Telecom.state(c)!=Call.STATE_RINGING||!on("autoAnswer")
    ||c.getDetails().getCallDirection()!=Call.Details.DIRECTION_INCOMING
    ||c.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
    ||c.getDetails().getVideoState()!=VideoProfile.STATE_AUDIO_ONLY)return false;
  var extras=c.getDetails().getExtras();
  return (extras==null||!extras.getBoolean(Call.EXTRA_SILENT_RINGING_REQUESTED))
   &&external(AudioOutputs.current(t.outputs()));
 }
 final Runnable answer=this::answerNow;
 Call reminding;
 final Runnable reminder=this::minute;
 void minute(){
  if(reminding==null||t.primary!=reminding||Telecom.state(reminding)!=Call.STATE_ACTIVE||!on("minute"))return;
  vibrate(75);
  scheduleMinute();
 };
 void scheduleMinute(){
  long elapsed=SystemClock.elapsedRealtime()-t.connected.getOrDefault(reminding,SystemClock.elapsedRealtime());
  t.handler.postDelayed(reminder,60000-Math.floorMod(elapsed,60000L));
 }
 void answerNow(){
  Call c=pending;pending=null;
  if(!canAnswer(c))return;
  attempted=c;
  try{c.answer(VideoProfile.STATE_AUDIO_ONLY);}catch(RuntimeException ignored){t.unavailable("Please answer manually.");}
 }
 void update(){
  Call c=t.primary;
  Call active=c!=null&&Telecom.state(c)==Call.STATE_ACTIVE&&on("minute")?c:null;
  if(active!=reminding){
   t.handler.removeCallbacks(reminder);reminding=active;
   if(active!=null)scheduleMinute();
  }
  boolean auto=canAnswer(c);
  if(!auto||pending!=c){
   t.handler.removeCallbacks(answer);pending=null;
   if(auto){
    pending=c;
    t.handler.postDelayed(answer,1000L*t.getSharedPreferences("calling",0).getInt("delay",5));
   }
  }
  if(c==null||Telecom.state(c)!=Call.STATE_ACTIVE)return;
  if(answered.add(c))pulse(40);
  if(!on("speaker")||routed.contains(c)||t.live.size()!=1||
    c.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL))return;
  var outputs=t.outputs();
  if(outputs.isEmpty())return;
  if(outputs.stream().anyMatch(o->external(o.kind()))||AudioOutputs.current(outputs)==AudioOutputs.Kind.SPEAKER){
   routed.add(c);return;
  }
  if(AudioOutputs.current(outputs)==AudioOutputs.Kind.EAR)
   for(var out:outputs)if(out.kind()==AudioOutputs.Kind.SPEAKER){routed.add(c);t.route(t.id,out);break;}
 }
 void removed(Call c){
  if(answered.remove(c))pulse(80);
  routed.remove(c);
  if(attempted==c)attempted=null;
 }
 void pulse(int duration){
  if(on("vibrate"))vibrate(duration);
 }
 void vibrate(int duration){
  try{
   t.getSystemService(VibratorManager.class).getDefaultVibrator().vibrate(
     VibrationEffect.createOneShot(duration,VibrationEffect.DEFAULT_AMPLITUDE));
  }catch(RuntimeException ignored){}
 }
}
