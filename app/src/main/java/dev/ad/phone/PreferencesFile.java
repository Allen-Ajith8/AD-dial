package dev.ad.phone;
import android.content.*;
import android.net.Uri;
import java.util.*;
import org.json.*;

final class PreferencesFile {
 static final int WRITE=151,READ=152;
 static final List<String> flags=List.of("vibrate","minute","followUp","speaker","edge");
 static void pick(Phone p,boolean write){
  Intent i=new Intent(write?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
  if(write)i.putExtra(Intent.EXTRA_TITLE,"AD Phone settings.json");
  try{p.startActivityForResult(i,write?WRITE:READ);}
  catch(RuntimeException e){p.message("File picker unavailable");}
 }
 static JSONObject export(Context c)throws JSONException{
  var prefs=CallFilter.prefs(c);
  var json=new JSONObject().put("adPhone",1).put("theme",prefs.getString("theme","System"))
   .put("edgeColor",prefs.getInt("edgeColor",0));
  for(String flag:flags)json.put(flag,prefs.getBoolean(flag,false));
  return json;
 }
 static SharedPreferences.Editor validate(Context c,JSONObject json)throws JSONException{
  String theme=json.getString("theme");int color=json.getInt("edgeColor");
  if(json.getInt("adPhone")!=1||!List.of("System","Light","Dark").contains(theme)
    ||color<0||color>=EdgeLight.names.length)throw new JSONException("Invalid file");
  var edit=CallFilter.prefs(c).edit().putString("theme",theme).putInt("edgeColor",color);
  for(String flag:flags)edit.putBoolean(flag,json.getBoolean(flag));
  return edit;
 }
 static void result(Phone p,Uri uri,boolean write){
  if(uri==null||!"content".equals(uri.getScheme()))return;
  Posters.worker.execute(()->{
   try{
    if(write){
     try(var stream=p.getContentResolver().openOutputStream(uri,"wt")){
      stream.write(export(p).toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
     }
     p.runOnUiThread(()->p.message("Settings exported"));return;
    }
    byte[] data;
    try(var stream=p.getContentResolver().openInputStream(uri)){data=stream.readNBytes(8193);}
    if(data.length>8192)throw new JSONException("Too large");
    var edit=validate(p,new JSONObject(new String(data,java.nio.charset.StandardCharsets.UTF_8)));
    p.runOnUiThread(()->{
     if(!p.isDestroyed()&&!p.ui.active)p.showSheet(new ActionSheet(p,"Replace theme, edge lighting, vibrations, post-call shortcuts and speaker preference?",null,List.of(
       ActionSheet.Option.of("Restore",()->{edit.apply();p.recreate();}))));
    });
   }catch(Exception e){p.runOnUiThread(()->p.message(write?"Export failed":"Couldn’t read this settings file"));}
  });
 }
}
