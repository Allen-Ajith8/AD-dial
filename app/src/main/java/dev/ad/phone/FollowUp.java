package dev.ad.phone;
import android.app.KeyguardManager;
import android.content.Intent;
import android.net.Uri;
import java.util.*;

final class FollowUp {
 static boolean ready(Phone p){
  return Phone.visible==p&&!p.isFinishing()&&!p.isDestroyed()&&!p.showingEnd&&
    !p.getSystemService(KeyguardManager.class).isKeyguardLocked()&&
    (Telecom.instance==null||Telecom.instance.live.isEmpty());
 }
 static void show(Phone p,String number,boolean busy){
  if(!ready(p)||p.sheet!=null||p.details!=null||p.settingsPage!=null||p.editing!=null||
     !number.matches("[+]?[0-9]{7,15}")||p.emergency(number))return;
  var actions=new ArrayList<ActionSheet.Option>();
  actions.add(ActionSheet.Option.of("Call back",()->{if(ready(p))p.dispatch("call:"+number);}));
  if(busy)actions.add(ActionSheet.Option.of("Retry once in 10 seconds",()->countdown(p,number)));
  actions.add(ActionSheet.Option.of("Message",()->{
   if(ready(p))try{p.startActivity(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null)));}
   catch(RuntimeException e){p.message("Messaging unavailable");}
  }));
  actions.add(ActionSheet.Option.of("Call Notes",()->{if(ready(p))NumberTools.notes(p,CallFilter.key(p,number));}));
  p.showSheet(new ActionSheet(p,number,null,actions));
 }
 static void countdown(Phone p,String number){
  if(!ready(p))return;
  var text=p.ui.label("",18,p.ui.white);
  text.setMinHeight(p.ui.dp(60));
  var sheet=new ActionSheet(p,number,text,List.of());
  p.showSheet(sheet);
  text.post(new Runnable(){
   int left=10;
   public void run(){
    if(p.sheet!=sheet||sheet.closing||!sheet.isShowing())return;
    if(!ready(p)||p.emergency(number)){sheet.dismiss();return;}
    if(left==0){sheet.dismiss();p.dispatch("call:"+number);return;}
    text.setText("Retrying in "+left--+" s");text.postDelayed(this,1000);
   }
  });
 }
}
