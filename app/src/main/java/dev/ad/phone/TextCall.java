package dev.ad.phone;
import android.telecom.Call;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

final class TextCall {
 static final ExecutorService writer=Executors.newSingleThreadExecutor();
 static boolean current(Phone p,Call c){
  return p!=null&&Phone.visible==p&&Telecom.instance!=null&&Telecom.instance.primary==c
    &&Telecom.state(c)==Call.STATE_ACTIVE&&!p.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
 }
 static void request(Phone p,Call c,int id){
  if(!current(p,c)||p.sheet!=null){
   try{c.respondToRttRequest(id,false);}catch(RuntimeException ignored){}
   return;
  }
  var sheet=new ActionSheet(p,"The caller requests real-time text",null,List.of(
   ActionSheet.Option.of("Accept",()->c.respondToRttRequest(id,current(p,c))),
   ActionSheet.Option.of("Decline",()->c.respondToRttRequest(id,false))));
  p.showSheet(sheet);
  sheet.onAbandon=()->c.respondToRttRequest(id,false);
 }
 static void show(Phone p,Call c){
  if(!current(p,c)){p.message("Unlock during an active call to use text");return;}
  var rtt=c.getRttCall();
  if(rtt==null){
   try{c.sendRttRequest();p.message("Requested real-time text");}
   catch(RuntimeException e){p.message("Text unavailable");}
   return;
  }
  var body=new LinearLayout(p);body.setOrientation(1);
  var history=p.ui.label("",16,p.ui.white);history.setSingleLine(false);
  history.setGravity(android.view.Gravity.START);history.setMinLines(3);
  history.setMaxLines(Integer.MAX_VALUE);history.setGravity(android.view.Gravity.BOTTOM|android.view.Gravity.START);
  var input=new EditText(p);input.setHint("Type to transmit immediately");input.setHintTextColor(p.ui.grey);
  input.setTextColor(p.ui.white);input.setMaxLines(4);
  int pad=p.ui.dp(14);body.setPadding(pad,pad,pad,pad);body.addView(history,-1,p.ui.dp(136));body.addView(input,-1,-2);
  var sheet=new ActionSheet(p,"Real-time text · Incoming",body,List.of(
   ActionSheet.Option.destructive("Stop text",()->{if(current(p,c))c.stopRtt();})));
  p.showSheet(sheet);
  var buffer=new StringBuilder();
  history.post(new Runnable(){
   public void run(){
    if(!sheet.isShowing())return;
    if(!current(p,c)||c.getRttCall()!=rtt){sheet.dismiss();return;}
    try{
     String chunk=rtt.readImmediately();
     if(chunk!=null){
      for(char ch:chunk.toCharArray()){
       if(ch!='\b')buffer.append(ch);
       else if(buffer.length()>0)buffer.setLength(buffer.length()-1);
      }
      if(buffer.length()>800)buffer.delete(0,buffer.length()-800);
      history.setText(buffer.toString());history.post(()->{
       var layout=history.getLayout();if(layout!=null)history.scrollTo(0,Math.max(0,layout.getHeight()-history.getHeight()));
      });
     }
     history.postDelayed(this,200);
    }catch(Exception e){sheet.dismiss();p.message("Text stream ended");}
   }
  });
  input.addTextChangedListener(new android.text.TextWatcher(){
   String sent="";
   public void beforeTextChanged(CharSequence s,int i,int count,int after){}
   public void onTextChanged(CharSequence s,int i,int before,int count){}
   public void afterTextChanged(android.text.Editable ed){
    if(!current(p,c)||!sheet.isShowing())return;
    String next=ed.toString();int n=0;
    while(n<Math.min(next.length(),sent.length())&&sent.charAt(n)==next.charAt(n))n++;
    String delta="\b".repeat(sent.length()-n)+next.substring(n);sent=next;
    writer.execute(()->{
     try{if(c.getRttCall()==rtt)rtt.write(delta);}
     catch(Exception e){p.runOnUiThread(()->{sheet.dismiss();p.message("Text could not be sent");});}
    });
   }
  });
 }
}
