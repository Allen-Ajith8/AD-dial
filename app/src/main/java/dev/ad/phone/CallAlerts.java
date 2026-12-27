package dev.ad.phone;

import android.app.*;
import android.content.*;
import android.telecom.TelecomManager;
import android.os.Build;

public final class CallAlerts extends BroadcastReceiver {
 static final int ACTIVE=12, RINGING=13, MISSED=14, ENDED=16;
 static final int END_MS=1100;
 static SharedPreferences prefs(Context ctx){return ctx.getSharedPreferences("alerts",0);}
 static boolean alertsPref(Context ctx){return prefs(ctx).getBoolean("alerts_on",true);}
 static boolean fullPref(Context ctx){return prefs(ctx).getBoolean("full_on",true);}
 static boolean livePref(Context ctx){return prefs(ctx).getBoolean("live_on",true);}
 static boolean btPref(Context ctx){return prefs(ctx).getBoolean("bt_id",true);}
 static int previewSec(Context ctx){return prefs(ctx).getInt("preview_sec",15);}
 static String talkTime(long elapsedMs){
  long seconds=Math.max(0,elapsedMs)/1000;
  if(seconds>=3600)return String.format(java.util.Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
  return String.format(java.util.Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
 }
 static Notification ended(Context ctx,String duration){
  return ended(ctx,duration,"Call ended · "+duration);
 }
 static Notification ended(Context ctx,String duration,String status){
  var b=new Notification.Builder(ctx,"ongoing").setSmallIcon(android.R.drawable.sym_action_call)
    .setContentTitle(status).setContentText(status.startsWith("Call ended · ")?"Total talk time · "+duration:null)
    .setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
    .setOngoing(true).setOnlyAlertOnce(true).setTimeoutAfter(END_MS);
  if(Build.VERSION.SDK_INT>=36&&livePref(ctx)){
   b.getExtras().putBoolean(PROMOTE,true);
   b.setShortCriticalText(status.startsWith("Call ended · ")?duration:status);
  }
  return b.build();
 }
 static final String PROMOTE="android.requestPromotedOngoing";
 static final String VIEW_MISSED="dev.ad.phone.VIEW_MISSED";
 static final String PICK_AUDIO="dev.ad.phone.PICK_AUDIO";
 record Controls(boolean muted,PendingIntent mic,PendingIntent audio,String device){}
 static final String CLEAR="dev.ad.phone.CLEAR_MISSED";
 static void preview(Context ctx){preview(ctx,previewSec(ctx)*1000L);}
 static void preview(Context ctx,long ms){
  var open=PendingIntent.getActivity(ctx,15,new Intent(ctx,Phone.class),PendingIntent.FLAG_IMMUTABLE);
  var b=new Notification.Builder(ctx,"ongoing").setSmallIcon(android.R.drawable.sym_action_call)
   .setCategory(Notification.CATEGORY_CALL).setContentTitle("AD Phone · Preview")
   .setContentText("Live Alert test · "+(ms/1000)+" sec").setOngoing(true).setContentIntent(open)
   .setUsesChronometer(true).setWhen(System.currentTimeMillis()).setTimeoutAfter(ms);
  if(livePref(ctx))b.getExtras().putBoolean(PROMOTE,true);
  ctx.getSystemService(NotificationManager.class).notify(15,b.build());
 }
 static void channels(NotificationManager nm){
  var ring=new NotificationChannel("incoming","Incoming calls",NotificationManager.IMPORTANCE_HIGH);
  ring.setSound(null,null);
  var active=new NotificationChannel("ongoing","Active calls",NotificationManager.IMPORTANCE_LOW);
  active.setSound(null,null);
  nm.createNotificationChannel(ring);
  nm.createNotificationChannel(active);
  nm.createNotificationChannel(new NotificationChannel("missed","Missed calls",NotificationManager.IMPORTANCE_DEFAULT));
 }
 static boolean enabled(NotificationManager nm){
  if(!nm.areNotificationsEnabled())return false;
  for(String key:new String[]{"incoming","missed"}){
   var channel=nm.getNotificationChannel(key);
   if(channel!=null&&channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
  }
  return true;
 }
 static Notification call(Context ctx,boolean ring,boolean full,String name,String label,PendingIntent open,
                          PendingIntent end,PendingIntent answer,long connectedAt,String channel,Controls controls){
  var person=new Person.Builder().setName(name.isBlank()?"Unknown caller":name).setImportant(true).build();
  var b=new Notification.Builder(ctx,channel)
    .setSmallIcon(android.R.drawable.sym_action_call).setCategory(Notification.CATEGORY_CALL)
    .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
    .setContentIntent(open).setContentText(label).setContentTitle(person.getName());
  if(Build.VERSION.SDK_INT>=36&&livePref(ctx)){
   b.getExtras().putBoolean(PROMOTE,true);
   if(ring||connectedAt<=0||label.equals("On hold"))
    b.setShortCriticalText(ring?person.getName().toString():label.equals("On hold")?"Held":"Dial");
  }
  if(!ring&&connectedAt>0&&!label.equals("On hold"))
   b.setWhen(connectedAt).setUsesChronometer(true).setShowWhen(true);
  if(ring){
   if(full)b.setFullScreenIntent(open,true).setStyle(Notification.CallStyle.forIncomingCall(person,end,answer));
   else b.addAction(android.R.drawable.sym_call_missed,"Decline",end)
     .addAction(android.R.drawable.sym_action_call,answer==open?"Call options":"Accept",answer);
  }else{
   b.setContentText(label+" · "+controls.device()+(controls.muted()?" · Muted":""));
   b.addAction(android.R.drawable.ic_btn_speak_now,controls.muted()?"Unmute":"Mute",controls.mic())
    .addAction(android.R.drawable.ic_lock_silent_mode_off,"Audio",controls.audio())
    .addAction(android.R.drawable.sym_call_missed,"End call",end);
  }
  var notification=b.build();
  if(ring&&channel.startsWith("ring-"))notification.flags|=Notification.FLAG_INSISTENT;
  return notification;
 }
 static Notification missed(Context ctx,int count,String number){
  Intent view=new Intent(ctx,Phone.class).setAction(VIEW_MISSED)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  var open=PendingIntent.getActivity(ctx,MISSED,view,PendingIntent.FLAG_IMMUTABLE);
  var clear=PendingIntent.getBroadcast(ctx,MISSED,new Intent(ctx,Actions.class).setAction(CLEAR),PendingIntent.FLAG_IMMUTABLE);
  return new Notification.Builder(ctx,"missed").setSmallIcon(android.R.drawable.sym_call_missed)
   .setCategory(Notification.CATEGORY_MISSED_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
   .setContentTitle(count==1?"Missed call":count+" missed calls")
   .setContentText(count==1&&number!=null&&!number.isBlank()?number:"View missed calls")
   .setNumber(count).setAutoCancel(true).setContentIntent(open).setDeleteIntent(clear).build();
 }
 static void clear(Context ctx){
  ctx.getSystemService(NotificationManager.class).cancel(MISSED);
  try{ctx.getSystemService(TelecomManager.class).cancelMissedCallsNotification();}
  catch(SecurityException ignored){}
 }
 @Override public void onReceive(Context ctx,Intent intent){
  if(!TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION.equals(intent.getAction()))return;
  int count=intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT,1);
  var nm=ctx.getSystemService(NotificationManager.class);
  if(count<=0||!alertsPref(ctx)){nm.cancel(MISSED);return;}
  channels(nm);
  try{nm.notify(MISSED,missed(ctx,count,intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER)));}
  catch(SecurityException ignored){}
 }
}
