package dev.ad.phone;

import android.app.*;
import android.content.*;
import android.telecom.TelecomManager;
import android.os.Build;
import android.provider.CallLog.Calls;
import android.provider.ContactsContract.PhoneLookup;
import android.net.Uri;
import java.util.concurrent.Executors;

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
 static final java.util.concurrent.ExecutorService missedWorker=Executors.newSingleThreadExecutor();
 static int revision;
 static String visibleNumber(String raw){
  if(raw==null)return "";
  String n=raw.trim();
  if(n.startsWith("tel:"))n=Uri.parse(n).getSchemeSpecificPart();
  return n==null||n.matches("-[123]")||n.isBlank()?"":n;
 }
 static String contact(Context ctx,String number){
  if(number.isBlank())return "";
  var uri=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number));
  try(var c=ctx.getContentResolver().query(uri,new String[]{PhoneLookup.DISPLAY_NAME},null,null,null)){
   while(c!=null&&c.moveToNext()){
    String name=Core.safe(c.getString(0));
    if(!name.isBlank()&&!name.equals(number))return name;
   }
  }catch(RuntimeException ignored){}
  return "";
 }
 static String identity(String number,String name,int presentation){
  if(presentation!=TelecomManager.PRESENTATION_ALLOWED)
   return presentation==TelecomManager.PRESENTATION_RESTRICTED?"Private number":"Unknown caller";
  if(name.isBlank()||name.equals(number))return number.isBlank()?"Unknown caller":number;
  return number.isBlank()?name:name+" · "+number;
 }
 record Miss(long date,long id,String number,int presentation,String cached){}
 static boolean pending(boolean fresh,boolean read,long date,long cleared,boolean addressed){
  return fresh&&!read&&date>cleared&&!addressed;
 }
 static boolean same(String a,String b){
  return !a.isBlank()&&!b.isBlank()&&android.telephony.PhoneNumberUtils.compare(a,b);
 }
 // Only inspect the latest miss. Filtering out read rows in SQL can revive an older one.
 static Miss latest(Context ctx,long cleared){
  var uri=Calls.CONTENT_URI.buildUpon().appendQueryParameter("limit","1").build();
  try(var c=ctx.getContentResolver().query(uri,new String[]{Calls.DATE,Calls._ID,Calls.NUMBER,
    Calls.NUMBER_PRESENTATION,Calls.CACHED_NAME,Calls.NEW,Calls.IS_READ},
    Calls.TYPE+"=?",new String[]{""+Calls.MISSED_TYPE},Calls.DATE+" DESC, "+Calls._ID+" DESC")){
   if(c==null||!c.moveToFirst())return null;
   int presentation=c.getInt(3);
   String number=presentation==TelecomManager.PRESENTATION_ALLOWED?visibleNumber(c.getString(2)):"";
   long date=c.getLong(0);
   if(!pending(c.getInt(5)==1,c.getInt(6)!=0,date,cleared,false))return null;
   if(!number.isBlank())try(var later=ctx.getContentResolver().query(Calls.CONTENT_URI,new String[]{Calls.NUMBER},
     "date>? AND presentation=? AND type IN (?,?)",new String[]{""+date,""+TelecomManager.PRESENTATION_ALLOWED,
     ""+Calls.INCOMING_TYPE,""+Calls.OUTGOING_TYPE},null)){
    while(later!=null&&later.moveToNext())if(same(number,visibleNumber(later.getString(0))))return null;
   }
   return new Miss(date,c.getLong(1),number,presentation,number.isBlank()?"":Core.safe(c.getString(4)));
  }
 }
 static String label(Context ctx,Miss m){
  String name=contact(ctx,m.number);
  return identity(m.number,name.isBlank()?m.cached:name,m.presentation);
 }
 static void addressed(Context ctx,String number){
  if(same(number,prefs(ctx).getString("missNumber","")))clear(ctx);
 }
 static void reconcile(Context ctx){
  int version=revision;
  var app=ctx.getApplicationContext();
  missedWorker.execute(()->{
   try{
    var nm=app.getSystemService(NotificationManager.class);
    for(var posted:nm.getActiveNotifications()){
     if(posted.getId()!=MISSED)continue;
     // Give Android time to insert a call just reported by Telecom.
     if(System.currentTimeMillis()-posted.getPostTime()<4000)return;
     Miss m=latest(app,prefs(app).getLong("clearedMiss",0));
     String text=m==null?"":label(app,m);
     app.getMainExecutor().execute(()->{
      if(version!=revision)return;
      if(m==null||!alertsPref(app)){nm.cancel(MISSED);return;}
      if(posted.getNotification().number!=1||!text.equals(posted.getNotification().extras.getString(Notification.EXTRA_TITLE)))
       showLatest(app,m,text);
     });
     return;
    }
   }catch(RuntimeException ignored){}
  });
 }
 static void showLatest(Context ctx,Miss m,String label){
  var store=prefs(ctx);
  if(!alertsPref(ctx)||m.date<=store.getLong("clearedMiss",0)||m.date<store.getLong("missDate",0))return;
  boolean newer=m.date>store.getLong("missDate",0);
  store.edit().putLong("missDate",m.date).putString("missNumber",m.number).apply();
  try{
   var nm=ctx.getSystemService(NotificationManager.class);
   if(newer)nm.cancel(MISSED);
   nm.notify(MISSED,missed(ctx,1,label));
  }catch(RuntimeException ignored){}
 }
 static void missedNow(Context ctx,android.telecom.Call c,String name){
  var d=c.getDetails();
  if(d.getCallDirection()!=android.telecom.Call.Details.DIRECTION_INCOMING||d.getDisconnectCause()==null||
    d.getDisconnectCause().getCode()!=android.telecom.DisconnectCause.MISSED||!alertsPref(ctx))return;
  String n=visibleNumber(Telecom.number(c));
  long date=d.getCreationTimeMillis();
  Miss m=new Miss(date>0?date:System.currentTimeMillis(),0,n,d.getHandlePresentation(),n.isBlank()?"":name);
  int version=++revision;
  var app=ctx.getApplicationContext();
  showLatest(app,m,identity(n,m.cached,m.presentation));
  missedWorker.execute(()->{
   String resolved=label(app,m);
   app.getMainExecutor().execute(()->{if(version==revision)showLatest(app,m,resolved);});
  });
 }
 static Notification missed(Context ctx,int count,String number){
  Intent view=new Intent(ctx,Phone.class).setAction(VIEW_MISSED)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  var open=PendingIntent.getActivity(ctx,MISSED,view,PendingIntent.FLAG_IMMUTABLE);
  var clear=PendingIntent.getBroadcast(ctx,MISSED,new Intent(ctx,Actions.class).setAction(CLEAR),PendingIntent.FLAG_IMMUTABLE);
  String callers=number==null||number.isBlank()?"Unknown caller":number;
  String title=count==1?"Missed call":count+" missed calls";
  return new Notification.Builder(ctx,"missed").setSmallIcon(android.R.drawable.sym_call_missed)
   .setCategory(Notification.CATEGORY_MISSED_CALL).setVisibility(Notification.VISIBILITY_PRIVATE)
   .setContentTitle(callers.split("\n",2)[0]).setContentText(title)
   .setStyle(new Notification.BigTextStyle().setBigContentTitle(title).bigText(callers))
   .setOnlyAlertOnce(true).setNumber(count).setAutoCancel(true).setContentIntent(open).setDeleteIntent(clear).build();
 }
 static void clear(Context ctx){
  revision++;
  prefs(ctx).edit().putLong("clearedMiss",System.currentTimeMillis()).remove("missNumber").apply();
  ctx.getSystemService(NotificationManager.class).cancel(MISSED);
  try{ctx.getSystemService(TelecomManager.class).cancelMissedCallsNotification();}
  catch(SecurityException ignored){}
 }
 @Override public void onReceive(Context ctx,Intent intent){
  if(!TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION.equals(intent.getAction()))return;
  int count=intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT,1);
  int version=++revision;
  var nm=ctx.getSystemService(NotificationManager.class);
  if(count<=0||!alertsPref(ctx)){
   long through=Math.max(prefs(ctx).getLong("missDate",0),prefs(ctx).getLong("clearedMiss",0));
   prefs(ctx).edit().putLong("clearedMiss",through).remove("missNumber").apply();
   nm.cancel(MISSED);return;
  }
  channels(nm);
  String raw=intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER);
  var app=ctx.getApplicationContext();
  var pending=goAsync();
  var main=new android.os.Handler(android.os.Looper.getMainLooper());
  var done=new java.util.concurrent.atomic.AtomicBoolean();
  Runnable finish=()->{if(done.compareAndSet(false,true))pending.finish();};
  main.postDelayed(finish,4000);
  missedWorker.execute(()->{
   try{
    Miss m=latest(app,prefs(app).getLong("clearedMiss",0));
    if(m!=null){
     String text=label(app,m);
     main.post(()->{if(!done.get()&&version==revision)showLatest(app,m,text);});
    }
   }catch(RuntimeException e){
    String n=visibleNumber(raw);
    if(count==1&&!n.isEmpty()){
     Miss fallback=new Miss(System.currentTimeMillis(),0,n,TelecomManager.PRESENTATION_ALLOWED,"");
     String text=label(app,fallback);
     main.post(()->{if(!done.get()&&version==revision)showLatest(app,fallback,text);});
    }
   }finally{main.post(finish);}
  });
 }
}
