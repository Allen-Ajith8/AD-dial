package dev.ad.phone;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class RingSettings {
 static final String DEFAULT="default";
 static final int PICK=81, FILE=82;
 final Phone p;
 String target;
 RingSettings(Phone phone,Bundle saved){
  p=phone;
  if(saved!=null)target=saved.getString("ringTarget");
 }
 static SharedPreferences prefs(Context ctx){return ctx.getSharedPreferences("ringtones",0);}
 static String numberKey(Context ctx,String number){
  if(number==null||number.isBlank())return DEFAULT;
  String normalized=android.telephony.PhoneNumberUtils.stripSeparators(number);
  if(normalized.isEmpty())return DEFAULT;
  try{
   var tm=ctx.getSystemService(android.telephony.TelephonyManager.class);
   String country=tm.getNetworkCountryIso();
   if(country.isEmpty())country=tm.getSimCountryIso();
   if(!country.isEmpty()){
    String full=android.telephony.PhoneNumberUtils.formatNumberToE164(normalized,country.toUpperCase(Locale.ROOT));
    if(full!=null)normalized=full;
   }
  }catch(RuntimeException ignored){}
  return "number:"+normalized;
 }
 static Uri resolve(Context ctx,String key){
  var store=prefs(ctx);
  String fallback=store.getString(DEFAULT,Settings.System.DEFAULT_RINGTONE_URI.toString());
  return Uri.parse(store.getString(key,fallback));
 }
 static String title(Context ctx,String key){
  return prefs(ctx).getString("name:"+key,DEFAULT.equals(key)?"System default":"Default");
 }
 void choose(String key){
  String caption=DEFAULT.equals(key)?"Default Ringtone":"Ringtone";
  var options=new ArrayList<ActionSheet.Option>();
  options.add(ActionSheet.Option.of("Choose Ringtone",()->pick(key,false)));
  options.add(ActionSheet.Option.of("Choose Audio File",()->pick(key,true)));
  options.add(ActionSheet.Option.of(DEFAULT.equals(key)?"Use System Default":"Use Dialer Default",
   !prefs(p).contains(key),()->save(key,null)));
  p.showSheet(new ActionSheet(p,caption+"\n"+title(p,key),null,options));
 }
 void pick(String key,boolean file){
  target=key;
  Intent i=file?new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
    .setType("audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
   :new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_RINGTONE)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,false)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,false)
    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,resolve(p,key));
  try{p.startActivityForResult(i,file?FILE:PICK);}
  catch(ActivityNotFoundException e){
   if(!file)pick(key,true);else p.message("No audio picker is available.");
  }
 }
 void result(int req,int result,Intent data){
  String key=target;target=null;
  if(key==null||result!=Activity.RESULT_OK||data==null)return;
  Uri uri=req==FILE?data.getData():data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI,Uri.class);
  if(uri==null)return;
  if(RingtoneManager.isDefault(uri)){save(key,null);return;}
  if(!"content".equals(uri.getScheme())){p.message("Choose this ringtone from Audio File instead.");return;}
  if(req==FILE)try{p.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
  catch(SecurityException e){p.message("Choose a file stored on this phone.");return;}
  save(key,uri);
 }
 void save(String key,Uri uri){
  var edit=prefs(p).edit();
  if(uri==null)edit.remove(key).remove("name:"+key);
  else{
   String title="Custom ringtone";
   try{
    Ringtone tone=RingtoneManager.getRingtone(p,uri);
    if(tone==null){p.message("Couldn’t open this audio file.");return;}
    title=tone.getTitle(p);
   }catch(RuntimeException e){p.message("Couldn’t open this ringtone.");return;}
   edit.putString(key,uri.toString()).putString("name:"+key,title);
  }
  edit.apply();
  if(p.details!=null)p.details.refreshRingtones();
  if(p.settingsPage!=null&&p.settingsPage.isShowing())p.settingsPage.rebuild();
  p.message("Ringtone · "+title(p,key));
 }
 // Android channels have immutable sound settings. Reuse one channel per distinct sound.
 static String channel(Context ctx,Uri uri){
  String id="ring-"+UUID.nameUUIDFromBytes(uri.toString().getBytes(StandardCharsets.UTF_8));
  var manager=ctx.getSystemService(NotificationManager.class);
  if(manager.getNotificationChannel(id)==null){
   var channel=new NotificationChannel(id,"Incoming calls · Ringtone",NotificationManager.IMPORTANCE_HIGH);
   channel.setSound(uri,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
     .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
   channel.enableVibration(true);
   manager.createNotificationChannel(channel);
  }
  return id;
 }
}
