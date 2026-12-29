package dev.ad.phone;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.CommonDataKinds;
import android.util.Log;
import java.util.*;

// Separate APK, no device permissions. Never writes the phone's contacts or call log.
public class DeviceChecks extends Phone {
 static final String TAG="AdPhoneChecks";
 boolean started;
 static void check(boolean ok,String what){
  if(!ok)throw new AssertionError(what);
 }
 static class Fixture extends ContentProvider {
  Map<Long,String> data=new HashMap<>(Map.of(1L,"Alex",2L,"5550100",3L,"5550199"));
  public int update(Uri uri,ContentValues values,String selection,String[] args){
   check((Data.DATA_VERSION+"=?").equals(selection)&&args[0].equals("7"),"version guard");
   data.put(ContentUris.parseId(uri),values.getAsString(Data.DATA1));return 1;
  }
  public boolean onCreate(){return true;}
  public String getType(Uri u){return null;}
  public int delete(Uri u,String s,String[] a){throw new AssertionError();}
  public Uri insert(Uri u,ContentValues v){throw new AssertionError("unexpected insert");}
  public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 }
 static void contacts() throws Exception {
  String mime=CommonDataKinds.Phone.CONTENT_ITEM_TYPE;
  var name=new ContactEdit.Field(1,1,"Alex",7,false,CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE);
  var first=new ContactEdit.Field(2,1,"5550100",7,false,mime);
  var second=new ContactEdit.Field(3,1,"555-0199",7,false,mime);
  var locked=new ContactEdit.Field(4,2,"555-0199",7,true,mime);
  var people=ContactLists.people("C\tAlex\t5550100\t0\t5550100\tone\nC\tAlex\t5550123\t0\t5550123\tone\nR\tAlex\t5550128\t1\tToday\t3");
  check(people.size()==1&&people.get(0).vcard().lines().filter(s->s.startsWith("TEL")).count()==2,"bulk vCards");
  people.add(new ContactLists.Person("two","Sam",List.of("555-0100","5550129")));
  check(Duplicates.find(people).size()==1,"duplicate across contact records");
  Log.i(TAG,"PASS contact grouping, multi-number vCard and duplicate detection");
  var store=new Fixture();
  var entry=ContactEdit.select(List.of(name),List.of(first,second),"5550199");
  for(var op:ContactEdit.changes(entry,"Sam","5550188"))op.apply(store,new ContentProviderResult[0],0);
  check(store.data.equals(Map.of(1L,"Sam",2L,"5550100",3L,"5550188")),"second phone only");
  for(var rows:List.of(List.of(first,locked),List.of(first),List.of(second,second))){
   try{ContactEdit.select(List.of(name),rows,"5550199");throw new AssertionError("unsafe edit");}
   catch(IllegalStateException expected){}
  }
  for(var extra:ContactEdit.extras){
   check(ContactEdit.extraChange(null,extra,null,"value").isInsert(),"new contact detail");
   check(ContactEdit.extraChange(entry,extra,null,"value").isInsert(),"additional detail");
  }
  check(ContactEdit.changes(null,"Sam","5550188").size()==3,"explicit new contact");
  Log.i(TAG,"PASS selected phone, version guard, read-only, missing, ambiguous and new contact");
 }
 java.lang.ref.WeakReference<android.view.View> detached(){
  var view=new android.view.View(this);
  view.setTag("key");
  Motion.liquidPill(view,40f,false);
  check(Motion.scaleSpring(view)==Motion.scaleSpring(view)&&"key".equals(view.getTag()),"view springs");
  return new java.lang.ref.WeakReference<>(view);
 }
 void animations(){
  var ref=detached();
  for(int i=0;i<5&&!ref.refersTo(null);i++)System.gc();
  check(ref.refersTo(null),"retained animation view");
  Log.i(TAG,"PASS detached animation view collected, existing keypad tag preserved");
 }
 void recents(){
  String rows=Core.run(1,"idle\t\tdnfrp\nR\tOne\t*123#\t1\tNow\t1\nR\tTwo\t123\t1\tNow\t2\nR\tTwo\t1-23\t2\tNow\t3\nR\tPrivate\t\t1\tNow\t4\nR\tPrivate\t\t1\tNow\t5");
  var ids=rows.lines().filter(l->l.startsWith("person\t")).map(l->l.substring(l.lastIndexOf('\t')+1)).collect(java.util.stream.Collectors.toList());
  check(ids.equals(List.of("1","2,3","4","5")),"grouped delete IDs");
  Log.i(TAG,"PASS Recents delete IDs keep service codes and private callers separate");
 }
 void incoming(){
  var share=new ActionSheet(this,"Share",null,List.of(ActionSheet.Option.of("Text",()->{})));
  showSheet(share);
  syncSheet(0,false);
  check(share.isShowing(),"sheet retained on normal render");
  syncSheet(17,true);
  check(!share.isShowing()&&sheet==null,"incoming sheet dismissed");
  var audio=new ActionSheet(this,"Audio",null,List.of());
  showSheet(audio);
  sheetCallId=17;
  syncSheet(18,false);
  check(!audio.isShowing(),"old call sheet dismissed");
  Log.i(TAG,"PASS incoming and changed call clear stale action sheets");
 }
 void audio(){
  int[] failures={0};
  var receiver=Telecom.endpointResult(()->failures[0]++);
  receiver.onResult(null);
  check(failures[0]==0,"audio success");
  receiver.onError(new android.telecom.CallEndpointException("test",1));
  check(failures[0]==1,"audio error reported");
  showAudioPicker(List.of(ActionSheet.Option.of("Headset",()->{})));
  check(audioPicker.isShowing(),"audio picker opened");
  closeAudioPicker();
  check(audioPicker==null||!audioPicker.isShowing(),"stale devices closed");
  Log.i(TAG,"PASS audio success, error callback and picker dismissal");
 }
 void directory(){
  long older=Directory.generation.incrementAndGet(),newer=Directory.generation.incrementAndGet();
  Directory.saveCache(this,true,true,"fresh",newer);
  Directory.saveCache(this,true,true,"stale",older);
  check(Directory.loadCache(this,true,true).equals("fresh"),"cache generation");
  Directory.cached=null;
  check(Directory.loadCache(this,true,false).isEmpty(),"permission mismatch");
  check(Directory.loadCache(this,true,true).equals("fresh"),"disk cache generation");
  Log.i(TAG,"PASS stale cache rejected in memory and on disk, permission isolation");
 }
 void alphabet(){
  var bar=new IndexBar(this,0xff000000,10);
  bar.layout(0,0,48,1096);
  String[] rows={"alpha\tA","Ann","Amy","Ava","alpha\tD","Dan","alpha\tZ","Zac","Zoe"};
  bar.index(rows,0,rows.length);
  int[] position={-1};
  bar.listener=new IndexBar.Listener(){
   public void onScrub(char letter,int pos,float y){
    check(pos>=position[0]&&pos<rows.length,"backward scrub at "+letter);
    position[0]=pos;
   }
   public void onRelease(){}
  };
  for(int y=0;y<=1096;y+=4){
   var e=android.view.MotionEvent.obtain(0,y,y==0?0:2,20,y,0);
   bar.onTouchEvent(e);
   e.recycle();
  }
  check(position[0]==rows.length-1,"final letter");
  Log.i(TAG,"PASS continuous alphabet drag across empty sections to last contact");
 }
 void notifications(){
  var service=new Telecom();
  service.ringer.stop();
  Log.i(TAG,"PASS Telecom constructs before Android attaches its context");
  check(Telecom.needsCallScreen(false,true,4,false,false),"failed alert fallback");
  check(Telecom.needsCallScreen(true,false,4,false,false),"blocked alerts fallback");
  check(Telecom.needsCallScreen(true,true,2,false,false),"low priority fallback");
  check(Telecom.needsCallScreen(true,true,4,true,false),"locked fallback");
  check(!Telecom.needsCallScreen(true,true,4,false,false)&&!Telecom.needsCallScreen(true,true,4,true,true),"avoid duplicate screens");
  var pi=android.app.PendingIntent.getActivity(this,22,new Intent(this,DeviceChecks.class),android.app.PendingIntent.FLAG_IMMUTABLE);
  for(boolean full:new boolean[]{true,false}){
   var accept=android.app.PendingIntent.getActivity(this,23,new Intent(this,DeviceChecks.class),android.app.PendingIntent.FLAG_IMMUTABLE);
   var n=CallAlerts.call(this,true,full,"Alex","Incoming call",pi,pi,accept,0,"incoming",null);
   if(!full)check("Alex".equals(n.extras.getString("android.title"))&&"Accept".contentEquals(n.actions[1].title)
     &&"Decline".contentEquals(n.actions[0].title),"caller and actions");
   if(android.os.Build.VERSION.SDK_INT>=36)
    check(n.extras.getBoolean(CallAlerts.PROMOTE)&&n.hasPromotableCharacteristics(),"incoming promotion");
   check(n.actions.length>=2&&(n.fullScreenIntent!=null)==full&&n.getChannelId().equals("incoming"),"incoming actions");
  }
  var ongoing=CallAlerts.call(this,false,false,"Alex","Connected",pi,pi,null,System.currentTimeMillis()-10000,
    "ongoing",new CallAlerts.Controls(false,pi,pi,"Earpiece"));
  var muted=CallAlerts.call(this,false,false,"Alex","Connected",pi,pi,null,0,
    "ongoing",new CallAlerts.Controls(true,pi,pi,"Car"));
  check("Mute".contentEquals(ongoing.actions[0].title)&&"Unmute".contentEquals(muted.actions[0].title)
   &&"Audio".contentEquals(ongoing.actions[1].title)&&"End call".contentEquals(ongoing.actions[2].title),"live call actions");
  Log.i(TAG,"PASS caller name, accept/decline and mute/unmute, device and end actions");
  if(android.os.Build.VERSION.SDK_INT>=36)
   check(ongoing.hasPromotableCharacteristics()&&ongoing.extras.getBoolean("android.showChronometer"),"live call duration");
  check(ongoing.actions.length>=1&&ongoing.getChannelId().equals("ongoing"),"ongoing");
  Log.i(TAG,"PASS Live Alert promotion eligibility and ongoing call timer");
  var missed=CallAlerts.missed(this,2,"5550100");
  String saved=CallAlerts.identity("5550100","Alex",android.telecom.TelecomManager.PRESENTATION_ALLOWED);
  check(saved.equals("Alex · 5550100")&&CallAlerts.visibleNumber("tel:5550100").equals("5550100"),"missed caller name");
  check(CallAlerts.identity("5550100","Alex",android.telecom.TelecomManager.PRESENTATION_RESTRICTED).equals("Private number"),"restricted missed call");
  check(CallAlerts.label(this,new CallAlerts.Miss(1,1,"5550100",1,"")).equals("5550100"),"no contacts permission fallback");
  check(CallAlerts.pending(true,false,20,10,false)&&!CallAlerts.pending(true,false,10,20,false)
   &&!CallAlerts.pending(true,true,20,10,false)&&!CallAlerts.pending(false,false,20,10,false)
   &&!CallAlerts.pending(true,false,20,10,true),"only fresh unaddressed missed calls");
  Log.i(TAG,"PASS latest missed call excludes old, dismissed, read and returned calls");
  var grouped=CallAlerts.missed(this,2,saved+"\n5550199");
  check(saved.contentEquals(grouped.extras.getCharSequence("android.title"))&&grouped.extras.getCharSequence("android.bigText").toString().contains("5550199"),"multiple missed callers");
  Log.i(TAG,"PASS missed caller names, grouping, privacy and permission fallback");
  check(missed.number==2&&missed.contentIntent!=null&&missed.deleteIntent!=null,"missed");
  Log.i(TAG,"PASS incoming with and without full screen, ongoing and missed call notifications");
 }
 void hold(){
  int cap=android.telecom.Call.Details.CAPABILITY_HOLD;
  check(Telecom.canToggle(4,cap)&&Telecom.canToggle(3,cap),"hold and resume");
  check(!Telecom.canToggle(2,cap)&&!Telecom.canToggle(4,0),"unsupported hold");
  Log.i(TAG,"PASS hold and resume capability gates");
 }
 void callerId(){
  check(CallerDirectory.endpoint(this).isBlank()&&!CallerDirectory.valid("http://directory.example")&&
   !CallerDirectory.valid("https://user@directory.example")&&CallerDirectory.valid("https://directory.example/check"),"private default");
  try{check(CallerDirectory.parse("{\"spam\":true}").equals("Possible spam"),"directory label");}
  catch(Exception e){throw new AssertionError(e);}
  String number="+91 98765-43210",key=CallerNames.key(number,false);
  check(key.equals("+919876543210")&&key.equals(CallerNames.key("09876543210",true))
    &&key.equals(CallerNames.key("00919876543210",false)),"Indian number variants");
  for(String n:List.of("","112","*123#","+19876543210","9876543210;22","9876543210,5","Private number"))
   check(CallerNames.key(n,true).isEmpty(),"reject private, short or foreign number");
  check(CallerNames.key("9876543210",false).isEmpty(),"foreign local number");
  check(CallerNames.clean("Unknown caller").isEmpty()&&CallerNames.clean("9876543210").isEmpty(),"empty identity");
  String name=CallerNames.clean("  रीना|Smith\n  ");
  check(name.equals("रीना Smith"),"safe network display");
  var prefs=CallerNames.prefs(this);
  prefs.edit().clear().apply();
  long now=System.currentTimeMillis();
  CallerNames.remember(prefs,key,name,now);
  String found=CallerNames.cached(prefs,CallerNames.key("9876543210",true),now+1);
  check(found.equals(name)&&CallerNames.cached(prefs,key,now+CallerNames.TTL).isEmpty(),"name expiration");
  check(CallerNames.recent("Saved","",number,found).equals("Saved")&&
   CallerNames.recent(null,"",number,found).equals(name),"contact precedence and Recents");
  prefs.edit().clear().apply();
  Log.i(TAG,"PASS Indian caller names, saved contact priority, privacy and expiry");
  check(ContactDetails.lookupUri(key).toString().equals("https://www.tellows.in/num/%2B919876543210"),"lookup URL");
  try{ContactDetails.lookupUri("112");throw new AssertionError("short code accepted");}
  catch(IllegalArgumentException expected){}
  var detail=new ContactDetails(this,new String[]{"person",key,key,"Today",""});
  detail.confirmLookup(key);
  var prompts=new ArrayList<android.view.View>();
  sheet.sheet.findViewsWithText(prompts,key,android.view.View.FIND_VIEWS_WITH_TEXT);
  check(sheet.isShowing()&&prompts.size()==1,"confirm exact number before lookup");
  sheet.dismiss();
  Log.i(TAG,"PASS manual lookup URL, confirmation and short code exclusion, browser unopened");
 }
 void callWaiting(){
  ui.show(Core.run(1,"Connected\tAlex\th\t"));
  var recordButtons=new java.util.ArrayList<android.view.View>();
  ui.root.findViewsWithText(recordButtons,"Record",android.view.View.FIND_VIEWS_WITH_TEXT);
  check(recordButtons.size()==1&&recordButtons.get(0).isClickable(),"in-call Record button");
  check(!CallRecorder.current()&&!CallRecorder.active(),"no capture without call");
  var notice=CallRecorder.notice(this,42);
  check(notice.actions.length==1&&notice.actions[0].title.toString().equals("Stop recording")
   &&notice.contentIntent!=null&&notice.getChannelId().equals("recording"),"background recording stop action");
  Log.i(TAG,"PASS Record button on connected screen, microphone inactive");
  ui.show(Core.run(1,"Incoming call\tAlex\t\t"));
  var slider=new ArrayList<android.view.View>();
  ui.root.findViewsWithText(slider,"slide to answer",android.view.View.FIND_VIEWS_WITH_TEXT);
  check(slider.size()==1,"single incoming call slider");
  find(ui.root,"Silence");
  Log.i(TAG,"PASS incoming call slider in full-screen dialer");
  check(!Telecom.readyToAnswer(4,false)&&Telecom.readyToAnswer(3,false),"wait for hold");
  check(!Telecom.readyToAnswer(3,true)&&!Telecom.readyToAnswer(10,true)&&Telecom.readyToAnswer(7,true),"wait for disconnect");
  String view=Core.run(1,"Incoming call\tAlex\thold\tSam");
  check(view.contains("waiting\thold\tSam"),"waiting caller identity");
  ui.show(view);
  var controls=new ArrayList<android.view.View>();
  for(String label:List.of("Hold & Accept","End & Accept","Decline")){
   controls.clear();
   ui.root.findViewsWithText(controls,label,android.view.View.FIND_VIEWS_WITH_TEXT);
   check(!controls.isEmpty(),"missing "+label);
  }
  Log.i(TAG,"PASS waiting call options and hold/disconnect confirmation");
 }
 void emergencyCheck(){
  var uri=Uri.fromParts("tel","5550100",null);
  Intent intent=systemDial("test.system.dialer",uri);
  check(Intent.ACTION_DIAL.equals(intent.getAction())&&"test.system.dialer".equals(intent.getPackage())&&uri.equals(intent.getData()),"explicit dial only");
  check(Core.event("prefill:5550100").isEmpty(),"no implicit dialing");
  Core.event("clear");
  Log.i(TAG,"PASS emergency fallback intent construction only, no call placed");
 }
 void defaultRing(){
  var prefs=RingSettings.prefs(this);
  prefs.edit().clear().apply();
  var system=android.provider.Settings.System.DEFAULT_RINGTONE_URI;
  check(RingSettings.resolve(this,RingSettings.DEFAULT).equals(system),"default ringtone");
  String id=RingSettings.channel(this,system);
  var channel=getSystemService(android.app.NotificationManager.class).getNotificationChannel(id);
  check(channel!=null,"missing ring channel");
  if(channel.getAudioAttributes()==null){
   // Some ColorOS builds omit sound details from the permission-free test APK.
   Log.w(TAG,"VERIFY ringtone sound and usage in dumpsys notification for "+id);
   return;
  }
  check(channel.getSound()!=null&&channel.getAudioAttributes().getUsage()==android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE,"ring channel");
  Log.i(TAG,"PASS default ringtone channel, no playback");
 }
 void perNumberRing(){
  var prefs=RingSettings.prefs(this);
  String first=RingSettings.numberKey(this,"+1 (202) 555-0101"),second=RingSettings.numberKey(this,"+12025550102");
  check(first.equals(RingSettings.numberKey(this,"+12025550101"))&&!first.equals(second),"ringtone identity");
  prefs.edit().putString("default","content://test/base").putString(first,"content://test/mobile").apply();
  check(RingSettings.resolve(this,first).getPath().equals("/mobile")&&RingSettings.resolve(this,second).getPath().equals("/base"),"per-number override");
  prefs.edit().remove(first).apply();
  check(RingSettings.resolve(this,first).getPath().equals("/base"),"inherit app default");
  prefs.edit().clear().apply();
  Log.i(TAG,"PASS separate ringtone keys, normalized numbers, default inheritance and reset");
 }
 void poster() throws Exception {
  if(Arrays.asList(getAssets().list("")).contains("astronaut.png")){
   try(var stream=getAssets().open("astronaut.png")){
    long start=android.os.SystemClock.elapsedRealtime();
    var maskAI=Posters.segment(this,android.graphics.BitmapFactory.decodeStream(stream));
    int head=android.graphics.Color.alpha(maskAI.getPixel(112,56));
    int corner=android.graphics.Color.alpha(maskAI.getPixel(240,20));
    Log.i(TAG,"Portrait head="+head+" background="+corner+" timeMs="+(android.os.SystemClock.elapsedRealtime()-start));
    check(head>180&&corner<80,"person segmentation");
    var portrait=new PosterArt("Alexander",true);
    var black=android.graphics.Bitmap.createBitmap(256,256,android.graphics.Bitmap.Config.ARGB_8888);
    black.eraseColor(android.graphics.Color.BLACK);
    var frame=android.graphics.Bitmap.createBitmap(300,620,android.graphics.Bitmap.Config.ARGB_8888);
    portrait.setBounds(0,0,300,620);
    portrait.update(new Posters.Photo(black,maskAI));
    portrait.draw(new android.graphics.Canvas(frame));
    int visible=0,hidden=0;
    for(int y=0;y<220;y++)for(int x=0;x<300;x++)if((frame.getPixel(x,y)&255)>180)visible++;
    portrait.depth=false;
    portrait.draw(new android.graphics.Canvas(frame));
    for(int y=0;y<220;y++)for(int x=0;x<300;x++)if((frame.getPixel(x,y)&255)>180)hidden++;
    check(visible>300&&hidden-visible>50,"portrait overlaps a readable caller name");
   }
  }
  var b=android.graphics.Bitmap.createBitmap(320,480,android.graphics.Bitmap.Config.ARGB_8888);
  var mask=android.graphics.Bitmap.createBitmap(32,32,android.graphics.Bitmap.Config.ARGB_8888);
  var photo=new Posters.Photo(b,mask);
  CallPosters.remember(this,"555-0100","sample",photo);
  var pending=CallPosters.request(this,"5550100");
  check(pending.isDone()&&pending==CallPosters.request(this,"555 0100"),"reuse warmed call photo");
  var art=new PosterArt("Alex",false,true,true);
  art.apply(pending.join());
  check(art.photo==photo&&!art.loading,"poster available before first render");
  CallPosters.clear();
  Log.i(TAG,"PASS immediate first-frame contact poster and shared lookup");
  var studio=new PosterStudio(this,"sample","Alex",photo,true);
  studio.preview.layout(0,0,200,420);
  studio.move(2,100,210,0,0);
  check(studio.crop().zoom()==2,"zoom");
  var down=android.view.MotionEvent.obtain(0,0,0,80,130,0);
  var drag=android.view.MotionEvent.obtain(0,16,2,120,180,0);
  studio.preview.dispatchTouchEvent(down);studio.preview.dispatchTouchEvent(drag);
  down.recycle();drag.recycle();
  var crop=studio.crop();
  check(crop.cx()<.5f&&crop.cy()<.5f,"pan");
  for(int y=0;y<480;y++)for(int x=0;x<320;x++)
   b.setPixel(x,y,android.graphics.Color.rgb(x%256,y%256,(x+y)%256));
  var screen=studio.callPreview();
  var sliderLabels=new java.util.ArrayList<android.view.View>();
  screen.findViewsWithText(sliderLabels,"slide to answer",android.view.View.FIND_VIEWS_WITH_TEXT);
  check(sliderLabels.size()==1&&!find(screen,"Silence").isClickable(),"inert incoming preview");
  var expected=new PosterArt("Alex",true,true,false);
  expected.apply(CallPosters.result(this,"sample",photo.frame(crop)));
  var actual=screen.getBackground();
  expected.setBounds(0,0,632,1390);
  actual.setBounds(expected.getBounds());
  var live=android.graphics.Bitmap.createBitmap(632,1390,android.graphics.Bitmap.Config.ARGB_8888);
  var draft=android.graphics.Bitmap.createBitmap(632,1390,android.graphics.Bitmap.Config.ARGB_8888);
  expected.draw(new android.graphics.Canvas(live));
  actual.draw(new android.graphics.Canvas(draft));
  check(live.sameAs(draft),"incoming preview matches panned and zoomed call poster");
  var edge=crop.move(b,200,420,10,100,210,5000,-5000);
  check(edge.zoom()==5&&edge.bounds(b,200,420).contains(0,0,200,420),"coverage");
  studio.art.setBounds(0,0,200,420);
  studio.art.draw(new android.graphics.Canvas(android.graphics.Bitmap.createBitmap(200,420,android.graphics.Bitmap.Config.ARGB_8888)));
  Posters.save(this,"sample",photo);
  Posters.saveMasks(this,"sample",mask,mask);
  PosterCrop.write(this,"sample",crop);
  var loaded=Posters.read(this,"sample");
  check(loaded.crop().equals(crop)&&loaded.image().getWidth()==320&&loaded.isHybrid(),"frame and depth persistence");
  studio.apply(null);
  check(studio.crop().equals(PosterCrop.CENTER),"poster reset");
  Log.i(TAG,"PASS zoom, drag, crop bounds, mask rendering, persisted framing and reset");
 }
 void providerColumns(){
  var c=new android.database.MatrixCursor(new String[]{Data._ID,Data.MIMETYPE,Data.DATA1,Data.DATA_VERSION,Data.RAW_CONTACT_ID});
  c.addRow(new Object[]{1,CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE,"Alex",7,5});
  for(int id:new int[]{2,3})c.addRow(new Object[]{id,CommonDataKinds.Phone.CONTENT_ITEM_TYPE,"5550100",7,5});
  var entry=ContactEdit.readRows(c,"555-0100",3);
  check(entry.phone().id()==3&&entry.name().id()==1,"selected provider phone row");
  c.moveToPosition(-1);
  try{ContactEdit.readRows(c,"5550100",4);throw new AssertionError("stale row");}
  catch(IllegalStateException expected){}
  c.close();
  Log.i(TAG,"PASS ColorOS contact projection and explicit row selection");
 }
 void outputDevices(){
  var ear=new android.telecom.CallEndpoint("Phone",1,new android.os.ParcelUuid(UUID.randomUUID()));
  var speaker=new android.telecom.CallEndpoint("Speaker",4,new android.os.ParcelUuid(UUID.randomUUID()));
  var car=new android.telecom.CallEndpoint("Car Audio",2,new android.os.ParcelUuid(UUID.randomUUID()));
  var buds=new android.telecom.CallEndpoint("OnePlus Buds",2,new android.os.ParcelUuid(UUID.randomUUID()));
  var pair=List.of(ear,speaker);
  check(AudioOutputs.alternative(AudioOutputs.list(pair,ear,null)).endpoint()==speaker,"speaker switch");
  check(AudioOutputs.alternative(AudioOutputs.list(pair,speaker,null)).endpoint()==ear,"earpiece switch");
  check(AudioOutputs.alternative(AudioOutputs.list(pair,null,null))==null,"no guessed route");
  var all=List.of(ear,speaker,car,buds);
  check(AudioOutputs.alternative(AudioOutputs.list(all,car,null))==null,"picker with multiple devices");
  check(AudioOutputs.current(AudioOutputs.list(all,car,null))==AudioOutputs.Kind.CAR,"car");
  check(AudioOutputs.current(AudioOutputs.list(all,buds,null))==AudioOutputs.Kind.HEADSET,"earbuds");
  var legacy=AudioOutputs.list(List.of(),null,new android.telecom.CallAudioState(false,4,12));
  check(AudioOutputs.current(legacy)==AudioOutputs.Kind.HEADSET&&AudioOutputs.alternative(legacy).kind()==AudioOutputs.Kind.SPEAKER,"wired fallback");
  Log.i(TAG,"PASS two-way audio toggle, multi-device picker, car, earbuds and wired routes");
 }
 void ended(){
  long start=Telecom.elapsedAtConnect(120000,93000,57000);
  check(CallAlerts.talkTime(93000-start).equals("01:03"),"connected duration");
  check(CallAlerts.talkTime(3661000).equals("1:01:01")&&CallAlerts.talkTime(0).equals("00:00"),"time format");
  var alert=CallAlerts.ended(this,"01:03");
  check(alert.getTimeoutAfter()==CallAlerts.END_MS&&alert.extras.getString("android.title").contains("01:03"),"end duration and timeout");
  if(android.os.Build.VERSION.SDK_INT>=36)check(alert.hasPromotableCharacteristics(),"call ended promotion");
  var background=ui.root.getBackground();
  check(Telecom.failure(new android.telecom.DisconnectCause(android.telecom.DisconnectCause.BUSY)).equals("Line busy"),"busy cause");
  callEnded("Call ended · 01:03");
  check(ui.root.getChildCount()==0&&ui.root.getBackground()==background&&background instanceof PosterArt art
   &&"Call ended · 01:03".equals(art.ended),"inline end status on original poster");
  Log.i(TAG,"PASS call ended display, elapsed duration and one-second Live Alert");
 }
 android.view.View find(android.view.View root,String text){
  var views=new ArrayList<android.view.View>();
  root.findViewsWithText(views,text,android.view.View.FIND_VIEWS_WITH_TEXT);
  for(var v:views)if(v instanceof android.widget.TextView t&&text.contentEquals(t.getText()))return v;
  throw new AssertionError("Missing "+text);
 }
 String simulatedAction;
 @Override void dispatch(String action){
  if(action.startsWith("call:")||action.equals("voicemail")||action.equals("dial")){
   simulatedAction=action;return;
  }
  if(action.equals("key:,")||action.equals("key:;")){
   Core.event(action);ui.show(Core.run(1,"idle\t\tdnfrp\n"));return;
  }
  super.dispatch(action);
 }
 void settingsFeatures(){
  ui.show(Core.run(1,"idle\t\tdnfrp\n"));
  var prefs=CallFilter.prefs(this);prefs.edit().clear().commit();
  try{
   var json=PreferencesFile.export(this);
   check(!json.has("autoRecord")&&!json.has("autoAnswer"),"no sensitive flags exported");
   PreferencesFile.validate(this,json).apply();
   try{PreferencesFile.validate(this,json.put("edgeColor",-1));throw new AssertionError("invalid backup");}
   catch(org.json.JSONException expected){}
   Log.i(TAG,"PASS settings backup round trip, privacy exclusions and invalid color");
  }catch(org.json.JSONException e){throw new AssertionError(e);}
  var s=new SettingsPage(this);
  s.show();
  for(String title:List.of("Operator Settings","Speed Dial","Answer & End Calls","Call Recording","Block & Filter","Blocklist","Allowlist","Blocked History","Prefixes","Appearance","History","Privacy","Recordings","Settings")){
   s.navigate(title);
   var labels=new ArrayList<android.view.View>();
   s.page.findViewsWithText(labels,title,android.view.View.FIND_VIEWS_WITH_TEXT);
   long exact=labels.stream().filter(v->v instanceof android.widget.TextView t&&title.contentEquals(t.getText())).count();
   check(exact==1&&title.contentEquals(s.heading.getText())&&s.heading.isAccessibilityHeading(),"single toolbar title for "+title);
  }
  Log.i(TAG,"PASS single toolbar title on all settings pages");
  for(String title:List.of("Mobile Network","Speed Dial","Block & Filter","Answer & End Calls","Call Recording","Operator Settings","Flash on incoming calls","Edge lighting"))find(s.body,title);
  s.navigate("Operator Settings");find(s.body,"Roaming");find(s.body,"Call Settings");find(s.body,"Voicemail");
  Log.i(TAG,"PASS settings and SIM, carrier and roaming navigation");
  var formatted=new android.widget.EditText(this);
  for(String raw:List.of("+919876543210","*123#","123,4;56")){
   formatted.setText(raw);Ui.styleDigits(formatted);check(raw.contentEquals(formatted.getText()),"display-only grouping");
  }
  Log.i(TAG,"PASS visual grouping preserves phone numbers, service codes and post-dial digits");
  SpeedDial.assign(this,2,"Alex","5550100");
  s.navigate("Speed Dial");find(s.body,"Alex");find(s.body,"Voicemail");
  check(SpeedDial.number(this,2).equals("5550100"),"saved speed number");
  Core.event("prefill:");ui.show(Core.run(1,"idle\t\tdnfrp\n"));
  ((android.view.View)find(ui.currentPage,"2").getParent()).performLongClick();
  check("call:5550100".equals(simulatedAction),"speed dial long press");
  ((android.view.View)find(ui.currentPage,"1").getParent()).performLongClick();
  check("voicemail".equals(simulatedAction),"voicemail long press");
  Core.event("prefill:5550100");ui.show(Core.run(1,"idle\t\tdnfrp\n"));
  ((android.view.View)find(ui.currentPage,"✱").getParent()).performLongClick();
  check(ui.digits.equals("5550100,"),"pause long press");
  ((android.view.View)find(ui.currentPage,"#").getParent()).performLongClick();
  check(ui.digits.equals("5550100,;"),"wait long press");
  Core.event("clear");Core.event("tab:0");ui.show(Core.run(1,"idle\t\tdnfrp\n"));
  Log.i(TAG,"PASS keypad long-press assignment, voicemail, pause and wait with intercepted dispatch");
  SpeedDial.assign(this,2,"","");
  check(SpeedDial.number(this,2).isBlank(),"clear speed number");
  Log.i(TAG,"PASS speed dial grid, storage and removal");
  s.navigate("Answer & End Calls");
  find(s.body,"Volume Up");find(s.body,"Volume Down");
  find(s.body,"Silence only");find(s.body,"Silence & minimize");
  int up=android.view.KeyEvent.KEYCODE_VOLUME_UP,down=android.view.KeyEvent.KEYCODE_VOLUME_DOWN;
  try{
   android.telecom.InCallService.class.getMethod("onSilenceRinger",int.class);
   Log.i(TAG,"Key-specific Telecom silence available");
  }catch(NoSuchMethodException e){Log.i(TAG,"Key-specific Telecom silence unavailable");}
  check(Phone.minimizeKey(prefs,0)&&!Phone.minimizeKey(prefs,android.view.KeyEvent.KEYCODE_POWER),"system silence fallback");
  prefs.edit().putBoolean("minimizeSystem",false).apply();
  check(!Phone.minimizeKey(prefs,0),"system silence configurable");
  check(!Phone.minimizeKey(prefs,up)&&Phone.minimizeKey(prefs,down)&&Phone.minimizeKey(prefs,android.view.KeyEvent.KEYCODE_VOLUME_MUTE),"incoming key defaults");
  prefs.edit().putBoolean("minimizeUp",true).putBoolean("minimizeDown",false).apply();
  check(Phone.minimizeKey(prefs,up)&&!Phone.minimizeKey(prefs,down),"swapped key mappings");
  prefs.edit().remove("minimizeUp").remove("minimizeDown").apply();
  Log.i(TAG,"PASS incoming volume key defaults and swapped mappings");
  for(String label:List.of("Vibrate on answer and end","Post-call shortcuts","Vibrate each minute","Default to speaker","Auto-answer on external audio","Lift to ear to answer")){
   var control=(android.widget.Switch)find(s.body,label);
   check(!control.isChecked(),"default off "+label);control.performClick();check(control.isChecked(),label);
   control.performClick();Log.i(TAG,"PASS toggle "+label);
  }
  find(s.body,"5 seconds");find(s.body,"Power Button & Accessibility");
  check(CallPreferences.external(AudioOutputs.Kind.HEADSET)&&CallPreferences.external(AudioOutputs.Kind.CAR)
   &&!CallPreferences.external(AudioOutputs.Kind.SPEAKER)&&!CallPreferences.external(AudioOutputs.Kind.EAR),"hands-free gating");
  check(EarGesture.ready(true,true,true,600)&&!EarGesture.ready(false,true,true,600)&&!EarGesture.ready(true,true,true,2300),"lift timing");
  Log.i(TAG,"PASS answer route, delay and proximity guards");
  s.editReply(0);
  check(sheet!=null&&sheet.isShowing(),"reply editor");find(sheet.sheet,"Save");sheet.dismiss();
  Log.i(TAG,"PASS SMS editor, no message sent");
  s.navigate("Call Recording");find(s.body,"Auto-record calls");
  check(!prefs.getBoolean("autoRecord",false)&&!CallRecorder.active(),"no default recording");
  Log.i(TAG,"PASS automatic recording opt-in, no microphone use");
  s.navigate("Block & Filter");find(s.body,"Blocked Numbers");
  String key=CallFilter.key(this,"+91 98765-43210");
  check(key.equals("+919876543210")&&!CallFilter.reject(this,key,false,true),"default pass");
  CallFilter.put(this,"Blocklist",key,true);
  check(CallFilter.reject(this,key,false,false),"explicit block");
  s.navigate("Blocklist");find(s.body,key);
  prefs.edit().putBoolean("private",true).putBoolean("unsaved",true).apply();
  CallFilter.log(this,"5550100");
  check(CallFilter.list(this,"blocked_history").size()==1,"screened log");
  CallFilter.put(this,"Prefixes","+44",true);
  check(CallFilter.reject(this,"+441234567890",false,false),"prefix");
  CallFilter.put(this,"Allowlist","+441234567890",true);
  check(!CallFilter.reject(this,"+441234567890",false,false),"prefix exception");
  CallFilter.put(this,"Prefixes","+44",false);
  CallFilter.put(this,"Allowlist","+441234567890",false);
  check(CallFilter.reject(this,"",true,false)&&CallFilter.reject(this,"5550100",false,true)&&!CallFilter.reject(this,"5550100",false,false),"filter rules");
  CallFilter.put(this,"Allowlist",key,true);
  s.navigate("Allowlist");find(s.body,key);
  check(!CallFilter.reject(this,key,false,true)&&CallFilter.list(this,"Blocklist").isEmpty(),"allow override");
  Log.i(TAG,"PASS explicit blocking, private, unsaved and allowlist precedence");
  s.dismiss();
  prefs.edit().clear().putBoolean("edge",true).putInt("edgeColor",2).apply();
  ui.show(Core.run(1,"Incoming call\tAlex\t\t"));
  check(ui.root.getForeground() instanceof EdgeLight light&&light.color==EdgeLight.colors[2],"edge light color");
  ui.show(Core.run(1,"Connected\tAlex\th\t"));
  check(ui.root.getForeground()==null&&!flash.eligible(null),"clear lighting, flash guard");
  prefs.edit().clear().apply();
  Log.i(TAG,"PASS incoming edge color, cleanup and flash safety");
  var entries=RecentEditor.entries(new String[]{"person\tA\t555\tNow\t\t2\t3,4","miss\tB\t555\tNow\t\t\t8","contact\tC\t111\t\t\t\t12"});
  check(entries.size()==2&&entries.get(0).ids().equals("3,4"),"group selection");
  Log.i(TAG,"PASS bulk Recents selection excludes contacts");
  check(Directory.badges(android.provider.CallLog.Calls.FEATURES_HD_CALL|android.provider.CallLog.Calls.FEATURES_VOLTE).contains("VoLTE  HD")
   &&Directory.badges(0).isEmpty()&&Directory.badges(android.provider.CallLog.Calls.FEATURES_WIFI).contains("Wi-Fi"),"call features");
  Log.i(TAG,"PASS HD, VoLTE and Wi-Fi indicators");
 }
 void interruptedTabs(){
  String fixture="idle\t\tdnfrp\nC\tAlex\t5550000\t0\t5550000\tk\nC\tZed\t5552222\t0\t5552222\tz\nR\tJamie\t5551111\t1\tToday\t1\n";
  Core.event("tab:0");ui.show(Core.run(1,fixture));
  var previous=ui.list.getAdapter();
  int count=previous.getCount();
  Core.event("tab:1");ui.show(Core.run(1,fixture));
  check(previous.getCount()==count&&previous.getItem(count-1).toString().contains("Jamie"),"outgoing list owns its rows");
  Core.event("tab:2");ui.show(Core.run(1,fixture));
  ui.show(Core.run(1,"Incoming call\tAlex\t\t"));
  check(ui.active&&ui.contentStage==null,"incoming call replaces animated pages");
  Core.event("tab:0");
 }
 @Override void reload(){
  if(started)return;
  started=true;
  var status=new android.widget.TextView(this);
  status.setText("Running AD Phone checks…");
  status.setGravity(android.view.Gravity.CENTER);
  ui.root.addView(status,-1,-1);
  ui.root.post(()->{
   try{
    interruptedTabs();
    contacts();
    settingsFeatures();
    animations();
    recents();
    check(!deletionError(2,0).isEmpty()&&!deletionError(2,1).isEmpty()&&deletionError(2,2).isEmpty(),"call deletion outcomes");
    incoming();
    audio();
    directory();
    alphabet();
    notifications();
    hold();
    callerId();
    callWaiting();
    emergencyCheck();
    perNumberRing();
    poster();
    providerColumns();
    outputDevices();
    ended();
    ui.root.postDelayed(()->{
     try{
      check(showingEnd,"end screen vanished early");
      Log.i(TAG,"PASS incoming call interrupted tab animations");
      ui.root.postDelayed(()->{
       try{
        boolean locked=getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
        check(!showingEnd&&(locked?isFinishing():!ui.active&&ui.root.getContentDescription()==null),
          "end screen did not close, locked="+locked+" finishing="+isFinishing());
        Log.i(TAG,"PASS end screen visible at 800 ms and cleared by 1400 ms");
        defaultRing();
        Log.i(TAG,"ALL PASS");
       }catch(Throwable e){Log.e(TAG,"FAIL",e);}
       finally{finishAndRemoveTask();}
      },600);
     }catch(Throwable e){Log.e(TAG,"FAIL",e);finishAndRemoveTask();}
    },800);
   }catch(Throwable e){Log.e(TAG,"FAIL",e);finishAndRemoveTask();}
  });
 }
}
