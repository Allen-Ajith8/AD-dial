package dev.ad.phone;
import android.app.*;
import android.content.*;
import android.os.OutcomeReceiver;
import android.os.PowerManager;
import android.telecom.*;
import java.util.*;
import java.util.stream.Collectors;

public class Telecom extends InCallService {
 static Telecom instance;
 Call primary;
 long id;
 CallEndpoint activeEndpoint;
 List<CallEndpoint> endpoints=List.of();
 PowerManager.WakeLock proximityLock;
 final List<Call> live=new ArrayList<>();
 final Call.Callback cb=new Call.Callback(){
  public void onStateChanged(Call c,int s){refresh();}
  public void onDetailsChanged(Call c,Call.Details d){refresh();}
  public void onConferenceableCallsChanged(Call c,List<Call> l){refresh();}
  public void onChildrenChanged(Call c,List<Call> l){refresh();}
 };
 public void onCallAdded(Call c){
  instance=this;
  live.add(c);
  c.registerCallback(cb);
  refresh();
  if(primary==c && state(c)!=Call.STATE_RINGING && Phone.visible==null){
   try{startActivity(open());}catch(RuntimeException ignored){}
  }
 }
 public void onCallRemoved(Call c){
  live.remove(c);
  c.unregisterCallback(cb);
  refresh();
 }
 public void onCallAudioStateChanged(CallAudioState a){if(primary!=null)refresh();}
 public void onCallEndpointChanged(CallEndpoint callEndpoint){activeEndpoint=callEndpoint;refresh();}
 public void onAvailableCallEndpointsChanged(List<CallEndpoint> availableEndpoints){
  List<CallEndpoint> next=availableEndpoints==null?List.of():new ArrayList<>(availableEndpoints);
  if(!endpoints.equals(next)&&Phone.visible!=null)Phone.visible.closeAudioPicker();
  endpoints=next;
  refresh();
 }
 boolean isSpeaker(){
  if(activeEndpoint!=null)return activeEndpoint.getEndpointType()==CallEndpoint.TYPE_SPEAKER;
  var a=getCallAudioState();
  return a!=null&&a.getRoute()==CallAudioState.ROUTE_SPEAKER;
 }
 static OutcomeReceiver<Void,CallEndpointException> endpointResult(Runnable failed){
  return new OutcomeReceiver<Void,CallEndpointException>(){
   public void onResult(Void r){}
   public void onError(CallEndpointException e){failed.run();}
  };
 }
 void selectEndpoint(CallEndpoint ep,Runnable failed){
  if(primary==null||!endpoints.contains(ep)){failed.run();return;}
  try{requestCallEndpointChange(ep,getMainExecutor(),endpointResult(failed));}
  catch(RuntimeException e){failed.run();}
 }
 void updateProximity(){
  boolean onEarpiece=activeEndpoint!=null
    ? activeEndpoint.getEndpointType()==CallEndpoint.TYPE_EARPIECE
    : (getCallAudioState()==null||getCallAudioState().getRoute()==CallAudioState.ROUTE_EARPIECE);
  boolean shouldHold=primary!=null&&state(primary)!=Call.STATE_RINGING&&state(primary)!=Call.STATE_DISCONNECTED&&onEarpiece;
  try{
   if(shouldHold){
    if(proximityLock==null){
     PowerManager pm=getSystemService(PowerManager.class);
     if(pm!=null&&pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)){
      proximityLock=pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,"dev.ad.phone:proximity");
     }
    }
    if(proximityLock!=null&&!proximityLock.isHeld())proximityLock.acquire();
   }else if(proximityLock!=null&&proximityLock.isHeld()){
    proximityLock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY);
   }
  }catch(RuntimeException ignored){}
 }
 public void onDestroy(){
  if(proximityLock!=null&&proximityLock.isHeld()){
   try{proximityLock.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY);}catch(RuntimeException ignored){}
  }
  if(instance==this){instance=null;live.clear();refresh();}
  super.onDestroy();
 }
 static int state(Call c){return c.getDetails().getState();}
 Intent open(){return new Intent(this,Phone.class).setAction("dev.ad.phone.SHOW").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);}
 static String number(Call call){
  if(call==null)return "";
  var d=call.getDetails();
  if(d.getHandlePresentation()!=TelecomManager.PRESENTATION_ALLOWED||d.getHandle()==null||!"tel".equals(d.getHandle().getScheme()))return "";
  return d.getHandle().getSchemeSpecificPart();
 }
 String name(){return nameOf(primary);}
 String nameOf(Call c){
  if(c==null)return "Unknown caller";
  var d=c.getDetails();
  if(d.hasProperty(Call.Details.PROPERTY_CONFERENCE))return "Conference";
  if(d.getHandlePresentation()!=TelecomManager.PRESENTATION_ALLOWED)return "Private number";
  if(d.getContactDisplayName()!=null)return d.getContactDisplayName().toString();
  return d.getHandle()==null?"Unknown caller":d.getHandle().getSchemeSpecificPart();
 }
 String label(){
  return switch(state(primary)){
   case Call.STATE_RINGING -> "Incoming call";
   case Call.STATE_HOLDING -> "On hold";
   case Call.STATE_ACTIVE -> "Connected";
   case Call.STATE_SELECT_PHONE_ACCOUNT -> "Choose SIM";
   default -> "Calling…";
  };
 }
 Call held(){for(Call c:live)if(c!=primary&&c.getParent()==null&&state(c)==Call.STATE_HOLDING)return c;return null;}
 String snapshot(){
  var a=getCallAudioState();
  Call h=held();
  String heldName=h==null?"":Core.safe(nameOf(h));
  return label()+"\t"+Core.safe(name())+"\t"+(a!=null&&a.isMuted()?"m":"")+
    (isSpeaker()?"s":"")+(primary.getDetails().can(Call.Details.CAPABILITY_HOLD)?"h":"")+
    (h!=null?"w":"")+(!primary.getConferenceableCalls().isEmpty()||primary.getDetails().can(Call.Details.CAPABILITY_MERGE_CONFERENCE)?"c":"")+"\t"+heldName;
 }
 PendingIntent button(String action){
  return PendingIntent.getBroadcast(this,action.hashCode(),new Intent(this,Actions.class).setAction(action).setIdentifier(""+id).putExtra("id",id),PendingIntent.FLAG_IMMUTABLE);
 }
 void refresh(){
  var nm=getSystemService(NotificationManager.class);
  int i=Integer.parseInt(Core.run(2,live.stream().map(c->c.getParent()==null?""+state(c):"7").collect(Collectors.joining(","))));
  Call next=i<0?null:live.get(i);
  if(next!=primary){id=System.nanoTime();Core.event("idle");}
  primary=next;
  updateProximity();
  if(primary==null)nm.cancel(12);
  else {
   boolean ring=state(primary)==Call.STATE_RINGING;
   String channel=ring?"incoming":"ongoing";
   var ch=new NotificationChannel(channel,ring?"Incoming calls":"Active calls",ring?4:2);
   ch.setSound(null,null);
   nm.createNotificationChannel(ch);
   var pi=PendingIntent.getActivity(this,0,open(),PendingIntent.FLAG_IMMUTABLE);
   var person=new Person.Builder().setName(name().isBlank()?"Unknown":name()).setImportant(true).build();
   var b=new Notification.Builder(this,channel).setSmallIcon(android.R.drawable.sym_action_call)
     .setCategory(Notification.CATEGORY_CALL).setOngoing(true).setContentIntent(pi).setContentText(label())
     .setContentTitle(person.getName());
   try{
    if(ring&&nm.canUseFullScreenIntent()){
     b.setFullScreenIntent(pi,true).setStyle(Notification.CallStyle.forIncomingCall(person,button("reject"),button("answer")));
    }else if(ring){
     b.addAction(0,"Decline",button("reject")).addAction(0,"Answer",button("answer"));
    }else{
     b.addAction(0,"End call",button("end"));
    }
    nm.notify(12,b.build());
   }catch(SecurityException | IllegalArgumentException ignored){}
  }
  if(Phone.visible!=null)Phone.visible.render();
 }
 void act(String action){
  Call c=primary;if(c==null)return;
  switch(action){
   case "answer": if(state(c)==2)c.answer(VideoProfile.STATE_AUDIO_ONLY);break;
   case "reject": if(state(c)==2)c.reject(false,null);break;
   case "end": if(state(c)!=2)c.disconnect();break;
   case "mute": if(getCallAudioState()!=null)setMuted(!getCallAudioState().isMuted());break;
   case "hold": if(state(c)==3)c.unhold();else c.hold();break;
   case "swap": if(held()!=null)held().unhold();break;
   case "merge": if(!c.getConferenceableCalls().isEmpty())c.conference(c.getConferenceableCalls().get(0));else c.mergeConference();break;
   default: if(action.startsWith("tone:")){
    c.playDtmfTone(action.charAt(5));
    new android.os.Handler(getMainLooper()).postDelayed(c::stopDtmfTone,150);
   }
  }
 }
}
