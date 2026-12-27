package dev.ad.phone;
import android.content.*;
import android.telecom.*;
import android.net.Uri;
import android.provider.ContactsContract.PhoneLookup;
import java.util.*;

final class CallFilter {
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("calling",0);}
 static String key(Context c,String number){
  String s=number.replaceAll("[ ()\\-.]","");
  if(!s.matches("\\+?[0-9]{3,20}"))return "";
  String in=CallerNames.key(s,CallerNames.india(c));
  return in.isEmpty()?s:in;
 }
 static Set<String> list(Context c,String type){return new TreeSet<>(prefs(c).getStringSet(type,Set.of()));}
 static void put(Context c,String type,String n,boolean add){
  if(type.equals("Prefixes")){
   var set=list(c,type);
   if(add)set.add(n);else set.remove(n);
   prefs(c).edit().putStringSet(type,set).apply();return;
  }
  var allow=list(c,"Allowlist");var block=list(c,"Blocklist");
  allow.remove(n);block.remove(n);
  if(add)(type.equals("Allowlist")?allow:block).add(n);
  prefs(c).edit().putStringSet("Allowlist",allow).putStringSet("Blocklist",block).apply();
 }
 static boolean reject(Context ctx,String n,boolean hidden,boolean unsaved){
  if(hidden)return prefs(ctx).getBoolean("private",false);
  if(n.isEmpty()||list(ctx,"Allowlist").contains(n))return false;
  for(String prefix:list(ctx,"Prefixes"))if(!prefix.isEmpty()&&n.startsWith(prefix))return true;
  return list(ctx,"Blocklist").contains(n)||(unsaved&&prefs(ctx).getBoolean("unsaved",false));
 }
 final Telecom t;
 final Set<Call> pending=Collections.newSetFromMap(new IdentityHashMap<>());
 CallFilter(Telecom service){t=service;}
 boolean checking(Call c){return pending.contains(c)&&Telecom.state(c)==Call.STATE_RINGING;}
 void screen(Call c){
  var d=c.getDetails();
  if(Telecom.state(c)!=Call.STATE_RINGING||d.getCallDirection()!=Call.Details.DIRECTION_INCOMING
    ||d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
    ||d.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE))return;
  boolean hidden=d.getHandlePresentation()==TelecomManager.PRESENTATION_RESTRICTED||
    d.getHandlePresentation()==TelecomManager.PRESENTATION_UNKNOWN;
  String raw=Telecom.number(c);
  String n=key(t,raw);
  if(!n.isEmpty())try{
   if(t.getSystemService(android.telephony.TelephonyManager.class).isEmergencyNumber(raw))return;
  }catch(RuntimeException ignored){return;}
  if(reject(t,n,hidden,false)){
   pending.add(c);finish(c,true);return;
  }
  if(hidden||!reject(t,n,false,true)||d.getContactDisplayName()!=null&&!d.getContactDisplayName().isBlank()
      ||t.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)!=0)return;
  pending.add(c);
  t.handler.postDelayed(()->finish(c,false),550);
  Directory.worker.execute(()->{
   boolean missing=false;
   Uri uri=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(raw));
   try(var result=t.getContentResolver().query(uri,new String[]{PhoneLookup._ID},null,null,null)){
    missing=result!=null&&!result.moveToFirst();
   }catch(RuntimeException ignored){}
   boolean unsaved=missing;
   t.handler.post(()->finish(c,unsaved&&raw.equals(Telecom.number(c))&&reject(t,n,false,true)));
  });
 }
 void finish(Call c,boolean block){
  if(!pending.remove(c)||!t.live.contains(c)||Telecom.instance!=t)return;
  if(block&&Telecom.state(c)==Call.STATE_RINGING){
   try{
    c.reject(false,null);
    String entry=System.currentTimeMillis()+" "+(c.getDetails().getHandlePresentation()==TelecomManager.PRESENTATION_ALLOWED?key(t,Telecom.number(c)):"");
    var events=list(t,"blocked_history");events.add(entry);
    while(events.size()>100)events.remove(events.iterator().next());
    prefs(t).edit().putStringSet("blocked_history",events).apply();
    pending.add(c);
    t.handler.postDelayed(()->{if(pending.remove(c)&&t.live.contains(c))t.refresh();},1500);
    return;
   }catch(RuntimeException ignored){}
  }
  t.refresh();
 }
}
