package dev.ad.phone;

import android.content.Context;
import android.content.SharedPreferences;
import android.telephony.TelephonyManager;
import java.util.Map;
import java.util.regex.Pattern;

// Only cache names presented by the network on incoming calls. Never learn
// from the contacts provider or from call log display names.
final class CallerNames {
 static final long TTL=30L*24*60*60*1000;
 static final Pattern FORMAT=Pattern.compile("[ ()\\-.]");
 static final Pattern NATIONAL=Pattern.compile("0?[1-9][0-9]{9}");
 static final Pattern INTERNATIONAL=Pattern.compile("(?:\\+|00)91[1-9][0-9]{9}");
 static boolean india(Context ctx){
  try{
   var tm=ctx.getSystemService(TelephonyManager.class);
   String country=tm.getNetworkCountryIso();
   return "in".equalsIgnoreCase(country.isEmpty()?tm.getSimCountryIso():country);
  }catch(RuntimeException ignored){return false;}
 }
 static String key(String number,boolean domestic){
  if(number==null)return "";
  String digits=FORMAT.matcher(number).replaceAll("");
  if(!INTERNATIONAL.matcher(digits).matches()&&!(domestic&&NATIONAL.matcher(digits).matches()))return "";
  return "+91"+digits.substring(digits.length()-10);
 }
 static SharedPreferences prefs(Context ctx){return ctx.getSharedPreferences("network-names",0);}
 static String clean(String raw){
  String s=Core.safe(raw).replaceAll("[\\u202a-\\u202e\\u2066-\\u2069]","").trim();
  if(s.isEmpty()||s.length()>80||!s.codePoints().anyMatch(Character::isLetter)
     ||s.matches("(?i)unknown( caller)?|private( number)?|unavailable|restricted|anonymous|null"))return "";
  return s;
 }
 static String read(String entry,long now){
  if(entry==null)return "";
  int sep=entry.indexOf('\n');
  if(sep<1)return "";
  try{
   long time=Long.parseLong(entry.substring(0,sep));
   return time>now||time<=now-TTL?"":entry.substring(sep+1);
  }catch(NumberFormatException ignored){return "";}
 }
 static String cached(SharedPreferences store,String key,long now){
  return key.isEmpty()?"":read(store.getString(key,null),now);
 }
 static void remember(SharedPreferences store,String key,String name,long now){
  if(key.isEmpty()||name.isEmpty())return;
  store.edit().putString(key,now+"\n"+name).apply();
 }
 static void prune(SharedPreferences store,long now){
  var edit=store.edit();
  for(Map.Entry<String,?> e:store.getAll().entrySet()){
   if(read((String)e.getValue(),now).isEmpty())edit.remove(e.getKey());
  }
  edit.apply();
 }
 static String recent(String saved,String logName,String number,String cached){
  if(saved!=null&&!saved.isBlank())return saved;
  if(!logName.isBlank()&&!logName.equals(number))return logName;
  return cached.isBlank()?number:cached;
 }
}
