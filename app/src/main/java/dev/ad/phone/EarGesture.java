package dev.ad.phone;
import android.hardware.*;
import android.os.SystemClock;
import android.telecom.*;

final class EarGesture implements SensorEventListener {
 final Phone p;
 SensorManager sensors;
 Call call;
 boolean far,near,upright;
 long motion;
 EarGesture(Phone phone){p=phone;}
 static boolean ready(boolean far,boolean near,boolean upright,long elapsed){
  return far&&near&&upright&&elapsed>=0&&elapsed<1800;
 }
 boolean eligible(Telecom t){
  return t!=null&&t.primary!=null&&t.live.size()==1&&t.primary!=t.silenced
   &&Telecom.state(t.primary)==Call.STATE_RINGING&&Phone.visible==p
   &&p.getSharedPreferences("calling",0).getBoolean("lift",false)
   &&t.primary.getDetails().getVideoState()==VideoProfile.STATE_AUDIO_ONLY
   &&!t.primary.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
   &&t.outputs().stream().noneMatch(o->CallPreferences.external(o.kind()));
 }
 void update(Telecom t){
  if(!eligible(t)){stop();return;}
  if(call==t.primary)return;
  stop();call=t.primary;
  sensors=p.getSystemService(SensorManager.class);
  for(int type:new int[]{Sensor.TYPE_PROXIMITY,Sensor.TYPE_ACCELEROMETER}){
   var sensor=sensors.getDefaultSensor(type);
   if(sensor==null||!sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_UI)){stop();return;}
  }
 }
 void stop(){
  if(sensors!=null)sensors.unregisterListener(this);
  sensors=null;call=null;motion=0;near=far=upright=false;p.ui.root.removeCallbacks(accept);
 }
 final Runnable accept=this::accept;
 void accept(){
  var t=Telecom.instance;
  if(call==null||!eligible(t)||call!=t.primary||!ready(far,near,upright,SystemClock.elapsedRealtime()-motion))return;
  var c=call;stop();t.acceptWaiting(c,false);
 }
 public void onSensorChanged(SensorEvent e){
  if(call==null)return;
  if(e.sensor.getType()==Sensor.TYPE_PROXIMITY){
   near=e.values[0]<Math.min(5,e.sensor.getMaximumRange());
   if(!near){far=true;p.ui.root.removeCallbacks(accept);}
   else if(far&&motion!=0)p.ui.root.postDelayed(accept,350);
  }else{
   float x=e.values[0],y=e.values[1],z=e.values[2];
   upright=y>5&&Math.abs(z)<6;
   if(far&&!near&&Math.abs(Math.sqrt(x*x+y*y+z*z)-9.81)>1.4)motion=SystemClock.elapsedRealtime();
  }
 }
 public void onAccuracyChanged(Sensor sensor,int accuracy){}
}
