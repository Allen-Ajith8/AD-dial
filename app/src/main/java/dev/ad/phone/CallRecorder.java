package dev.ad.phone;

import android.content.ContentValues;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.MediaStore.Audio.Media;
import android.telecom.Call;
import java.io.IOException;
import java.util.List;
import static android.Manifest.permission.RECORD_AUDIO;

// A normal dialer can request microphone input only. Telecom may silence it.
final class CallRecorder {
 static final int REQUEST=84;
 final Phone phone;
 MediaRecorder recorder;
 Uri pending;
 Call selected;
 boolean heard;
 long started;
 CallRecorder(Phone phone){this.phone=phone;}
 boolean active(){return recorder!=null;}
 boolean eligible(Call call){
  Telecom t=Telecom.instance;
  return Phone.visible==phone&&phone.addingTo==null&&t!=null&&call!=null&&t.primary==call
   &&t.live.size()==1&&Telecom.state(call)==Call.STATE_ACTIVE
   &&!call.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
   &&!call.getDetails().hasProperty(Call.Details.PROPERTY_CONFERENCE);
 }
 boolean current(){return eligible(selected);}
 void tap(){
  if(active()){stop();phone.render();return;}
  Telecom t=Telecom.instance;
  Call call=t==null?null:t.primary;
  if(!eligible(call)||phone.emergency(Telecom.number(call))){
   phone.message("Recording unavailable for this call.");return;
  }
  if(!phone.granted(RECORD_AUDIO)){
   phone.requestPermissions(new String[]{RECORD_AUDIO},REQUEST);return;
  }
  phone.showSheet(new ActionSheet(phone,
   "Microphone only. The other voice may be missing or Android may block audio. "
   +"Get everyone’s consent first. Leaving the call screen stops recording.",
   null,List.of(ActionSheet.Option.of("Start microphone recording",()->start(call)))));
 }
 void start(Call call){
  if(active()||!eligible(call)||!phone.granted(RECORD_AUDIO))return;
  selected=call;heard=false;
  try{
   ContentValues v=new ContentValues();
   v.put(Media.DISPLAY_NAME,"AD Phone "+System.currentTimeMillis()+".m4a");
   v.put(Media.MIME_TYPE,"audio/mp4");
   v.put(Media.RELATIVE_PATH,"Recordings/AD Phone");
   v.put(Media.IS_PENDING,1);
   var resolver=phone.getContentResolver();
   pending=resolver.insert(Media.EXTERNAL_CONTENT_URI,v);
   if(pending==null)throw new IOException();
   try(var fd=resolver.openFileDescriptor(pending,"w")){
    if(fd==null)throw new IOException();
    recorder=new MediaRecorder(phone);
    recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
    recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
    recorder.setOutputFile(fd.getFileDescriptor());
    recorder.setOnErrorListener((r,what,extra)->{
     if(recorder==r){stop();phone.render();}
    });
    recorder.prepare();recorder.start();
    recorder.getMaxAmplitude();
    started=SystemClock.elapsedRealtime();
    phone.ui.root.postDelayed(monitor,500);
   }
  }catch(IOException|RuntimeException e){
   release();phone.message("Microphone recording unavailable during this call.");
  }
  phone.render();
 }
 final Runnable monitor=this::check;
 void check(){
  if(!active())return;
  try{
   var config=recorder.getActiveRecordingConfiguration();
   heard|=recorder.getMaxAmplitude()>0;
   if(current()&&(config==null||!config.isClientSilenced())
      &&(heard||SystemClock.elapsedRealtime()-started<4000)){
    phone.ui.root.postDelayed(monitor,500);return;
   }
  }catch(RuntimeException ignored){}
  stop();phone.render();
 }
 void stop(){
  if(!active())return;
  boolean saved=false;
  try{
   heard|=recorder.getMaxAmplitude()>0;
   recorder.stop();
   if(heard){
    ContentValues values=new ContentValues();
    values.put(Media.IS_PENDING,0);
    saved=phone.getContentResolver().update(pending,values,null,null)==1;
    if(saved)pending=null;
   }
  }catch(RuntimeException ignored){}
  finally{release();}
  phone.message(saved?"Microphone audio saved in Recordings/AD Phone":"No usable microphone recording was saved.");
 }
 void release(){
  phone.ui.root.removeCallbacks(monitor);
  if(recorder!=null)try{recorder.release();}catch(RuntimeException ignored){}
  if(pending!=null)try{phone.getContentResolver().delete(pending,null,null);}catch(RuntimeException ignored){}
  recorder=null;pending=null;selected=null;
 }
}
