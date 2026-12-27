package dev.ad.phone;

import android.content.Context;
import android.telecom.*;
import android.widget.EditText;
import java.net.URI;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

final class CallerDirectory {
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 static String endpoint(Context c){return CallFilter.prefs(c).getString("directory","");}
 static boolean valid(String url){
  try{
   var uri=URI.create(url);
   return "https".equals(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null&&uri.getQuery()==null&&uri.getFragment()==null;
  }catch(Exception e){return false;}
 }
 static void setup(SettingsPage page){
  Phone p=page.p;
  var input=new EditText(p);input.setSingleLine();input.setTextColor(p.ui.white);input.setHintTextColor(p.ui.grey);
  input.setHint("HTTPS provider URL");input.setText(endpoint(p));
  p.showSheet(new ActionSheet(p,"Custom caller directory · Requires a compatible server you trust. No directory is included.",input,List.of(
   ActionSheet.Option.of("Review sharing",()->{
    String url=input.getText().toString().trim();
    if(!valid(url)){p.message("Use an HTTPS URL without credentials, query or fragment");return;}
    p.showSheet(new ActionSheet(p,"Send unsaved Indian caller numbers automatically to "+url+" while ringing? The provider sees each number and your IP address. Results are unverified.",null,List.of(
     ActionSheet.Option.of("Enable sharing",()->{CallFilter.prefs(p).edit().putString("directory",url).apply();page.rebuild();}))));
   }),
   ActionSheet.Option.of("Turn off and forget URL",()->{CallFilter.prefs(p).edit().remove("directory").apply();page.rebuild();}))));
 }
 static String parse(String body)throws Exception{
  var result=new JSONObject(body);
  String name=CallerNames.clean(result.optString("name",""));
  if(result.optBoolean("spam",false))return "Possible spam"+(name.isBlank()?"":" · "+name);
  return name.isBlank()?"":"Directory · "+name;
 }
 static boolean eligible(Telecom t,Call c,String number,String url){
  var d=c.getDetails();
  return Telecom.instance==t&&t.primary==c&&Telecom.state(c)==Call.STATE_RINGING&&url.equals(endpoint(t))
   &&number.equals(Telecom.number(c))&&d.getCallDirection()==Call.Details.DIRECTION_INCOMING
   &&d.getCallerDisplayNamePresentation()!=TelecomManager.PRESENTATION_RESTRICTED
   &&(d.getContactDisplayName()==null||d.getContactDisplayName().isBlank())
   &&!d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
   &&!d.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE)
   &&t.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0;
 }
 static void lookup(Telecom t,Call c,String number){
  String url=endpoint(t);
  if(!valid(url)||!eligible(t,c,number,url))return;
  String key=CallerNames.key(number,CallerNames.india(t));
  if(key.isEmpty())return;
  long start=android.os.SystemClock.elapsedRealtime();
  worker.execute(()->{
   HttpsURLConnection connection=null;
   try{
    if(!url.equals(endpoint(t))||android.os.SystemClock.elapsedRealtime()-start>1000||
       t.getSystemService(android.telephony.TelephonyManager.class).isEmergencyNumber(number))return;
    connection=(HttpsURLConnection)URI.create(url).toURL().openConnection();
    connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);
    connection.setConnectTimeout(1200);connection.setReadTimeout(1500);
    connection.setDoOutput(true);connection.setRequestMethod("POST");
    connection.setRequestProperty("Content-Type","application/json");
    try(var out=connection.getOutputStream()){out.write(new JSONObject().put("number",key).toString().getBytes(StandardCharsets.UTF_8));}
    if(connection.getResponseCode()!=200)return;
    try(var in=connection.getInputStream()){
     byte[] bytes=in.readNBytes(4097);
     if(bytes.length>4096)return;
     String result=parse(new String(bytes,StandardCharsets.UTF_8));
     if(!result.isEmpty())t.handler.post(()->{
      if(eligible(t,c,number,url)){t.directoryNames.put(c,result);t.refresh();}
     });
    }
   }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
  });
 }
}
