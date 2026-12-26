package dev.ad.phone;

import android.app.KeyguardManager;
import android.hardware.camera2.*;
import android.os.Handler;
import android.os.Looper;
import android.telecom.*;

final class RingFlash extends CameraManager.TorchCallback implements Runnable {
 static final int REQUEST=85;
 final Phone p;
 final Handler handler=new Handler(Looper.getMainLooper());
 CameraManager cameras;
 String id;
 Call call;
 boolean started,lit;
 RingFlash(Phone phone){p=phone;}
 boolean eligible(Telecom t){
  if(t==null||t.primary==null||Phone.visible!=p||t.primary==t.silenced||t.live.size()!=1
     ||Telecom.state(t.primary)!=Call.STATE_RINGING||!p.getSharedPreferences("calling",0).getBoolean("flash",false)
     ||!p.granted(android.Manifest.permission.CAMERA)||!p.getSystemService(KeyguardManager.class).isKeyguardLocked())return false;
  var extras=t.primary.getDetails().getExtras();
  return extras==null||!extras.getBoolean(Call.EXTRA_SILENT_RINGING_REQUESTED);
 }
 void update(Telecom t){
  if(!eligible(t)){stop();return;}
  if(call==t.primary)return;
  stop();call=t.primary;
  cameras=p.getSystemService(CameraManager.class);
  try{
   for(String key:cameras.getCameraIdList()){
    var info=cameras.getCameraCharacteristics(key);
    if(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))&&
       Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(info.get(CameraCharacteristics.LENS_FACING))){
     id=key;cameras.registerTorchCallback(this,handler);return;
    }
   }
  }catch(CameraAccessException|RuntimeException ignored){stop();}
 }
 public void onTorchModeChanged(String key,boolean on){
  if(!key.equals(id))return;
  if(!started){
   if(on){stop();return;}
   started=true;handler.post(this);
  }else if(on!=lit){lit=false;stop();}
 }
 public void onTorchModeUnavailable(String key){if(key.equals(id))stop();}
 public void run(){
  Telecom t=Telecom.instance;
  if(!eligible(t)||t.primary!=call){stop();return;}
  try{
   cameras.setTorchMode(id,!lit);lit=!lit;
   handler.postDelayed(this,lit?140:1360);
  }catch(CameraAccessException|RuntimeException ignored){stop();}
 }
 void stop(){
  handler.removeCallbacks(this);
  if(id!=null){
   cameras.unregisterTorchCallback(this);
   if(lit)try{cameras.setTorchMode(id,false);}catch(CameraAccessException|RuntimeException ignored){}
  }
  id=null;call=null;started=false;lit=false;
 }
}
