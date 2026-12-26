package dev.ad.phone;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.widget.Toast;
import android.media.MediaRecorder;
import android.net.Uri;
import android.provider.MediaStore.Audio.Media;
import android.telecom.Call;
import java.io.IOException;
import java.util.List;
import static android.Manifest.permission.RECORD_AUDIO;

// A normal dialer can request microphone input only. Telecom may silence it.
public final class CallRecorder extends Service {
 static final int REQUEST=84;
 static final String STOP="dev.ad.phone.STOP_RECORDING";
 static final int NOTICE=21;
 static CallRecorder running;
 final Handler handler=new Handler(Looper.getMainLooper());
 long session;
 MediaRecorder recorder;
 Uri pending;
 Call selected;
 boolean heard;
 long started;
 public IBinder onBind(Intent intent){return null;}
 static boolean active(){return running!=null;}
 static boolean eligible(Call call){
  Telecom t=Telecom.instance;
  return t!=null&&call!=null&&t.primary==call
   &&t.live.size()==1&&Telecom.state(call)==Call.STATE_ACTIVE
   &&!call.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
   &&!call.getDetails().hasProperty(Call.Details.PROPERTY_CONFERENCE);
 }
 static boolean current(){return active()&&eligible(running.selected);}
 static void stopCurrent(){if(active())running.stop();}
 static void automatic(Phone p,Telecom t){
  Call call=t.primary;
  if(!eligible(call)||!p.getSharedPreferences("calling",0).getBoolean("autoRecord",false)
     ||!t.recordAttempted.add(call)||active()||!p.granted(RECORD_AUDIO)
     ||p.emergency(Telecom.number(call))||!p.getSystemService(NotificationManager.class).areNotificationsEnabled())return;
  try{p.startForegroundService(new Intent(p,CallRecorder.class).putExtra("call",t.id));}
  catch(RuntimeException error){p.message("Couldn’t start automatic recording.");}
 }
 static void tap(Phone phone){
  if(active()){stopCurrent();return;}
  Telecom t=Telecom.instance;
  Call call=t==null?null:t.primary;
  if(Phone.visible!=phone||phone.addingTo!=null||!eligible(call)||phone.emergency(Telecom.number(call))){
   phone.message("Recording unavailable for this call.");return;
  }
  if(!phone.granted(RECORD_AUDIO)){
   phone.requestPermissions(new String[]{RECORD_AUDIO},REQUEST);return;
  }
  var manager=phone.getSystemService(NotificationManager.class);
  var recChannel=manager.getNotificationChannel("recording");
  if(!manager.areNotificationsEnabled()||(recChannel!=null&&recChannel.getImportance()==NotificationManager.IMPORTANCE_NONE)){
   phone.message("Enable recording notifications to see and stop recording.");return;
  }
  phone.showSheet(new ActionSheet(phone,
   "Microphone only. The other voice may be missing or Android may block audio. "
   +"Get everyone’s consent first. Recording continues when minimized. Stop it from the notification.",
   null,List.of(ActionSheet.Option.of("Start microphone recording",()->{
    if(Phone.visible!=phone||phone.addingTo!=null||!eligible(call)||!phone.granted(RECORD_AUDIO))return;
    try{phone.startForegroundService(new Intent(phone,CallRecorder.class).putExtra("call",t.id));}
    catch(RuntimeException e){phone.message("Couldn’t start microphone recording.");}
   }))));
 }
 static Notification notice(Context ctx,long token){
  var stop=PendingIntent.getBroadcast(ctx,NOTICE,new Intent(ctx,Actions.class).setAction(STOP)
    .setIdentifier(Long.toString(token)).putExtra("session",token),PendingIntent.FLAG_IMMUTABLE);
  var open=PendingIntent.getActivity(ctx,NOTICE,new Intent(ctx,Phone.class).setAction("dev.ad.phone.SHOW"),PendingIntent.FLAG_IMMUTABLE);
  return new Notification.Builder(ctx,"recording").setSmallIcon(android.R.drawable.ic_btn_speak_now)
    .setContentTitle("Recording microphone").setContentText("AD Phone · Tap to return to call")
    .setOngoing(true).setOnlyAlertOnce(true).setUsesChronometer(true).setWhen(System.currentTimeMillis())
    .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
    .setContentIntent(open).addAction(android.R.drawable.ic_media_pause,"Stop recording",stop).build();
 }
 public int onStartCommand(Intent intent,int flags,int startId){
  if(active())return START_NOT_STICKY;
  session=System.nanoTime();
  var manager=getSystemService(NotificationManager.class);
  manager.createNotificationChannel(new NotificationChannel("recording","Microphone recording",NotificationManager.IMPORTANCE_LOW));
  try{
   startForeground(NOTICE,notice(this,session),ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
  }catch(RuntimeException e){
   stopSelf();
   message("Microphone recording unavailable during this call.");
   return START_NOT_STICKY;
  }
  var t=Telecom.instance;
  var phone=Phone.visible;
  var recChannel=manager.getNotificationChannel("recording");
  if(intent==null||phone==null||phone.addingTo!=null||t==null||t.id!=intent.getLongExtra("call",-1)
     ||!eligible(t.primary)||!phone.granted(RECORD_AUDIO)
     ||!manager.areNotificationsEnabled()
     ||(recChannel!=null&&recChannel.getImportance()==NotificationManager.IMPORTANCE_NONE)){
   release();return START_NOT_STICKY;
  }
  selected=t.primary;heard=false;
  try{
   ContentValues v=new ContentValues();
   v.put(Media.DISPLAY_NAME,"AD Phone "+System.currentTimeMillis()+".m4a");
   v.put(Media.MIME_TYPE,"audio/mp4");
   v.put(Media.RELATIVE_PATH,"Recordings/AD Phone");
   v.put(Media.IS_PENDING,1);
   var resolver=getContentResolver();
   pending=resolver.insert(Media.EXTERNAL_CONTENT_URI,v);
   if(pending==null)throw new IOException();
   try(var fd=resolver.openFileDescriptor(pending,"w")){
    if(fd==null)throw new IOException();
    recorder=new MediaRecorder(this);
    recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
    recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
    recorder.setOutputFile(fd.getFileDescriptor());
    recorder.setOnErrorListener((r,what,extra)->{
     if(recorder==r)stop();
    });
    recorder.prepare();recorder.start();
    recorder.getMaxAmplitude();
    running=this;
    started=SystemClock.elapsedRealtime();
    handler.postDelayed(monitor,500);
   }
  }catch(IOException|RuntimeException e){
   release();message("Microphone recording unavailable during this call.");
  }
  if(Phone.visible!=null)Phone.visible.render();
  return START_NOT_STICKY;
 }
 void message(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
 final Runnable monitor=this::check;
 void check(){
  if(!active())return;
  try{
   var config=recorder.getActiveRecordingConfiguration();
   heard|=recorder.getMaxAmplitude()>0;
   if(current()&&(config==null||!config.isClientSilenced())
      &&(heard||SystemClock.elapsedRealtime()-started<4000)){
    handler.postDelayed(monitor,500);return;
   }
  }catch(RuntimeException ignored){}
  stop();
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
    saved=getContentResolver().update(pending,values,null,null)==1;
    if(saved)pending=null;
   }
  }catch(RuntimeException ignored){}
  finally{release();}
  message(saved?"Microphone audio saved in Recordings/AD Phone":"No usable microphone recording was saved.");
 }
 public void onDestroy(){
  if(running==this)stop();
  super.onDestroy();
 }
 void release(){
  handler.removeCallbacks(monitor);
  if(recorder!=null)try{recorder.release();}catch(RuntimeException ignored){}
  if(pending!=null)try{getContentResolver().delete(pending,null,null);}catch(RuntimeException ignored){}
  recorder=null;pending=null;selected=null;
  if(running==this)running=null;
  stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
  if(Phone.visible!=null)Phone.visible.ui.root.post(()->{
   if(Phone.visible!=null&&!Phone.visible.isFinishing())Phone.visible.render();
  });
 }
}
