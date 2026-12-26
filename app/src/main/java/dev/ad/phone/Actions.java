package dev.ad.phone;
import android.content.*;
public class Actions extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){
  if(CallRecorder.STOP.equals(i.getAction())){
   if(CallRecorder.active()&&CallRecorder.running.session==i.getLongExtra("session",-1))CallRecorder.stopCurrent();
   return;
  }
  if(CallAlerts.CLEAR.equals(i.getAction())){CallAlerts.clear(c);return;}
   Telecom t=Telecom.instance;
   if(t!=null && i.getLongExtra("id",-1)==t.id) t.act(i.getAction());
 }
}
class Core {
 static {System.loadLibrary("adphone");}
 static native String run(int op,String data);
 static String event(String data){return run(0,data);}
 static String safe(String s){return s==null?"":s.replaceAll("[\\p{Cntrl}|]"," ");}
}
