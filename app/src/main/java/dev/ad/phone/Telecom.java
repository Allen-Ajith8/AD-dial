package dev.ad.phone;
import android.app.*;
import android.content.*;
import android.os.OutcomeReceiver;
import android.os.PowerManager;
import android.telecom.*;
import android.provider.ContactsContract.PhoneLookup;
import android.net.Uri;
import java.util.*;
import java.util.stream.Collectors;

public class Telecom extends InCallService {
 static Telecom instance;
 final CallPreferences preferences=new CallPreferences(this);
 final Set<Call> recordAttempted=Collections.newSetFromMap(new IdentityHashMap<>());
 final CallFilter filter=new CallFilter(this);
 final CallRinger ringer=new CallRinger(this);
 Call primary;
 final Map<Call,Long> connected=new IdentityHashMap<>();
 static long elapsedAtConnect(long wallNow,long elapsedNow,long connectedAt){
  return elapsedNow-(connectedAt<=0?0:Math.max(0,wallNow-connectedAt));
 }
 void rememberConnection(Call c){
  if(connected.containsKey(c))return;
  int status=state(c);
  long start=c.getDetails().getConnectTimeMillis();
  if(status==Call.STATE_ACTIVE||status==Call.STATE_HOLDING||start>0){
   connected.put(c,elapsedAtConnect(System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),start));
   CallAlerts.addressed(this,number(c));
  }
 }
 static String failure(DisconnectCause cause){
  if(cause==null)return "Call failed";
  return switch(cause.getCode()){
   case DisconnectCause.BUSY -> "Line busy";
   case DisconnectCause.LOCAL,DisconnectCause.CANCELED -> "";
   case DisconnectCause.REMOTE -> "No answer";
   case DisconnectCause.RESTRICTED -> "Call restricted";
   default -> cause.getLabel()!=null&&!cause.getLabel().toString().isBlank()?cause.getLabel().toString():"Call failed";
  };
 }
 void showEnd(Call previous,NotificationManager nm){
  long now=android.os.SystemClock.elapsedRealtime();
  String duration=CallAlerts.talkTime(now-connected.getOrDefault(previous,now));
  String status=connected.containsKey(previous)?"Call ended · "+duration:failure(previous.getDetails().getDisconnectCause());
  if(status.isBlank())return;
  var screen=Phone.visible;
  if(screen!=null&&screen.ui.active&&!screen.isFinishing()&&!screen.isDestroyed()){
   screen.callEnded(status);
   if(CallFilter.prefs(this).getBoolean("followUp",false)&&!previous.getDetails().hasProperty(Call.Details.PROPERTY_CONFERENCE)){
    String number=number(previous);
    long expected=id;
    screen.ui.root.postDelayed(()->{
     if(id==expected)FollowUp.show(screen,number,status.equals("Line busy"));
    },CallAlerts.END_MS+150);
   }
  }else try{
   if(CallAlerts.alertsPref(this))nm.notify(CallAlerts.ENDED,CallAlerts.ended(this,duration,status));
  }catch(SecurityException|IllegalArgumentException ignored){}
 }
 @Override public void onBringToForeground(boolean showDialpad){
  if(primary==null)return;
  Core.event(showDialpad?"showtones":"idle");
  if(Phone.visible!=null){
   Phone.visible.finishAdd(false);
   Phone.visible.render();
  }else try{startActivity(open());}catch(RuntimeException ignored){}
 }
 Call silenced;
 Call compactAlert;
 long lastVolumeKey;
 boolean alertAvailable;
 String ringChannel;
 Call fallbackShown;
 static boolean needsCallScreen(boolean posted,boolean enabled,int importance,boolean locked,boolean full){
  return !posted||!enabled||importance<NotificationManager.IMPORTANCE_HIGH||(locked&&!full);
 }
 boolean muted;
 final Map<Call,String> lookupNumbers=new IdentityHashMap<>(),contactNames=new IdentityHashMap<>();
 final Map<Call,String> networkKeys=new IdentityHashMap<>(),networkNames=new IdentityHashMap<>();
 void updateCallerId(Call call){
  var d=call.getDetails();
  if(d.getCallDirection()!=Call.Details.DIRECTION_INCOMING||d.hasProperty(Call.Details.PROPERTY_CONFERENCE))return;
  String key=CallerNames.key(number(call),CallerNames.india(this));
  if(key.isEmpty())return;
  String name=d.getCallerDisplayNamePresentation()==TelecomManager.PRESENTATION_ALLOWED
    ?CallerNames.clean(d.getCallerDisplayName()):"";
  if(!name.isEmpty()&&(!key.equals(networkKeys.get(call))||!name.equals(networkNames.get(call)))){
   networkKeys.put(call,key);networkNames.put(call,name);
   CallerNames.remember(CallerNames.prefs(this),key,name,System.currentTimeMillis());
  }
 }
 final Map<Call,String> directoryNames=new IdentityHashMap<>();
 static final java.util.concurrent.ExecutorService callerWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
 void lookupCaller(Call call){
  String n=number(call);
  boolean hasPrim=ContactAccounts.hasPrimary(this);
  if(n.equals(lookupNumbers.get(call))){
   if(!hasPrim){
    String current=call.getDetails().getContactDisplayName();
    if(current!=null&&!current.isBlank())contactNames.put(call,current);
   }
   return;
  }
  directoryNames.remove(call);lookupNumbers.put(call,n);contactNames.remove(call);
  String known=call.getDetails().getContactDisplayName();
  if(n.isBlank())return;
  if(known!=null&&!known.isBlank()){
   contactNames.put(call,known);
   if(!hasPrim)return;
  }
  callerWorker.execute(()->{
   if(hasPrim){
    String prim=ContactAccounts.primaryNameForNumber(this,n);
    if(!prim.isBlank()){
     handler.post(()->{
      if(instance==this&&live.contains(call)&&n.equals(number(call))&&!prim.equals(contactNames.get(call))){
       contactNames.put(call,prim);if(primary==call)refresh();
      }
     });
     return;
    }
   }
   if(known!=null&&!known.isBlank())return;
   var uri=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(n));
   try(var c=getContentResolver().query(uri,new String[]{PhoneLookup.DISPLAY_NAME},null,null,null)){
    if(c==null)return;
    if(!c.moveToFirst()){handler.post(()->CallerDirectory.lookup(this,call,n));return;}
    while(c.getString(0)==null||c.getString(0).isBlank())if(!c.moveToNext())return;
    String display=c.getString(0);
    handler.post(()->{
     if(instance==this&&live.contains(call)&&n.equals(number(call))){
      contactNames.put(call,display);if(primary==call)refresh();
     }
    });
   }catch(RuntimeException ignored){}
  });
 }
 public void onSilenceRinger(){
  onSilenceRinger(android.view.KeyEvent.KEYCODE_UNKNOWN);
 }
 // Newer Telecom implementations can identify the key even when the OS intercepts it.
 public void onSilenceRinger(int keyCode){
  if(primary==null||state(primary)!=Call.STATE_RINGING)return;
  if(keyCode==android.view.KeyEvent.KEYCODE_UNKNOWN&&Phone.visible!=null){
   Call expected=primary;
   long token=id;
   silence(false);
   handler.postDelayed(()->{
    if(primary==expected&&token==id&&state(expected)==Call.STATE_RINGING&&
       android.os.SystemClock.uptimeMillis()-lastVolumeKey>500)applySilence(keyCode);
   },160);
   return;
  }
  applySilence(keyCode);
 }
 void applySilence(int keyCode){
  if(keyCode==android.view.KeyEvent.KEYCODE_VOLUME_UP||keyCode==android.view.KeyEvent.KEYCODE_VOLUME_DOWN||
     keyCode==android.view.KeyEvent.KEYCODE_VOLUME_MUTE)lastVolumeKey=android.os.SystemClock.uptimeMillis();
  boolean minimize=Phone.minimizeKey(CallFilter.prefs(this),keyCode);
  Phone screen=Phone.visible;
  if(screen!=null&&screen.ui.active)screen.silenceIncoming(this,primary,minimize);
  else silence(minimize);
 }
 boolean silence(boolean minimize){
  if(primary==null||state(primary)!=Call.STATE_RINGING)return false;
  silenced=primary;
  ringer.stop();
  if(minimize)compactAlert=primary;
  refresh();
  if(minimize&&!alertAvailable)compactAlert=null;
  return minimize&&alertAvailable;
 }
 boolean shouldRing(){
  if(primary==null||state(primary)!=Call.STATE_RINGING)return false;
  var extras=primary.getDetails().getExtras();
  return primary!=silenced&&foregroundLine()==null&&held()==null&&
    (extras==null||!extras.getBoolean(Call.EXTRA_SILENT_RINGING_REQUESTED));
 }
 Uri ringtoneUri(){
  try{return RingSettings.resolve(this,RingSettings.numberKey(this,number(primary)));}
  catch(RuntimeException e){return android.provider.Settings.System.DEFAULT_RINGTONE_URI;}
 }
 String incomingChannel(){
  return "incoming";
 }
 long id;
 CallEndpoint activeEndpoint;
 List<CallEndpoint> endpoints=List.of();
 PowerManager.WakeLock proximityLock;
 final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 Call changing;
 Call waitingLine,previousLine;
 boolean endingPrevious;
 final Runnable waitingTimeout=()->{
  if(waitingLine==null)return;
  clearWaiting();
  unavailable("Couldn’t switch calls. Check the current line and try again.");
  refresh();
 };
 void clearWaiting(){
  handler.removeCallbacks(waitingTimeout);
  previousLine=null;waitingLine=null;
 }
 Call foregroundLine(){
  for(Call line:live)if(line!=primary&&line.getParent()==null&&state(line)==Call.STATE_ACTIVE)return line;
  return null;
 }
 static boolean readyToAnswer(int previousState,boolean ending){
  return previousState==Call.STATE_DISCONNECTED||(!ending&&previousState==Call.STATE_HOLDING);
 }
 void acceptWaiting(Call incoming,boolean end){
  if(incoming!=primary||state(incoming)!=Call.STATE_RINGING||waitingLine!=null)return;
  var current=foregroundLine();
  if(current==null){incoming.answer(VideoProfile.STATE_AUDIO_ONLY);return;}
  if(!end&&!canToggle(current)){unavailable("Open the call screen to choose which call to keep.");return;}
  if(current.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL))return;
  waitingLine=incoming;previousLine=current;endingPrevious=end;
  handler.postDelayed(waitingTimeout,5000);
  try{
   if(end)current.disconnect();else current.hold();
   refresh();
  }catch(RuntimeException e){waitingTimeout.run();}
 }
 void checkWaiting(){
  if(waitingLine==null)return;
  if(primary!=waitingLine||state(waitingLine)!=Call.STATE_RINGING){clearWaiting();return;}
  int prior=live.contains(previousLine)?state(previousLine):Call.STATE_DISCONNECTED;
  if(!readyToAnswer(prior,endingPrevious))return;
  clearWaiting();
  if(foregroundLine()==null)try{primary.answer(VideoProfile.STATE_AUDIO_ONLY);}
  catch(RuntimeException e){unavailable("Unable to answer the waiting call.");}
 }
 int expectedState;
 final Runnable holdTimeout=()->{
  if(changing==null)return;
  changing=null;
  unavailable("Call state didn’t change. Check your network and try again.");
  refresh();
 };
 void unavailable(String reason){
  if(Phone.visible!=null)Phone.visible.message(reason);
 }
 static boolean canToggle(int state,int caps){
  return (state==Call.STATE_ACTIVE||state==Call.STATE_HOLDING)&&(caps&Call.Details.CAPABILITY_HOLD)!=0;
 }
 boolean canToggle(Call call){
  return call!=null&&changing==null&&canToggle(state(call),call.getDetails().getCallCapabilities());
 }
 void toggle(Call call){
  if(!canToggle(call)){unavailable("Hold or resume is unavailable on this call.");return;}
  changing=call;
  expectedState=state(call)==Call.STATE_ACTIVE?Call.STATE_HOLDING:Call.STATE_ACTIVE;
  handler.postDelayed(holdTimeout,5000);
  try{
   if(expectedState==Call.STATE_HOLDING)call.hold();else call.unhold();
   refresh();
  }catch(RuntimeException e){holdTimeout.run();}
 }
 final List<Call> live=new ArrayList<>();
 final Map<Call,String> waits=new IdentityHashMap<>();
 void proceed(Call call,String digits,boolean send){
  if(instance!=this||primary!=call||state(call)!=Call.STATE_ACTIVE||!digits.equals(waits.get(call)))return;
  waits.remove(call);
  try{call.postDialContinue(send);}catch(RuntimeException error){unavailable("Unable to continue dialing.");}
 }
 final Call.Callback cb=new Call.Callback(){
  public void onRttRequest(Call c,int id){TextCall.request(Phone.visible,c,id);}
  public void onRttInitiationFailure(Call c,int reason){if(primary==c)unavailable("Real-time text unavailable");}
  public void onRttStatusChanged(Call c,boolean active,Call.RttCall rtt){
   if(active&&TextCall.current(Phone.visible,c)&&Phone.visible.sheet==null)TextCall.show(Phone.visible,c);
  }
  public void onPostDialWait(Call c,String remaining){
   if(!live.contains(c)||remaining==null)return;
   waits.put(c,remaining);
   refresh();
  }
  public void onStateChanged(Call c,int s){refresh();}
  public void onDetailsChanged(Call c,Call.Details d){if(live.contains(c))updateCallerId(c);refresh();}
  public void onConferenceableCallsChanged(Call c,List<Call> l){refresh();}
  public void onChildrenChanged(Call c,List<Call> l){refresh();}
 };
 public void onCallAdded(Call c){
  CallPosters.request(this,number(c));
  getSystemService(NotificationManager.class).cancel(CallAlerts.ENDED);
  getSystemService(NotificationManager.class).cancel(15);
  instance=this;
  if(live.isEmpty()&&getCallAudioState()!=null)muted=getCallAudioState().isMuted();
  live.add(c);
  updateCallerId(c);
  c.registerCallback(cb);
  filter.screen(c);
  refresh();
  if(primary==c && c.getDetails().getCallDirection()!=Call.Details.DIRECTION_INCOMING
     &&state(c)!=Call.STATE_RINGING && Phone.visible==null){
   try{startActivity(open());}catch(RuntimeException ignored){}
  }
 }
 public void onCallRemoved(Call c){
  CallAlerts.missedNow(this,c,nameOf(c));
  if(c.getDetails().getCallDirection()==Call.Details.DIRECTION_OUTGOING&&state(c)==Call.STATE_DISCONNECTED)
   CallAlerts.addressed(this,number(c));
  preferences.removed(c);
  recordAttempted.remove(c);
  live.remove(c);
  filter.pending.remove(c);
  waits.remove(c);
  directoryNames.remove(c);lookupNumbers.remove(c);contactNames.remove(c);
  networkKeys.remove(c);networkNames.remove(c);
  c.unregisterCallback(cb);
  refresh();
  connected.remove(c);
  if(Phone.visible!=null)Phone.visible.afterCall();
 }
 public void onCallAudioStateChanged(CallAudioState a){
  if(a!=null)muted=a.isMuted();
  if(primary!=null)refresh();
 }
 public void onMuteStateChanged(boolean value){muted=value;if(primary!=null)refresh();}
 public void onCanAddCallChanged(boolean allowed){if(primary!=null)refresh();}
 boolean canAdd(){
  if(primary==null||changing!=null||!canAddCall())return false;
  int s=state(primary);
  return (s==Call.STATE_ACTIVE||s==Call.STATE_HOLDING)
    &&!primary.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL);
 }
 public void onCallEndpointChanged(CallEndpoint callEndpoint){
  activeEndpoint=callEndpoint;
  if(Phone.visible!=null)Phone.visible.closeAudioPicker();
  refresh();
 }
 List<AudioOutputs.Output> outputs(){
  return AudioOutputs.list(endpoints,activeEndpoint!=null?activeEndpoint:getCurrentCallEndpoint(),getCallAudioState(),CallAlerts.btPref(this));
 }
 void route(long expectedId,AudioOutputs.Output out){
  if(instance!=this||primary==null||id!=expectedId||state(primary)==Call.STATE_RINGING)return;
  Runnable failed=()->{
   if(id!=expectedId||instance!=this)return;
   if(Phone.visible!=null)Phone.visible.audioFailed();
   else android.widget.Toast.makeText(this,"Audio device unavailable",android.widget.Toast.LENGTH_SHORT).show();
  };
  try{
   if(!outputs().contains(out)){failed.run();return;}
   if(out.active())return;
   if(out.endpoint()!=null)selectEndpoint(out.endpoint(),failed);
   else if(out.bluetooth()!=null)requestBluetoothAudio(out.bluetooth());
   else setAudioRoute(out.route());
  }catch(RuntimeException ex){failed.run();}
 }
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
  CallEndpoint ep=activeEndpoint!=null?activeEndpoint:getCurrentCallEndpoint();
  boolean onEarpiece=ep!=null
    ? ep.getEndpointType()==CallEndpoint.TYPE_EARPIECE
    : (getCallAudioState()==null||getCallAudioState().getRoute()==CallAudioState.ROUTE_EARPIECE);
  int s=primary==null?Call.STATE_DISCONNECTED:state(primary);
  boolean shouldHold=primary!=null&&!VideoProfile.isVideo(primary.getDetails().getVideoState())&&(s==Call.STATE_ACTIVE||s==Call.STATE_DIALING||s==Call.STATE_CONNECTING||s==Call.STATE_HOLDING)&&onEarpiece;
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
 @Override public void onDestroy(){
  ringer.stop();
  handler.removeCallbacksAndMessages(null);
  changing=null;
  dtmfCall=null;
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
  if(contactNames.containsKey(c))return contactNames.get(c);
  if(d.getContactDisplayName()!=null&&!d.getContactDisplayName().isBlank())return d.getContactDisplayName();
  if(d.getCallDirection()==Call.Details.DIRECTION_INCOMING){
   if(CallFilter.list(this,"Spam").contains(CallFilter.key(this,number(c))))return "Reported spam · "+number(c);
   if(d.getCallerNumberVerificationStatus()==Connection.VERIFICATION_STATUS_FAILED)return "Verification failed · "+number(c);
  }
  int presentation=d.getCallerDisplayNamePresentation();
  if(presentation==TelecomManager.PRESENTATION_ALLOWED){
   String display=CallerNames.clean(d.getCallerDisplayName());
   if(!display.isBlank())return display;
  }
  if(presentation!=TelecomManager.PRESENTATION_RESTRICTED){
   if(directoryNames.containsKey(c)&&!CallerDirectory.endpoint(this).isEmpty())return directoryNames.get(c);
   String cached=CallerNames.cached(CallerNames.prefs(this),CallerNames.key(number(c),CallerNames.india(this)),System.currentTimeMillis());
   if(!cached.isBlank())return cached;
  }
  String handle=d.getHandle()==null?null:d.getHandle().getSchemeSpecificPart();
  return handle==null||handle.isBlank()?"Unknown caller":handle;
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
 boolean conferenceSwap(){
  return primary!=null&&state(primary)==Call.STATE_ACTIVE&&primary.getDetails().can(Call.Details.CAPABILITY_SWAP_CONFERENCE);
 }
 boolean canSwap(){
  return changing==null&&primary!=null&&state(primary)==Call.STATE_ACTIVE&&(canToggle(held())||conferenceSwap());
 }
 void swap(){
  if(!canSwap()){unavailable("Switching is unavailable on these calls.");return;}
  // Telecom holds the foreground line when the other line is resumed.
  if(canToggle(held()))toggle(held());else primary.swapConference();
 }
 String snapshot(){
  if(state(primary)==Call.STATE_RINGING){
   var current=foregroundLine();
   String mode=waitingLine!=null?"pending":current==null?"":canToggle(current)?"hold":"end";
   if(current!=null&&current.getDetails().hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL))mode="protected";
   return label()+"\t"+Core.safe(name())+"\t"+mode+"\t"+(current==null?"":Core.safe(nameOf(current)));
  }
  Call h=held();
  String heldName=h==null?"":Core.safe(nameOf(h));
  return label()+"\t"+Core.safe(name())+"\t"+(muted?"m":"")+
    (isSpeaker()?"s":"")+(canToggle(primary)?"h":"")+
    (h!=null?(canSwap()?"w":"b"):"")+(!primary.getConferenceableCalls().isEmpty()||primary.getDetails().can(Call.Details.CAPABILITY_MERGE_CONFERENCE)?"c":"")+"\t"+heldName;
 }
 PendingIntent button(String action){
  return PendingIntent.getBroadcast(this,action.hashCode(),new Intent(this,Actions.class).setAction(action).setIdentifier(""+id).putExtra("id",id),PendingIntent.FLAG_IMMUTABLE);
 }
 CallAlerts.Controls alertControls(){
  var routes=outputs();
  PendingIntent audio=AudioOutputs.alternative(routes)!=null?button("toggleAudio"):
    PendingIntent.getActivity(this,31,open().setAction(CallAlerts.PICK_AUDIO).setIdentifier(""+id)
      .putExtra("id",id),PendingIntent.FLAG_IMMUTABLE);
  return new CallAlerts.Controls(muted,button(muted?"unmuteMic":"muteMic"),audio,AudioOutputs.current(routes).label);
 }
 void refresh(){
  if(changing!=null&&(!live.contains(changing)||state(changing)==expectedState||state(changing)==Call.STATE_DISCONNECTED)){
   handler.removeCallbacks(holdTimeout);changing=null;
  }
  var nm=getSystemService(NotificationManager.class);
  for(Call c:live)rememberConnection(c);
  Call previous=primary;
  int i=Integer.parseInt(Core.run(2,live.stream().map(c->c.getParent()==null&&!filter.checking(c)?""+state(c):"7").collect(Collectors.joining(","))));
  Call next=i<0?null:live.get(i);
  if(next!=primary){
   ringer.stop();
   fallbackShown=null;
   compactAlert=null;
   lastVolumeKey=0;
   nm.cancel(CallAlerts.RINGING);
   ringChannel=null;silenced=null;
   id=System.nanoTime();Core.event("idle");
  }
  primary=next;
  preferences.update();
  if(CallRecorder.active()&&!CallRecorder.current())CallRecorder.stopCurrent();
  checkWaiting();
  updateProximity();
  if(primary==null){
   ringer.stop();
   nm.cancel(CallAlerts.RINGING);
   nm.cancel(CallAlerts.ACTIVE);
   if(previous!=null&&instance==this&&(connected.containsKey(previous)||previous.getDetails().getCallDirection()==Call.Details.DIRECTION_OUTGOING))showEnd(previous,nm);
  }else{
   boolean ring=state(primary)==Call.STATE_RINGING;
   lookupCaller(primary);
   String channel=ring?incomingChannel():"ongoing";
   nm.cancel(ring?CallAlerts.ACTIVE:CallAlerts.RINGING);
   CallAlerts.channels(nm);
   var open=PendingIntent.getActivity(this,0,open(),PendingIntent.FLAG_IMMUTABLE);
   var end=button(ring?"reject":"end");
   var current=ring?foregroundLine():null;
   var answer=ring?(current!=null&&!canToggle(current)?open:button("answer")):null;
   boolean locked=getSystemService(KeyguardManager.class).isKeyguardLocked()||
     !getSystemService(PowerManager.class).isInteractive();
   var settings=nm.getNotificationChannel(channel);
   boolean compact=ring&&compactAlert==primary;
   boolean full=ring&&!compact&&locked&&nm.canUseFullScreenIntent()&&CallAlerts.fullPref(this);
   boolean posted=false;
   try{
    nm.notify(ring?CallAlerts.RINGING:CallAlerts.ACTIVE,
      CallAlerts.call(this,ring,full,name(),label(),open,end,answer,
        primary.getDetails().getConnectTimeMillis(),channel,ring?null:alertControls()));
    posted=true;
   }catch(RuntimeException ex){
    full=false;
    if(ring)try{
     nm.notify(CallAlerts.RINGING,CallAlerts.call(this,true,false,name(),label(),open,end,answer,0,channel,null));
     posted=true;
    }catch(RuntimeException ignored){}
   }
   alertAvailable=ring&&posted&&nm.areNotificationsEnabled()&&settings!=null&&settings.getImportance()>NotificationManager.IMPORTANCE_NONE;
   if(ring&&!(compact&&alertAvailable)&&fallbackShown!=primary&&needsCallScreen(posted,nm.areNotificationsEnabled(),
      settings==null?NotificationManager.IMPORTANCE_NONE:settings.getImportance(),locked&&CallAlerts.fullPref(this),full)){
    fallbackShown=primary;
    if(Phone.visible==null)try{startActivity(open());}
    catch(RuntimeException e){android.util.Log.w("ADPhone","Incoming screen launch unavailable");}
   }
   try{
    if(ring&&shouldRing())ringer.start(primary,ringtoneUri());
    else ringer.stop();
   }catch(RuntimeException e){android.util.Log.w("ADPhone","Ringer unavailable");}
  }
  if(Phone.visible!=null)Phone.visible.render();
 }
 Call dtmfCall;
 final Runnable stopTone=()->{
  if(dtmfCall!=null){
   try{dtmfCall.stopDtmfTone();}catch(RuntimeException ignored){}
   dtmfCall=null;
  }
 };
 void act(String action){
  Call c=primary;if(c==null)return;
  switch(action){
   case "answer": acceptWaiting(c,false);break;
   case "endanswer": if(foregroundLine()!=null)acceptWaiting(c,true);break;
   case "reject": if(state(c)==Call.STATE_RINGING){clearWaiting();c.reject(false,null);}break;
   case "end": if(state(c)!=2)c.disconnect();break;
   case "mute":case "muteMic":case "unmuteMic":
    if(state(c)!=Call.STATE_RINGING)setMuted(action.equals("mute")?!muted:action.equals("muteMic"));
    break;
   case "toggleAudio":{
    var other=AudioOutputs.alternative(outputs());
    if(other!=null)route(id,other);
    else refresh();
    break;
   }
   case "hold": toggle(c);break;
   case "swap": swap();break;
   case "merge": if(!c.getConferenceableCalls().isEmpty())c.conference(c.getConferenceableCalls().get(0));else c.mergeConference();break;
   default: if(action.startsWith("tone:")){
    handler.removeCallbacks(stopTone);
    if(dtmfCall!=null&&dtmfCall!=c){
     try{dtmfCall.stopDtmfTone();}catch(RuntimeException ignored){}
    }
    dtmfCall=c;
    c.playDtmfTone(action.charAt(5));
    handler.postDelayed(stopTone,150);
   }
  }
 }
}
