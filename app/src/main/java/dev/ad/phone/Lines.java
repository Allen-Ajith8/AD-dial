package dev.ad.phone;
import android.content.Context;
import android.os.Bundle;
import android.telecom.*;
import java.util.*;

final class Lines {
 static String id(PhoneAccountHandle h){return h.getComponentName().flattenToString()+"/"+h.getId();}
 static String label(Context c,PhoneAccountHandle h,int index){
  String title="SIM "+(index+1);
  try{
   var a=c.getSystemService(TelecomManager.class).getPhoneAccount(h);
   if(a!=null&&a.getLabel()!=null&&!a.getLabel().toString().isBlank())title+=" · "+a.getLabel();
  }catch(RuntimeException ignored){}
  return title;
 }
 static List<PhoneAccountHandle> available(Context c){
  try{
   var tm=c.getSystemService(TelecomManager.class);
   return tm.getCallCapablePhoneAccounts().stream().filter(h->{
    var a=tm.getPhoneAccount(h);
    return a!=null&&a.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)&&a.supportsUriScheme("tel");
   }).toList();
  }catch(RuntimeException ignored){return List.of();}
 }
 static Bundle options(Context c,String number){
  Bundle b=new Bundle();
  String key=CallFilter.key(c,number);
  if(key.isEmpty())return b;
  String saved=NumberTools.store(c).getString("line:"+key,"");
  if(!saved.isEmpty())for(var h:available(c))if(id(h).equals(saved)){
   b.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE,h);break;
  }
  return b;
 }
 static void choose(Phone p,String key){
  if(!p.granted(android.Manifest.permission.READ_PHONE_STATE)){
   p.requestPermissions(new String[]{android.Manifest.permission.READ_PHONE_STATE},87);
   p.message("Allow phone access and tap Preferred Line again");return;
  }
  var accounts=available(p);
  var prefs=NumberTools.store(p);
  String slot="line:"+key;
  String saved=prefs.getString(slot,"");
  var choices=new ArrayList<ActionSheet.Option>();
  choices.add(ActionSheet.Option.of("System default",accounts.stream().noneMatch(h->id(h).equals(saved)),()->prefs.edit().remove(slot).apply()));
  for(var h:accounts)choices.add(ActionSheet.Option.of(label(p,h,accounts.indexOf(h)),saved.equals(id(h)),()->prefs.edit().putString(slot,id(h)).apply()));
  p.showSheet(new ActionSheet(p,"Preferred Line · "+key,null,choices));
 }
}
