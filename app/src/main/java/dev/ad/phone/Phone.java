package dev.ad.phone;
import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.telecom.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static android.Manifest.permission.*;

public class Phone extends Activity {
 static Phone visible;
 final EarGesture ear=new EarGesture(this);
 final RingFlash flash=new RingFlash(this);
 String data="",query="";
 String dataKey="";
 Ui ui;
 Tones tones;
 PosterEditor editor;
 RingSettings rings;
 ContactDetails details;
 ContactDetails pendingFavorite;
 ContactEdit editing;
 SettingsPage settingsPage;
 VideoSession videoSession;
 ActionSheet sheet;
 Call addingTo;
 long openedCallId;
 boolean showingEnd;
 final Runnable endTimeout=()->{showingEnd=false;if(!isFinishing()&&!isDestroyed())render();};
 void callEnded(String duration){
  CallRecorder.stopCurrent();
  finishAdd(false);
  syncSheet(0,false);
  showingEnd=true;
  ui.showEnd(duration);
  ui.root.removeCallbacks(endTimeout);
  ui.root.postDelayed(endTimeout,CallAlerts.END_MS);
 }
 final android.window.OnBackInvokedCallback cancelAdd=()->finishAdd(true);
 void beginAdd(Telecom service,Call selected){
  if(service!=Telecom.instance||service.primary!=selected||!service.canAdd())return;
  var lock=getSystemService(KeyguardManager.class);
  if(lock.isKeyguardLocked()){
   lock.requestDismissKeyguard(this,new KeyguardManager.KeyguardDismissCallback(){
    public void onDismissSucceeded(){if(!isDestroyed())beginAdd(service,selected);}
   });
   return;
  }
  addingTo=selected;
  getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,cancelAdd);
  Core.event("prefill:");
  render();
 }
 void finishAdd(boolean redraw){
  if(addingTo==null)return;
  addingTo=null;
  getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(cancelAdd);
  Core.event("clear");
  if(redraw)render();
 }
 ActionSheet audioPicker;
 ActionSheet waitPrompt;
 Runnable waitCancel;
 void showWait(Telecom service){
  Call call=service.primary;
  String digits=service.waits.get(call);
  if(digits==null||Telecom.state(call)!=Call.STATE_ACTIVE||(sheet!=null&&sheet==waitPrompt))return;
  boolean[] handled={false};
  waitCancel=()->{
   if(!handled[0]&&digits.equals(service.waits.get(call)))service.waits.remove(call);
  };
  waitPrompt=new ActionSheet(this,"Send the remaining digits?",null,List.of(
   ActionSheet.Option.of("Send digits",()->{handled[0]=true;service.proceed(call,digits,true);}),
   ActionSheet.Option.of("Skip",()->{handled[0]=true;service.proceed(call,digits,false);})));
  showSheet(waitPrompt);
 }
 void closeAudioPicker(){
  if(audioPicker!=null)audioPicker.dismiss();
 }
 void showAudioPicker(List<ActionSheet.Option> options){
  if(options.isEmpty()){message("No audio devices available.");return;}
  audioPicker=new ActionSheet(this,"Audio",null,options);
  showSheet(audioPicker);
 }
 void audioFailed(){
  message("Couldn’t switch audio. Reopen Audio and choose an available device.");
 }
 long sheetCallId;
 ActionSheet smsSheet;
 long smsId;
 void reply(Telecom t,String number){
  if(smsSheet!=null)return;
  long token=t.id;smsId=token;
  var items=new ArrayList<ActionSheet.Option>();
  for(int i=0;i<=SettingsPage.replies.length;i++){
   String text=i==SettingsPage.replies.length?"":getSharedPreferences("calling",0).getString("sms"+i,SettingsPage.replies[i]);
   items.add(ActionSheet.Option.of(text.isEmpty()?"Write a message":text,()->{
    if(Telecom.instance!=t||t.id!=token||t.primary==null||Telecom.state(t.primary)!=Call.STATE_RINGING||!number.equals(Telecom.number(t.primary)))return;
    try{startActivity(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null)).putExtra("sms_body",text));}
    catch(RuntimeException e){message("No messaging app available.");}
   }));
  }
  smsSheet=new ActionSheet(this,"Reply with SMS",null,items);
  smsSheet.setOnDismissListener(d->{if(smsSheet==d)smsSheet=null;});smsSheet.show();
 }
 String pendingDeleteIds;
 void syncSheet(long currentCallId,boolean ringing){
  if(smsSheet!=null&&(!ringing||smsId!=currentCallId))smsSheet.dismiss();
  if(sheet!=null&&(ringing||sheetCallId!=currentCallId)){
   sheet.dismiss();
   sheet=null;
  }
 }
 void showSheet(ActionSheet next){
  Telecom t=Telecom.instance;
  if(t!=null&&t.primary!=null&&Telecom.state(t.primary)==Call.STATE_RINGING)return;
  sheetCallId=t!=null&&t.primary!=null?t.id:0;
  if(sheet!=null)sheet.dismiss();
  sheet=next;
  sheet.setOnDismissListener(d->{
   if(sheet==d)sheet=null;
   if(audioPicker==d)audioPicker=null;
   if(waitPrompt==d){
    waitPrompt=null;
    Runnable cancel=waitCancel;waitCancel=null;
    if(cancel!=null)cancel.run();
   }
  });
  sheet.show();
 }
 void editContact(String id,String name,String number){
  editContact(id,name,number,-1);
 }
 void editContact(String id,String name,String number,long phoneRow){
  if(ui.active||editing!=null)return;
  editing=new ContactEdit(this,id,name,number,phoneRow);
  editing.setOnDismissListener(d->{if(editing==d)editing=null;});
  editing.show();
 }
 void showDetails(String[] row){
  if(ui.active||details!=null)return;
  details=new ContactDetails(this,row);
  details.setOnDismissListener(d->{if(details==d)details=null;if(pendingFavorite==d)pendingFavorite=null;});
  details.show();
 }
 protected void onDestroy(){
  if(smsSheet!=null)smsSheet.dismiss();
  finishAdd(false);
  if(ui!=null)ui.root.removeCallbacks(endTimeout);
  if(tones!=null)tones.release();
  if(sheet!=null)sheet.dismiss();
  if(settingsPage!=null)settingsPage.dismiss();
  if(editing!=null)editing.dismiss();
  if(details!=null)details.dismiss();
  editor.close();
  super.onDestroy();
 }
 boolean granted(String p){return checkSelfPermission(p)==0;}
 boolean role(){return getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_DIALER);}
 public void onCreate(Bundle b){
  super.onCreate(b);
  CallAlerts.channels(getSystemService(NotificationManager.class));
  tones=new Tones(this);
  editor=new PosterEditor(this,b);
  rings=new RingSettings(this,b);
  ui=new Ui(this);
  setContentView(ui.root);
  ui.root.setOnApplyWindowInsetsListener((v,w)->{
   var in=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
   v.setPadding(ui.dp(16)+in.left,in.top+ui.dp(6),in.right+ui.dp(16),in.bottom);return w;
  });
  if(b==null){
   receive(getIntent());
   Updater.checkInBackground(this);
   ui.root.post(this::startOnboarding);
  }
  else openedCallId=b.getLong("openedCallId");
 }
 static final int ROLE_REQUEST=1, PERMS_ONBOARD=90, ROLE_ONBOARD=91;
 void openAppInfo(){
  try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
  catch(RuntimeException e){message("App settings unavailable.");}
 }
 void openDefaultApps(){
  try{startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));}
  catch(RuntimeException e){openAppInfo();}
 }
 void requestDefaultDialer(){
  try{
   startActivityForResult(getSystemService(RoleManager.class).createRequestRoleIntent(RoleManager.ROLE_DIALER),ROLE_REQUEST);
  }catch(RuntimeException ex){
   showDefaultDialerHelp();
  }
 }
 void showDefaultDialerHelp(){
  if(isDestroyed()||isFinishing()||role())return;
  showSheet(new ActionSheet(this,
   "Android blocked AD Phone from becoming the default phone app. On Android 15+, sideloaded apps and self-updates may need Restricted Settings allowed first:\n\n1. Open App Info\n2. Tap ⋮ (top right) → Allow restricted settings\n3. Set AD Phone as Default Phone App.",
   null,
   List.of(
    ActionSheet.Option.of("Open App Info",this::openAppInfo),
    ActionSheet.Option.of("Open Default Apps",this::openDefaultApps),
    ActionSheet.Option.of("Try Again",this::requestDefaultDialer))));
 }
 void startOnboarding(){
  if(isDestroyed()||isFinishing())return;
  var sp=getSharedPreferences("onboarding",0);
  if(sp.getBoolean("done",false))return;
  if(!role()){
   try{
    startActivityForResult(getSystemService(RoleManager.class).createRequestRoleIntent(RoleManager.ROLE_DIALER),ROLE_ONBOARD);
    return;
   }catch(RuntimeException ignored){}
  }
  requestEssentialPermissions();
 }
 void requestEssentialPermissions(){
  if(isDestroyed()||isFinishing())return;
  getSharedPreferences("onboarding",0).edit().putBoolean("done",true).apply();
  String[] wanted={
   READ_CONTACTS,WRITE_CONTACTS,READ_CALL_LOG,WRITE_CALL_LOG,
   CALL_PHONE,READ_PHONE_STATE,RECORD_AUDIO,POST_NOTIFICATIONS,BLUETOOTH_CONNECT
  };
  List<String> missing=new ArrayList<>();
  for(String perm:wanted)if(!granted(perm))missing.add(perm);
  if(!missing.isEmpty())requestPermissions(missing.toArray(new String[0]),PERMS_ONBOARD);
 }
 protected void onSaveInstanceState(Bundle state){
  super.onSaveInstanceState(state);state.putLong("openedCallId",openedCallId);editor.saveState(state);state.putString("ringTarget",rings.target);
 }
 protected void onActivityResult(int req,int result,Intent data){
  super.onActivityResult(req,result,data);
  if((req==PreferencesFile.WRITE||req==PreferencesFile.READ)&&result==RESULT_OK&&data!=null)
   PreferencesFile.result(this,data.getData(),req==PreferencesFile.WRITE);
  if(req==RingSettings.FILE||req==RingSettings.PICK)rings.result(req,result,data);
  if(req==42&&result==RESULT_OK&&data!=null&&data.getData()!=null)editor.picked(data.getData());
  if(req==ROLE_REQUEST){
   if(role()){
    reload();
    if(settingsPage!=null&&settingsPage.isShowing())settingsPage.rebuild();
   }else ui.root.post(this::showDefaultDialerHelp);
  }
  if(req==ROLE_ONBOARD){
   ui.root.postDelayed(this::requestEssentialPermissions,200);
   if(!role())message("To use AD Phone as default dialer on Android 15+, open App Info → ⋮ → Allow restricted settings.");
  }
 }
 public void onNewIntent(Intent i){super.onNewIntent(i);receive(i);if(visible==this)reload();}
 void receive(Intent i){
  if(CallAlerts.PICK_AUDIO.equals(i.getAction())){
   long expectedId=i.getLongExtra("id",-1);
   ui.root.post(()->{
    Telecom t=Telecom.instance;
    if(!isDestroyed()&&t!=null&&t.primary!=null&&t.id==expectedId&&Telecom.state(t.primary)!=Call.STATE_RINGING)
     pickOutput(t,t.outputs());
   });
  }
  if("dev.ad.phone.SHOW".equals(i.getAction())){
   if(Telecom.instance!=null)openedCallId=Telecom.instance.id;
   finishAdd(false);
  }
  if(Updater.OPEN_ACTION.equals(i.getAction())){
   ui.root.post(()->{
    if(!isDestroyed()){
     if(settingsPage==null||!settingsPage.isShowing()){
      settingsPage=new SettingsPage(this);
      settingsPage.show();
     }
     settingsPage.navigate("Software Update");
    }
   });
  }
  if(CallAlerts.VIEW_MISSED.equals(i.getAction())){
   if(details!=null)details.dismiss();
   Core.event("tab:0");Core.event("filter:1");
   CallAlerts.clear(this);
  }
  if(Intent.ACTION_DIAL.equals(i.getAction())){
   if(details!=null)details.dismiss();
   Core.event("prefill:"+(i.getData()==null?"":i.getData().getSchemeSpecificPart()));
  }
 }
 final Handler recentHandler=new Handler(Looper.getMainLooper());
 boolean observingLog;
 final Runnable refreshLog=()->{
  if(visible!=this||!granted(READ_CALL_LOG))return;
  if(settingsPage!=null&&settingsPage.screen.equals("History"))settingsPage.rebuild();
  long token=Directory.generation.get();
  String previous=data;
  boolean contacts=granted(READ_CONTACTS);
  if(previous.isEmpty()){reload();return;}
  Context app=getApplicationContext();
  Directory.worker.execute(()->{
   if(token!=Directory.generation.get())return;
   var snapshot=Directory.cached;
   String base=snapshot!=null&&snapshot.key().equals(Directory.cacheKey(app,contacts,true))?snapshot.body():previous;
   String updated=Directory.refreshLog(app,base);
   if(updated==null)return;
   publishDirectory(token,updated);
   Directory.saveCache(app,contacts,true,updated,token);
  });
 };
 final android.database.ContentObserver logObserver=new android.database.ContentObserver(recentHandler){
  public void onChange(boolean self){
   if(!recentHandler.hasCallbacks(refreshLog))recentHandler.postDelayed(refreshLog,100);
  }
 };
 final Runnable retryLog=()->refreshLog.run();
 void afterCall(){
  recentHandler.removeCallbacks(refreshLog);
  recentHandler.postDelayed(refreshLog,150);
  recentHandler.removeCallbacks(retryLog);
  recentHandler.postDelayed(retryLog,1500);
 }
 public void onStop(){
  if(observingLog){getContentResolver().unregisterContentObserver(logObserver);observingLog=false;}
  recentHandler.removeCallbacksAndMessages(null);
  super.onStop();
 }
 public void onResume(){
  super.onResume();visible=this;reload();
  if(granted(READ_CALL_LOG))CallAlerts.reconcile(this);
  if(settingsPage!=null&&settingsPage.isShowing())settingsPage.rebuild();
 }
 public void onPause(){if(videoSession!=null)videoSession.close();flash.stop();ear.stop();if(visible==this)visible=null;super.onPause();}
 void reload(){
  long token=Directory.generation.incrementAndGet();
  boolean p=granted(READ_CONTACTS),r=granted(READ_CALL_LOG);
  if(r&&!observingLog&&visible==this)try{
   getContentResolver().registerContentObserver(CallLog.Calls.CONTENT_URI,true,logObserver);
   observingLog=true;
  }catch(RuntimeException ignored){}
  String key=Directory.cacheKey(this,p,r);
  if(!key.equals(dataKey)){
   data="";
   dataKey=key;
   var snapshot=Directory.cached;
   if(snapshot!=null&&key.equals(snapshot.key()))data=snapshot.body();
  }
  render();
  if(!p&&!r)return;
  Context app=getApplicationContext();
  boolean cold=data.isEmpty();
  Directory.worker.execute(()->{
   if(token!=Directory.generation.get())return;
   if(cold)publishDirectory(token,Directory.loadCache(app,p,r));
   String s=Directory.read(app,p,r);
   publishDirectory(token,s);
   Directory.saveCache(app,p,r,s,token);
  });
 }
 void publishDirectory(long token,String result){
  runOnUiThread(()->{
   if(token==Directory.generation.get()&&!isDestroyed()&&!result.equals(data)){
    data=result;
    render();
   }
  });
 }
 public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
  super.onRequestPermissionsResult(request,permissions,results);
  if(request==PERMS_ONBOARD){
   reload();
   if(settingsPage!=null&&settingsPage.isShowing())settingsPage.rebuild();
   return;
  }
  if(request==RingFlash.REQUEST){
   boolean enabled=granted(CAMERA);
   getSharedPreferences("calling",0).edit().putBoolean("flash",enabled).apply();
   if(!enabled)message("Allow camera access to use the flash.");
   if(settingsPage!=null)settingsPage.rebuild();
  }else if(request==CallRecorder.REQUEST){
   message(granted(RECORD_AUDIO)?"Tap the recording option again to confirm.":"Microphone permission denied.");
  }else if(request==71){
   if(editing!=null&&granted(WRITE_CONTACTS))editing.save();
   else message("Allow contact editing to save changes.");
  }else if(request==72){
   var target=pendingFavorite;
   pendingFavorite=null;
   if(target!=null&&details==target&&target.isShowing()){
    if(granted(WRITE_CONTACTS))target.toggleFavorite();
    else message("Allow contact editing to update Favorites.");
   }
  }else if(request==73){
   if(granted(WRITE_CALL_LOG)&&pendingDeleteIds!=null){
    String ids=pendingDeleteIds;pendingDeleteIds=null;
    deleteCalls(ids);
   }else{
    pendingDeleteIds=null;
    deleteFailed("Allow call log editing to delete calls.");
   }
  }else reload();
 }
 void deleteFailed(String reason){
  message(reason);
  // Swipe animations moved the row away. A reload alone skips identical results.
  if(ui.list!=null)((BaseAdapter)ui.list.getAdapter()).notifyDataSetChanged();
  reload();
 }
 static String deletionError(int requested,int removed){
  if(removed<=0)return "Couldn’t delete these calls. Check call log access.";
  return removed<requested?"Only some calls were deleted. Check Recents.":"";
 }
 void deleteCalls(String idsCsv){
  if(idsCsv==null||idsCsv.isBlank())return;
  if(!granted(WRITE_CALL_LOG)){
   pendingDeleteIds=idsCsv;
   requestPermissions(new String[]{WRITE_CALL_LOG},73);
   return;
  }
  StringBuilder in=new StringBuilder();
  for(String part:idsCsv.split(",")){
   String s=part.trim();
   if(s.matches("\\d+")){
    if(in.length()>0)in.append(',');
    in.append(s);
   }
  }
  if(in.length()==0){deleteFailed("Couldn’t identify these calls.");return;}
  int requested=in.toString().split(",").length;
  String sel=CallLog.Calls._ID+" IN ("+in+")";
  Posters.worker.execute(()->{
   int removed=0;
   try{removed=getContentResolver().delete(CallLog.Calls.CONTENT_URI,sel,null);}
   catch(RuntimeException ignored){}
   String failure=deletionError(requested,removed);
   runOnUiThread(()->{
    if(isDestroyed())return;
    if(failure.isEmpty())reload();else deleteFailed(failure);
   });
  });
 }
 void render(){
  Telecom t=Telecom.instance;
  boolean active=t!=null&&t.primary!=null;
  if(videoSession!=null&&(!active||t.primary!=videoSession.call||Telecom.state(t.primary)!=Call.STATE_ACTIVE))videoSession.close();
  if(CallRecorder.active()&&(!CallRecorder.current()||addingTo!=null))CallRecorder.stopCurrent();
  if(showingEnd){
   if(!active)return;
   ui.root.removeCallbacks(endTimeout);showingEnd=false;
   ui.ringId=0;
  }
  if(addingTo!=null&&(!active||t.primary!=addingTo||!t.canAdd()||getSystemService(KeyguardManager.class).isKeyguardLocked()))
   finishAdd(false);
  boolean ringing=active&&Telecom.state(t.primary)==Call.STATE_RINGING;
  ear.update(t);
  flash.update(t);
  var nm=getSystemService(NotificationManager.class);
  boolean inCall=active&&addingTo==null;
  syncSheet(active?t.id:0,ringing);
  if(inCall){
   if(settingsPage!=null)settingsPage.dismiss();
   if(editing!=null)editing.dismiss();
   editor.close();
   if(details!=null)details.dismiss();
  }
  setShowWhenLocked(inCall);setTurnScreenOn(inCall);
  if(!active&&getSystemService(KeyguardManager.class).isKeyguardLocked()){finish();return;}
  String flags=(role()?"d":"")+(CallAlerts.enabled(nm)?"n":"")+(nm.canUseFullScreenIntent()?"f":"")+
    (granted(READ_CONTACTS)?"p":"")+(granted(READ_CALL_LOG)?"r":"");
  ui.show(Core.run(1,inCall?t.snapshot():"idle\t\t"+flags+(addingTo==null?"":"a")+"\n"+data));
  if(inCall&&visible==this){showWait(t);CallRecorder.automatic(this,t);}
 }
 void message(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 boolean emergency(String number){
  if(number==null||number.isEmpty())return false;
  number=number.split("[,;]",2)[0];
  try{return getSystemService(android.telephony.TelephonyManager.class).isEmergencyNumber(number);}
  catch(RuntimeException e){
   try{return android.telephony.PhoneNumberUtils.isLocalEmergencyNumber(this,number);}
   catch(RuntimeException unavailable){return false;}
  }
 }
 static Intent systemDial(String pkg,Uri tel){
  return new Intent(Intent.ACTION_DIAL,tel).setPackage(pkg);
 }
 void emergencyFallback(TelecomManager tm,Uri tel){
  String pkg=tm.getSystemDialerPackage();
  if(pkg!=null&&!pkg.isBlank()&&!pkg.equals(getPackageName())){
   try{startActivity(systemDial(pkg,tel));return;}catch(RuntimeException ignored){}
  }
  message("Call not placed. Use Emergency on the lock screen.");
 }
 void settings(){
  if(ui.active||settingsPage!=null)return;
  settingsPage=new SettingsPage(this);
  settingsPage.setOnDismissListener(d->{if(settingsPage==d)settingsPage=null;});
  settingsPage.show();
 }
 void pickOutput(Telecom t,List<AudioOutputs.Output> outputs){
  long callId=t.id;
  List<ActionSheet.Option> options=new ArrayList<>();
  for(var output:outputs)options.add(ActionSheet.Option.of(output.title(),output.active(),()->t.route(callId,output)));
  showAudioPicker(options);
 }
 void dispatch(String e){
  try{
   String cmd=Core.event(e);
   Telecom t=Telecom.instance;
   if(cmd.isEmpty()){render();return;}
   switch(cmd){
    case "record":CallRecorder.tap(this);return;
    case "showincoming":if(t!=null){openedCallId=t.id;render();}return;
    case "returncall":finishAdd(true);return;
    case "remind":case "message":{
     if(t==null||t.primary==null||Telecom.state(t.primary)!=Call.STATE_RINGING)return;
     String number=Telecom.number(t.primary);
     if(cmd.equals("message")){
      if(number.isBlank())return;
      reply(t,number);
     }else{
      long when=System.currentTimeMillis()+3600000;
      startActivity(new Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI)
       .putExtra(CalendarContract.Events.TITLE,"Call back "+t.name())
       .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,when)
       .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,when+900000));
     }
     return;
    }
    case "voicemail":
     if(!role()){dispatch("role");return;}
     if(!granted(CALL_PHONE)){requestPermissions(new String[]{CALL_PHONE},4);return;}
     try{getSystemService(TelecomManager.class).placeCall(Uri.fromParts("voicemail","",null),new Bundle());}
     catch(RuntimeException ex){message("Voicemail unavailable on this SIM.");}
     return;
    case "role": requestDefaultDialer();return;
    case "alerts": if(!granted(POST_NOTIFICATIONS))requestPermissions(new String[]{POST_NOTIFICATIONS},2);
      else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));return;
    case "full":startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:"+getPackageName())));return;
    case "perm:p":case "perm:r":requestPermissions(new String[]{cmd.endsWith("p")?READ_CONTACTS:READ_CALL_LOG},3);return;
    case "add":editContact("","",ui.digits);return;
    case "more":{
     if(t==null||t.primary==null)return;
     Call selected=t.primary;
     List<ActionSheet.Option> options=new ArrayList<>();
     String key=CallFilter.key(this,Telecom.number(selected));
     if(!key.isEmpty())options.add(ActionSheet.Option.of("Call Notes",()->NumberTools.notes(this,key)));
     if(!selected.getChildren().isEmpty())options.add(ActionSheet.Option.of("Participants",()->Participants.show(this,t,selected)));
     if(VideoSession.supported(selected))options.add(ActionSheet.Option.of("Video",()->VideoSession.start(this,selected)));
     if(selected.isRttActive()||selected.getDetails().can(Call.Details.CAPABILITY_REMOTE_PARTY_SUPPORTS_RTT))
      options.add(ActionSheet.Option.of("Real-time Text",()->TextCall.show(this,selected)));
     if(t.canAdd())options.add(ActionSheet.Option.of("Add Call",()->beginAdd(t,selected)));
     Call other=t.held();
     if(t.canSwap())options.add(ActionSheet.Option.of("Swap",()->{if(t.primary==selected&&t.held()==other)t.act("swap");}));
     if(!selected.getConferenceableCalls().isEmpty()||selected.getDetails().can(Call.Details.CAPABILITY_MERGE_CONFERENCE))
      options.add(ActionSheet.Option.of("Merge",()->{if(t.primary==selected)t.act("merge");}));
     options.add(ActionSheet.Option.of("Minimize call",()->{if(t.primary==selected)moveTaskToBack(true);}));
     var details=selected.getDetails();
     String title=t.name();
     if(details.getHandlePresentation()==TelecomManager.PRESENTATION_ALLOWED&&details.getHandle()!=null){
      String n=details.getHandle().getSchemeSpecificPart();
      if(!title.equals(n))title+="\n"+n;
     }
     showSheet(new ActionSheet(this,title,null,options));return;
    }
    case "audio":{
     if(t==null||t.primary==null)return;
     long callId=t.id;
     var outputs=t.outputs();
     var other=AudioOutputs.alternative(outputs);
     if(other!=null){t.route(callId,other);return;}
     pickOutput(t,outputs);return;
    }
    case "sim":
     if(t==null||t.primary==null)return;
     Call call=t.primary;
     Bundle extras=call.getDetails().getIntentExtras();
     ArrayList<PhoneAccountHandle> accounts=extras==null?null:extras.getParcelableArrayList(Call.AVAILABLE_PHONE_ACCOUNTS,PhoneAccountHandle.class);
     if(accounts==null||accounts.isEmpty()){message("No available lines");return;}
     List<ActionSheet.Option> simOpts=new ArrayList<>();
     for(int i=0;i<accounts.size();i++){
      PhoneAccountHandle handle=accounts.get(i);
      simOpts.add(ActionSheet.Option.of(Lines.label(this,handle,i),()->{if(t.primary==call)call.phoneAccountSelected(handle,false);}));
     }
     showSheet(new ActionSheet(this,"Choose line",null,simOpts));return;
   }
   if(cmd.startsWith("call:")){
    String n=cmd.substring(5);
    Uri tel=Uri.fromParts("tel",n,null);
    var tm=getSystemService(TelecomManager.class);
    if(emergency(n)){
     if(!role()||!granted(CALL_PHONE)){emergencyFallback(tm,tel);return;}
     try{tm.placeCall(tel,new Bundle());}
     catch(RuntimeException unavailable){emergencyFallback(tm,tel);return;}
     finishAdd(false);Core.event("clear");render();return;
    }
    if(!role()){dispatch("role");return;}
    if(!granted(CALL_PHONE)){requestPermissions(new String[]{CALL_PHONE},4);return;}
    if(addingTo!=null&&(t==null||t.primary!=addingTo||!t.canAdd())){
     finishAdd(true);message("Another call is unavailable now.");return;
    }
    CallPosters.request(this,n);
    tm.placeCall(tel,Lines.options(this,n));
    finishAdd(false);
    Core.event("placed:"+n);render();
   }else if(t!=null)t.act(cmd);
  }catch(RuntimeException ex){message("Action unavailable. Check phone permissions and SIM status.");}
 }
 static boolean minimizeKey(SharedPreferences prefs,int code){
  return switch(code){
   case KeyEvent.KEYCODE_VOLUME_UP -> prefs.getBoolean("minimizeUp",false);
   case KeyEvent.KEYCODE_VOLUME_DOWN -> prefs.getBoolean("minimizeDown",true);
   case KeyEvent.KEYCODE_VOLUME_MUTE -> true;
   case KeyEvent.KEYCODE_UNKNOWN -> prefs.getBoolean("minimizeSystem",true);
   default -> false;
  };
 }
 void silenceIncoming(Telecom service,Call call,boolean minimize){
  if(service==null||service!=Telecom.instance||call==null||service.primary!=call||Telecom.state(call)!=Call.STATE_RINGING)return;
  if(service.silence(minimize)){
   if(!moveTaskToBack(true))finish();
  }else if(minimize)message("Allow incoming call notifications to minimize calls.");
 }
 @Override public boolean dispatchKeyEvent(android.view.KeyEvent event){
  int code=event.getKeyCode();
  if(code==android.view.KeyEvent.KEYCODE_VOLUME_UP||
      code==android.view.KeyEvent.KEYCODE_VOLUME_DOWN||
      code==android.view.KeyEvent.KEYCODE_VOLUME_MUTE){
   Telecom t=Telecom.instance;
   if(t!=null&&t.primary!=null&&Telecom.state(t.primary)==Call.STATE_RINGING){
    if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)
     t.applySilence(code);
    return true;
   }
  }
  return super.dispatchKeyEvent(event);
 }
}
