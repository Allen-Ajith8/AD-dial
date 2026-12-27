package dev.ad.phone;

import android.telecom.*;
import android.telephony.TelephonyManager;

public final class Screening extends CallScreeningService {
 @Override public void onScreenCall(Call.Details d){
  if(d.getCallDirection()!=Call.Details.DIRECTION_INCOMING)return;
  boolean reject=false;
  String key="";
  try{
   if(CallFilter.prefs(this).getBoolean("screening",false)
      &&d.getHandlePresentation()==TelecomManager.PRESENTATION_ALLOWED
      &&d.getHandle()!=null&&"tel".equals(d.getHandle().getScheme())
      &&!d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)
      &&!d.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE)){
    String raw=d.getHandle().getSchemeSpecificPart();
    key=CallFilter.key(this,raw);
    reject=!key.isEmpty()&&CallFilter.reject(this,key,false,false)&&!getSystemService(TelephonyManager.class).isEmergencyNumber(raw);
   }
  }catch(RuntimeException ignored){reject=false;}
  var response=new CallResponse.Builder().setDisallowCall(reject).setRejectCall(reject).build();
  respondToCall(d,response);
  if(reject)CallFilter.log(this,key);
 }
}
