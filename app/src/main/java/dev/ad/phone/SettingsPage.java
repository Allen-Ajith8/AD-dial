package dev.ad.phone;

import android.app.Dialog;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import java.util.List;
import java.util.function.Consumer;
import static android.Manifest.permission.BLUETOOTH_CONNECT;

final class SettingsPage extends Dialog {
 final Phone p;
 final Ui u;
 final FrameLayout page;
 final LinearLayout body;
 final ScrollView scroll;
 final TextView heading;
 String screen="Settings";
 static final String[] replies={"Can I call you later?","I’m on my way.","I can’t talk right now."};
 void editReply(int i){
  var input=new android.widget.EditText(p);input.setTextColor(u.white);
  input.setText(prefs().getString("sms"+i,replies[i]));input.setMaxLines(3);
  input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});
  input.setPadding(u.dp(16),u.dp(12),u.dp(16),u.dp(12));
  p.showSheet(new ActionSheet(p,"Edit quick reply",input,List.of(
    ActionSheet.Option.of("Save",()->{
     String value=input.getText().toString().trim();
     if(value.isEmpty()){p.message("Enter a reply.");return;}
     prefs().edit().putString("sms"+i,value).apply();rebuild();
    }),ActionSheet.Option.of("Restore default",()->{prefs().edit().remove("sms"+i).apply();rebuild();}))));
 }
 int rootScroll;
 android.content.SharedPreferences prefs(){return p.getSharedPreferences("calling",0);}
 void navigate(String next){
  if(screen.equals("Settings"))rootScroll=scroll.getScrollY();
  screen=next;
  rebuild();
  scroll.post(()->scroll.scrollTo(0,screen.equals("Settings")?rootScroll:0));
 }
 LinearLayout group(String title){
  body.addView(sectionHeader(title));
  var c=card();body.addView(c,-1,-2);return c;
 }
 void link(LinearLayout c,String label,Runnable run){
  if(c.getChildCount()>0)c.addView(divider());
  addRow(c,label,null,true,true,run);
 }
 void hint(String message){
  var v=u.label(message,13,u.grey);v.setSingleLine(false);v.setGravity(Gravity.START);
  v.setPadding(u.dp(16),u.dp(8),u.dp(14),u.dp(4));body.addView(v,-1,-2);
 }
 void system(String... actions){
  for(String action:actions)try{p.startActivity(new Intent(action));return;}
   catch(ActivityNotFoundException|SecurityException ignored){}
  p.message("These settings aren’t available on this phone.");
 }
 void volumeButton(LinearLayout card,String title,int code,String key){
  boolean minimize=Phone.minimizeKey(prefs(),code);
  if(card.getChildCount()>0)card.addView(divider());
  addRow(card,title,minimize?"Silence & minimize":"Silence only",true,true,v->
   showPopup(v,List.of(
    new PopItem("Silence only",!minimize,()->{prefs().edit().putBoolean(key,false).apply();rebuild();}),
    new PopItem("Silence & minimize",minimize,()->{prefs().edit().putBoolean(key,true).apply();rebuild();}))));
 }
 void toggle(LinearLayout c,String label,String key){
  if(c.getChildCount()>0)c.addView(divider());
  var sw=new android.widget.Switch(p);
  sw.setText(label);sw.setTextSize(16);sw.setTextColor(u.white);
  sw.setSwitchPadding(u.dp(8));sw.setPadding(u.dp(16),u.dp(10),u.dp(14),u.dp(10));
  sw.setMinHeight(u.dp(54));sw.setChecked(prefs().getBoolean(key,false)&&(!key.equals("flash")||p.granted(android.Manifest.permission.CAMERA)));
  sw.setOnCheckedChangeListener((v,on)->{
   if(on&&key.equals("flash")&&!p.granted(android.Manifest.permission.CAMERA)){
    p.requestPermissions(new String[]{android.Manifest.permission.CAMERA},RingFlash.REQUEST);return;
   }
   prefs().edit().putBoolean(key,on).apply();body.post(this::rebuild);
  });
  c.addView(sw,-1,-2);
 }
 final int touchSlop;
 boolean closing, edgeDown, dragging;
 float downX, downY, lastX, velX;
 long lastTime;

 SettingsPage(Phone phone) {
  super(phone, phone.ui.dark
    ? android.R.style.Theme_Material_NoActionBar
    : android.R.style.Theme_Material_Light_NoActionBar);
  p = phone;
  history=new History(this);
  u = p.ui;
  touchSlop = ViewConfiguration.get(p).getScaledTouchSlop();
  if (getWindow() != null) {
   getWindow().setWindowAnimations(0);
   getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  }

  page = new FrameLayout(p);
  page.setBackgroundColor(u.dark ? Color.BLACK : 0xfff2f2f7);
  page.setForceDarkAllowed(false);

  var foreground = column();
  foreground.setOnApplyWindowInsetsListener((v, w) -> {
   var in = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
   v.setPadding(in.left + u.dp(16), in.top + u.dp(6), in.right + u.dp(16), in.bottom);
   return w;
  });

  var toolbar = new LinearLayout(p);
  toolbar.setGravity(Gravity.CENTER_VERTICAL);
  var back = u.image("back", "Back", 21, u.white);
  back.setBackground(u.glass(tint()));
  Motion.attachPress(back, 0.88f, 0.78f);
  back.setOnClickListener(v -> {
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   closeAnimated();
  });
  toolbar.addView(back, u.dp(46), u.dp(46));
  heading = u.label("Settings", 18, u.white);
  heading.setTypeface(Typeface.DEFAULT_BOLD);
  heading.setAccessibilityHeading(true);
  toolbar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
  toolbar.addView(new Space(p), u.dp(46), u.dp(46));
  foreground.addView(toolbar, -1, u.dp(54));

  scroll = new ScrollView(p);
  scroll.setVerticalScrollBarEnabled(false);
  body = column();
  body.setPadding(0, u.dp(6), 0, u.dp(32));
  scroll.addView(body);
  foreground.addView(scroll, -1, -1);

  page.addView(foreground, new FrameLayout.LayoutParams(-1, -1));
  page.setAlpha(0f);
  setContentView(page);
  rebuild();
  page.post(() -> Motion.pushInRight(page, page.getWidth() > 0 ? page.getWidth() : u.dp(360)));
 }

 final History history;
 void rebuild() {
  body.removeAllViews();

  heading.setText(screen);

  if(screen.equals("History")){history.render();return;}
  if(screen.equals("Operator Settings")){
   var sim=group("SIM & NETWORK");
   link(sim,"Mobile Network",()->system(Settings.ACTION_NETWORK_OPERATOR_SETTINGS,Settings.ACTION_WIRELESS_SETTINGS));
   link(sim,"Roaming",()->system(Settings.ACTION_DATA_ROAMING_SETTINGS,Settings.ACTION_WIRELESS_SETTINGS));
   var carrier=group("CARRIER SERVICES");
   link(carrier,"Voicemail",()->system("com.android.phone.CallFeaturesSetting.ADD_VOICEMAIL","android.telecom.action.SHOW_CALL_SETTINGS"));
   link(carrier,"Call Settings",()->system("android.telecom.action.SHOW_CALL_SETTINGS",Settings.ACTION_NETWORK_OPERATOR_SETTINGS));
   hint("Open Call Settings to manage voicemail, fixed dialing, call forwarding, call barring, call waiting and outgoing caller ID. Available options depend on your SIM and operator.");
   return;
  }
  if(screen.equals("Speed Dial")){SpeedDial.grid(this);return;}
  if(screen.equals("Answer & End Calls")){
   var buttons=group("INCOMING CALLS");
   volumeButton(buttons,"Volume Up",android.view.KeyEvent.KEYCODE_VOLUME_UP,"minimizeUp");
   volumeButton(buttons,"Volume Down",android.view.KeyEvent.KEYCODE_VOLUME_DOWN,"minimizeDown");
   volumeButton(buttons,"System silence",android.view.KeyEvent.KEYCODE_UNKNOWN,"minimizeSystem");
   hint("Silence only keeps the answer slider visible. Silence & minimize moves the call to Live Alerts or the notification shade. You can still answer or decline.");
   hint("System silence applies when Android silences a call without telling AD Phone which key was pressed.");
   var gesture=group("AUTO-ANSWER");
   toggle(gesture,"Lift to ear to answer","lift");
   hint("Answers when you lift the phone to your ear on the incoming call screen. Silenced calls and calls using external audio are excluded.");
   if(android.os.Build.MANUFACTURER.equalsIgnoreCase("OnePlus")||android.os.Build.MANUFACTURER.equalsIgnoreCase("OPPO")){
    link(gesture,"Open phone settings",()->system(Settings.ACTION_SETTINGS));
    hint("For the separate system gesture, search phone settings for “Lift to ear to answer calls”.");
   }
   var sound=group("CALL FEEDBACK");
   toggle(sound,"Vibrate on answer and end","vibrate");
   toggle(sound,"Post-call shortcuts","followUp");
   toggle(sound,"Vibrate each minute","minute");
   toggle(sound,"Default to speaker","speaker");
   hint("Speaker is skipped when an external audio device is connected.");
   var headset=group("HANDS-FREE");
   toggle(headset,"Auto-answer on external audio","autoAnswer");
   headset.addView(divider());
   int delay=prefs().getInt("delay",5);
   addRow(headset,"Answer delay",delay+" seconds",true,true,v->{
    var choices=new java.util.ArrayList<PopItem>();
    for(int seconds:new int[]{3,5,10,15})choices.add(new PopItem(seconds+" seconds",seconds==delay,()->{
     prefs().edit().putInt("delay",seconds).apply();rebuild();
    }));
    showPopup(v,choices);
   });
   hint("Answers a single voice call only while Bluetooth or wired headphones are the active call audio route. Silencing the ringer cancels auto-answer.");
   var sms=group("REPLY WITH SMS");
   for(int i=0;i<replies.length;i++){
    int index=i;
    link(sms,prefs().getString("sms"+i,replies[i]),()->editReply(index));
   }
   hint("Tap Message on an incoming call to open a draft. You choose when to send.");
   var power=group("SYSTEM");
   link(power,"Power Button & Accessibility",()->system(Settings.ACTION_ACCESSIBILITY_SETTINGS));
   hint("Look for Power button ends call in Accessibility.");
   return;
  }
  if(screen.equals("Block & Filter")){
   var rules=group("INCOMING CALLS");
   toggle(rules,"Block private numbers","private");
   toggle(rules,"Block unsaved numbers","unsaved");
   if(!p.granted(android.Manifest.permission.READ_CONTACTS))
    link(rules,"Allow Contacts Access",()->p.dispatch("perm:p"));
   hint("Unsaved numbers are checked against Contacts. Calls pass through if lookup fails. These rules apply to calls only.");
   var lists=group("AD PHONE");
   for(String type:List.of("Blocklist","Allowlist","Prefixes")){
    if(lists.getChildCount()>0)lists.addView(divider());
    addRow(lists,type,""+CallFilter.list(p,type).size(),true,true,()->navigate(type));
   }
   link(lists,"Blocked History",()->navigate("Blocked History"));
   hint("Allowed numbers bypass AD Phone filters. Android’s own blocked numbers are separate.");
   var roles=p.getSystemService(android.app.role.RoleManager.class);
   String role=android.app.role.RoleManager.ROLE_CALL_SCREENING;
   if(roles.isRoleAvailable(role)){
    var early=group("BEFORE RINGING");
    if(roles.isRoleHeld(role))toggle(early,"Screen blocked numbers and prefixes","screening");
    else link(early,"Choose screening app",()->{
     try{p.startActivityForResult(roles.createRequestRoleIntent(role),88);}
     catch(RuntimeException e){p.message("Screening unavailable");}
    });
    hint("Choosing AD Phone replaces your current screening app. Enable screening here after selection. Other filters still run in the dialer.");
   }
   link(group("SYSTEM"),"Blocked Numbers",()->system("android.telecom.action.MANAGE_BLOCKED_NUMBERS"));
   return;
  }
  if(screen.equals("Blocked History")){
   var events=new java.util.TreeSet<>(CallFilter.list(p,"blocked_history"));
   if(events.isEmpty())hint("No calls filtered by AD Phone yet.");
   else{
    link(group("ON THIS PHONE"),"Clear History",()->p.showSheet(new ActionSheet(p,"Clear blocked call history?",null,List.of(
      ActionSheet.Option.destructive("Clear",()->{prefs().edit().remove("blocked_history").apply();rebuild();})))));
    for(String event:events.descendingSet()){
     int i=event.indexOf(' ');
     if(i<=0)continue;
     String number=event.substring(i+1);
     hint((number.isBlank()?"Private number":number)+" · "+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(Long.parseLong(event.substring(0,i)))));
    }
   }
   return;
  }
  if(screen.equals("Blocklist")||screen.equals("Allowlist")||screen.equals("Prefixes")||screen.equals("Blocked History")){
   String type=screen;
   var numbers=group("PHONE NUMBERS");
   link(numbers,type.equals("Prefixes")?"Add Prefix":"Add Number",()->{
    var field=new android.widget.EditText(p);field.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
    field.setTextColor(u.white);field.setGravity(Gravity.CENTER);field.setHint("Phone number");field.setHintTextColor(u.grey);
    p.showSheet(new ActionSheet(p,"Add to "+type,field,List.of(ActionSheet.Option.of("Add",()->{
     String raw=field.getText().toString().trim();
     String key=type.equals("Prefixes")?(raw.matches("[+]?[0-9]{1,15}")?raw:""):CallFilter.key(p,raw);
     if(key.isEmpty()||p.emergency(key)){p.message("Enter a regular phone number.");return;}
     CallFilter.put(p,type,key,true);rebuild();
    }))));
   });
   for(String n:CallFilter.list(p,type))link(numbers,n,()->p.showSheet(new ActionSheet(p,n,null,List.of(
    ActionSheet.Option.destructive("Remove from "+type,()->{CallFilter.put(p,type,n,false);rebuild();})))));
   hint(type.equals("Prefixes")?"Match the start of a number including its country code, such as +44. Indian numbers use +91 on Indian networks.":"Adding a number moves it out of the other list.");
   return;
  }
  if(screen.equals("Software Update")){Updater.renderScreen(this);return;}
  if(screen.equals("Visible Contact Accounts")){ContactAccounts.renderScreen(this);return;}
  if(screen.equals("AI Depth Models")){ModelPacks.renderScreen(this);return;}
  if(screen.equals("Recordings")){Recordings.load(this);return;}
  if(screen.equals("Call Recording")){
   link(group("LIBRARY"),"Recordings",()->navigate("Recordings"));
   var rec=group("MICROPHONE");
   boolean auto=prefs().getBoolean("autoRecord",false);
   addRow(rec,"Auto-record calls",auto?"On":"Off",true,true,()->{
    if(auto){prefs().edit().remove("autoRecord").apply();rebuild();return;}
    if(!p.granted(android.Manifest.permission.RECORD_AUDIO)){
     p.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},CallRecorder.REQUEST);return;
    }
    p.showSheet(new ActionSheet(p,"Enable automatic microphone recording for eligible calls? Get everyone’s consent before recording. A notification stays visible while recording.",
     null,List.of(ActionSheet.Option.of("Enable auto-recording",()->{
      prefs().edit().putBoolean("autoRecord",true).apply();rebuild();
     }))));
   });
   hint("Starts once when a single connected call is on screen. Excludes emergency calls and conferences. Stop from the call or notification. Switching this off applies to future calls.");
   hint("Android may silence the microphone or omit the other voice. Files are saved in Recordings/AD Phone.");
   link(group("SYSTEM"),"Recording Notifications",()->p.dispatch("alerts"));
   return;
  }
  if(screen.equals("Appearance")){
   var choices=group("THEME");
   String current=prefs().getString("theme","System");
   for(String choice:List.of("System","Light","Dark"))link(choices,choice.equals(current)?choice+"  ✓":choice,()->{
    if(choice.equals(current))return;
    prefs().edit().putString("theme",choice).apply();dismiss();p.recreate();
   });
   var hands=group("KEYPAD POSITION");
   int hand=prefs().getInt("hand",0);
   String[] modes={"Center","Left hand","Right hand"};
   for(int i=0;i<modes.length;i++){
    int value=i;
    link(hands,modes[i]+(hand==i?"  ✓":""),()->{prefs().edit().putInt("hand",value).apply();rebuild();});
   }
   hint("In-call controls stay dark for contrast over contact photos.");
   var posters=group("DEFAULT CALL BACKGROUND");
   String selected=prefs().getString("background","");
   link(posters,selected.isEmpty()?"Gradient  ✓":"Gradient",()->{
    prefs().edit().remove("background").apply();CallPosters.clear();rebuild();
   });
   for(int slot=1;slot<=3;slot++){
    String id=CallPosters.SLOT+slot;
    String title="Poster "+slot;
    link(posters,title+(id.equals(selected)?"  ✓":""),()->p.editor.open(id,"Caller"));
   }
   hint("Save a poster to use it on calls without a contact photo. Each slot keeps its own crop, depth and lettering.");
   return;
  }
  if(screen.equals("Privacy")){
   var roleCard=group("DEFAULT PHONE APP");
   boolean isDefault=p.role();
   addRow(roleCard,"Default Phone App",isDefault?"On":"Off",true,isDefault,()->{
    if(isDefault)p.openDefaultApps();
    else p.requestDefaultDialer();
   });
   if(!isDefault){
    link(roleCard,"App Info (Restricted Settings)",p::openAppInfo);
    hint("If Android denies default phone access after sideloading or updating, open App Info → ⋮ → Allow restricted settings, then tap Default Phone App again.");
   }
   var permissions=group("ANDROID PERMISSIONS");
   for(String permission:List.of("READ_CONTACTS","WRITE_CONTACTS","READ_CALL_LOG","WRITE_CALL_LOG","READ_PHONE_STATE","RECORD_AUDIO","CAMERA","BLUETOOTH_CONNECT","POST_NOTIFICATIONS")){
    if(permissions.getChildCount()>0)permissions.addView(divider());
    addRow(permissions,permission.replace('_',' ').toLowerCase(java.util.Locale.ROOT),p.granted("android.permission."+permission)?"Allowed":"Off",true,true,()->{
     try{p.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+p.getPackageName())));}
     catch(RuntimeException e){p.message("App settings unavailable");}
    });
   }
   var online=group("OPTIONAL ONLINE LOOKUP");
   link(online,CallerDirectory.endpoint(p).isEmpty()?"Caller directory · Off":"Caller directory · On",()->CallerDirectory.setup(this));
   hint("Off by default. Requires a compatible HTTPS provider. Only unsaved Indian incoming numbers are eligible.");
   var files=group("SETTINGS BACKUP");
   link(files,"Export preferences",()->PreferencesFile.pick(p,true));
   link(files,"Restore preferences",()->PreferencesFile.pick(p,false));
   hint("Includes appearance, edge lighting, vibrations, post-call shortcuts and speaker preference. Excludes private data, call filters, auto-answer and recording.");
   var local=group("ON THIS PHONE");
   hint("Notes, SIM choices, filters and caller names stay in AD Phone. Contact fields use your contacts account. Microphone files are stored in Recordings/AD Phone.");
   link(local,"Clear cached caller names",()->p.showSheet(new ActionSheet(p,"Remove remembered network names?",null,List.of(
    ActionSheet.Option.destructive("Clear",()->{CallerNames.prefs(p).edit().clear().apply();p.reload();p.message("Caller names cleared");})))));
   return;
  }
  var calls=group("CALLING");
  link(calls,"History",()->navigate("History"));
  link(calls,"Mobile Network",()->system(Settings.ACTION_NETWORK_OPERATOR_SETTINGS,Settings.ACTION_WIRELESS_SETTINGS));
  link(calls,"Speed Dial",()->navigate("Speed Dial"));
  link(calls,"Answer & End Calls",()->navigate("Answer & End Calls"));
  link(calls,"Call Recording",()->navigate("Call Recording"));
  link(calls,"Block & Filter",()->navigate("Block & Filter"));
  link(calls,"Operator Settings",()->navigate("Operator Settings"));
  var light=group("INCOMING CALLS");
  toggle(light,"Edge lighting","edge");
  light.addView(divider());
  int color=prefs().getInt("edgeColor",0);
  addRow(light,"Lighting Color",EdgeLight.names[color],true,true,v->{
   var choices=new java.util.ArrayList<PopItem>();
   for(int i=0;i<EdgeLight.names.length;i++){
    int index=i;
    choices.add(new PopItem(EdgeLight.names[i],color==i,()->{
     prefs().edit().putInt("edgeColor",index).apply();rebuild();
     var preview=new EdgeLight(page);page.setForeground(preview);
     page.postDelayed(()->{if(page.getForeground()==preview)page.setForeground(null);},2600);
    }));
   }
   showPopup(v,choices);
  });
  hint("Lights the border of the full-screen incoming call. Choose a color to preview.");
  var flash=group("LOCK SCREEN");
  toggle(flash,"Flash on incoming calls","flash");
  link(flash,"System Flash Notifications",()->system("android.settings.FLASH_NOTIFICATIONS_SETTINGS",Settings.ACTION_ACCESSIBILITY_SETTINGS));
  hint("Flashes the camera light while the incoming call screen is visible and the phone is locked. No pictures are taken.");
  // Sounds & Caller ID
  body.addView(sectionHeader("SOUNDS & CALLER ID"));
  var soundsCard = card();
  addRow(soundsCard, "Default Ringtone", RingSettings.title(p, RingSettings.DEFAULT), true, false,
    () -> p.rings.choose(RingSettings.DEFAULT));
  soundsCard.addView(divider());
  addRow(soundsCard, "Caller ID", "30-day cache", true, true, () ->
    p.showSheet(new ActionSheet(p,
      "AD Phone remembers carrier names for Indian numbers for 30 days on this phone. Names can be inaccurate. Online sharing is optional in Privacy.",
      null,
      List.of(ActionSheet.Option.destructive("Clear remembered names", () -> {
       CallerNames.prefs(p).edit().clear().apply();
       p.reload();
       p.message("Remembered caller names cleared.");
      })))));
  body.addView(soundsCard, new LinearLayout.LayoutParams(-1, -2));

  // Alerts & Lock Screen
  var nm = p.getSystemService(NotificationManager.class);
  body.addView(sectionHeader("ALERTS & LOCK SCREEN"));
  var alertsCard = card();
  boolean alertsSysOn = CallAlerts.enabled(nm);
  boolean alertsOn = alertsSysOn && CallAlerts.alertsPref(p);
  addRow(alertsCard, "Missed & Ended Calls", alertsOn ? "On" : "Off", true, false, anchor ->
    showPopup(anchor, List.of(
      new PopItem("On", alertsOn, () -> {
       CallAlerts.prefs(p).edit().putBoolean("alerts_on", true).apply();
       if (!alertsSysOn) p.dispatch("alerts");
       rebuild();
      }),
      new PopItem("Off", !alertsOn, () -> {
       CallAlerts.prefs(p).edit().putBoolean("alerts_on", false).apply();
       rebuild();
      }),
      new PopItem("System Settings", false, () -> p.dispatch("alerts")))));
  alertsCard.addView(divider());

  boolean fullSysOn = nm.canUseFullScreenIntent();
  boolean fullOn = fullSysOn && CallAlerts.fullPref(p);
  addRow(alertsCard, "Full-Screen When Locked", fullOn ? "On" : "Off", true, Build.VERSION.SDK_INT < 36, anchor ->
    showPopup(anchor, List.of(
      new PopItem("On", fullOn, () -> {
       CallAlerts.prefs(p).edit().putBoolean("full_on", true).apply();
       if (!fullSysOn) p.dispatch("full");
       rebuild();
      }),
      new PopItem("Off", !fullOn, () -> {
       CallAlerts.prefs(p).edit().putBoolean("full_on", false).apply();
       rebuild();
      }),
      new PopItem("System Settings", false, () -> p.dispatch("full")))));

  if (Build.VERSION.SDK_INT >= 36) {
   boolean liveSysOn = nm.canPostPromotedNotifications();
   boolean liveOn = liveSysOn && CallAlerts.livePref(p);
   alertsCard.addView(divider());
   addRow(alertsCard, "Live Alerts", liveOn ? "On" : "Off", true, false, anchor ->
     showPopup(anchor, List.of(
       new PopItem("On", liveOn, () -> {
        CallAlerts.prefs(p).edit().putBoolean("live_on", true).apply();
        if (!liveSysOn) {
         try {
          p.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, p.getPackageName()));
         } catch (ActivityNotFoundException e) {
          p.dispatch("alerts");
         }
        }
        rebuild();
       }),
       new PopItem("Off", !liveOn, () -> {
        CallAlerts.prefs(p).edit().putBoolean("live_on", false).apply();
        rebuild();
       }),
       new PopItem("System Settings", false, () -> {
        try {
         p.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
           .putExtra(Settings.EXTRA_APP_PACKAGE, p.getPackageName()));
        } catch (ActivityNotFoundException e) {
         p.dispatch("alerts");
        }
       }))));
   alertsCard.addView(divider());
   int sec = CallAlerts.previewSec(p);
   addRow(alertsCard, "Preview Live Alert", sec + " sec", true, true, anchor ->
     showPopup(anchor, List.of(
       new PopItem("5 sec", sec == 5, () -> {
        CallAlerts.prefs(p).edit().putInt("preview_sec", 5).apply();
        rebuild();
       }),
       new PopItem("10 sec", sec == 10, () -> {
        CallAlerts.prefs(p).edit().putInt("preview_sec", 10).apply();
        rebuild();
       }),
       new PopItem("15 sec", sec == 15, () -> {
        CallAlerts.prefs(p).edit().putInt("preview_sec", 15).apply();
        rebuild();
       }),
       new PopItem("30 sec", sec == 30, () -> {
        CallAlerts.prefs(p).edit().putInt("preview_sec", 30).apply();
        rebuild();
       }),
       new PopItem("Preview now", false, () -> {
        CallAlerts.preview(p, sec * 1000L);
        p.moveTaskToBack(true);
       }))));
  }
  body.addView(alertsCard, new LinearLayout.LayoutParams(-1, -2));

  // Devices / Permissions
  body.addView(sectionHeader("DEVICES"));
  var devCard = card();
  boolean btGranted = p.granted(BLUETOOTH_CONNECT);
  boolean btOn = btGranted && CallAlerts.btPref(p);
  addRow(devCard, "Identify Bluetooth Devices", btOn ? "On" : "Off", true, true, anchor ->
    showPopup(anchor, List.of(
      new PopItem("On", btOn, () -> {
       CallAlerts.prefs(p).edit().putBoolean("bt_id", true).apply();
       if (!btGranted) p.requestPermissions(new String[]{BLUETOOTH_CONNECT}, 83);
       rebuild();
      }),
      new PopItem("Off", !btOn, () -> {
       CallAlerts.prefs(p).edit().putBoolean("bt_id", false).apply();
       rebuild();
      }))));
  body.addView(devCard, new LinearLayout.LayoutParams(-1, -2));

  var personal=group("PERSONAL");
  link(personal,"Appearance",()->navigate("Appearance"));
  link(personal,"Privacy",()->navigate("Privacy"));
  personal.addView(divider());
  addRow(personal,"Visible Contact Accounts",
    p.granted(android.Manifest.permission.READ_CONTACTS)?ContactAccounts.summary(p):"Allow",
    true,true,()->navigate("Visible Contact Accounts"));
  // About
  body.addView(sectionHeader("ABOUT"));
  var aboutCard = card();
  boolean hasUpdate = Updater.hasUpdate(p);
  addRow(aboutCard, "Software Update",
    hasUpdate ? "Update" : "v" + Updater.currentVersion(p),
    true, false, () -> navigate("Software Update"));
  aboutCard.addView(divider());
  addRow(aboutCard, "AI Depth Models",
    ModelPacks.ready(p) ? "Installed" : "51 MB",
    true, false, () -> navigate("AI Depth Models"));
  aboutCard.addView(divider());
  addRow(aboutCard, "License", "MIT", true, false, () -> showInfoDialog(
    "License",
    "MIT License\n\nCopyright (c) 2026 Allen Ajith\n\n"
      + "Permission is hereby granted, free of charge, to any person obtaining a copy "
      + "of this software and associated documentation files (the \"Software\"), to deal "
      + "in the Software without restriction, including without limitation the rights "
      + "to use, copy, modify, merge, publish, distribute, sublicense, and/or sell "
      + "copies of the Software, and to permit persons to whom the Software is "
      + "furnished to do so, subject to the following conditions:\n\n"
      + "The above copyright notice and this permission notice shall be included in all "
      + "copies or substantial portions of the Software.\n\n"
      + "THE SOFTWARE IS PROVIDED \"AS IS\", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR "
      + "IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, "
      + "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE "
      + "AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER "
      + "LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, "
      + "OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE "
      + "SOFTWARE.",
    null));
  aboutCard.addView(divider());
  addRow(aboutCard, "Dev’s Note", null, true, true, () -> showInfoDialog(
    "Dev’s Note",
    "Thank you for using AD Phone and trusting it as your everyday dialer. "
      + "Every detail—from smooth spring motion to private, on-device Contact Posters—"
      + "was crafted to feel fast, calm, and personal on your phone. "
      + "I truly appreciate your time, feedback, and support.",
    "Allen Ajith"));
  body.addView(aboutCard, new LinearLayout.LayoutParams(-1, -2));

  var footer = u.label("All processing stays on your phone.", 13, u.grey);
  footer.setGravity(Gravity.CENTER);
  footer.setPadding(u.dp(12), u.dp(18), u.dp(12), u.dp(4));
  body.addView(footer, -1, -2);
 }

 private void showInfoDialog(String titleText, String message, String signature) {
  var d = new Dialog(p, u.dark
    ? android.R.style.Theme_Material_NoActionBar
    : android.R.style.Theme_Material_Light_NoActionBar);
  if (d.getWindow() != null) {
   d.getWindow().setWindowAnimations(0);
   d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  }
  var root = new FrameLayout(p);
  root.setBackgroundColor(u.dark ? Color.BLACK : 0xfff2f2f7);
  root.setForceDarkAllowed(false);

  var col = column();
  col.setOnApplyWindowInsetsListener((v, w) -> {
   var in = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
   v.setPadding(in.left + u.dp(16), in.top + u.dp(6), in.right + u.dp(16), in.bottom + u.dp(16));
   return w;
  });

  var bar = new LinearLayout(p);
  bar.setGravity(Gravity.CENTER_VERTICAL);
  var back = u.image("back", "Back", 21, u.white);
  back.setBackground(u.glass(tint()));
  Motion.attachPress(back, 0.88f, 0.78f);
  Runnable close = () -> Motion.popOutRight(root, root.getWidth() > 0 ? root.getWidth() : u.dp(360), d::dismiss);
  back.setOnClickListener(v -> {
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   close.run();
  });
  bar.addView(back, u.dp(46), u.dp(46));
  var heading = u.label(titleText, 18, u.white);
  heading.setTypeface(Typeface.DEFAULT_BOLD);
  bar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
  bar.addView(new Space(p), u.dp(46), u.dp(46));
  col.addView(bar, -1, u.dp(54));

  var scroll = new ScrollView(p);
  scroll.setVerticalScrollBarEnabled(false);
  var content = card();
  content.setPadding(u.dp(18), u.dp(18), u.dp(18), u.dp(20));

  var bodyTv = new TextView(p);
  bodyTv.setText(message);
  bodyTv.setTextColor(u.white);
  bodyTv.setTextSize(15);
  bodyTv.setSingleLine(false);
  bodyTv.setGravity(Gravity.START | Gravity.TOP);
  bodyTv.setLineSpacing(u.dp(5), 1.0f);
  bodyTv.setTextIsSelectable(true);
  content.addView(bodyTv, -1, -2);

  if (signature != null && !signature.isBlank()) {
   var sig = u.label(signature, 16, u.white);
   sig.setTypeface(Typeface.DEFAULT_BOLD);
   sig.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
   var slp = new LinearLayout.LayoutParams(-1, -2);
   slp.topMargin = u.dp(20);
   content.addView(sig, slp);
  }

  var wrap = column();
  wrap.setPadding(0, u.dp(10), 0, u.dp(16));
  wrap.addView(content, new LinearLayout.LayoutParams(-1, -2));
  scroll.addView(wrap);
  col.addView(scroll, -1, -1);

  root.addView(col, new FrameLayout.LayoutParams(-1, -1));
  root.setAlpha(0f);
  d.setContentView(root);
  d.setOnKeyListener((dlg, keyCode, ev) -> {
   if (keyCode == android.view.KeyEvent.KEYCODE_BACK && ev.getAction() == android.view.KeyEvent.ACTION_UP) {
    close.run();
    return true;
   }
   return false;
  });
  d.show();
  root.post(() -> Motion.pushInRight(root, root.getWidth() > 0 ? root.getWidth() : u.dp(360)));
 }

 record PopItem(String label, boolean selected, Runnable action) {}

 private void showPopup(View anchor, List<PopItem> items) {
  var panel = column();
  var bg = u.rounded(u.dark ? 0xf2242428 : 0xf8ffffff, 16);
  bg.setStroke(1, u.dark ? 0x33ffffff : 0x1a000000);
  panel.setBackground(bg);
  panel.setElevation(u.dp(14));
  panel.setPadding(u.dp(4), u.dp(4), u.dp(4), u.dp(4));

  int width = u.dp(196);
  var pop = new PopupWindow(panel, width, -2, true);
  pop.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  pop.setOutsideTouchable(true);
  pop.setElevation(u.dp(14));

  for (int i = 0; i < items.size(); i++) {
   var it = items.get(i);
   var row = new LinearLayout(p);
   row.setGravity(Gravity.CENTER_VERTICAL);
   row.setPadding(u.dp(14), 0, u.dp(12), 0);
   Motion.attachRow(row, u.highlight, u.dp(12));

   var lbl = u.label(it.label(), 15, it.selected() ? 0xff007aff : u.white);
   lbl.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
   if (it.selected()) lbl.setTypeface(Typeface.DEFAULT_BOLD);
   row.addView(lbl, new LinearLayout.LayoutParams(0, -1, 1));

   if (it.selected()) {
    var check = u.label("✓", 15, 0xff007aff);
    check.setTypeface(Typeface.DEFAULT_BOLD);
    row.addView(check, u.dp(22), -1);
   }

   row.setOnClickListener(v -> {
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    pop.dismiss();
    it.action().run();
   });
   panel.addView(row, -1, u.dp(42));
   if (i < items.size() - 1) {
    var sep = new View(p);
    sep.setBackgroundColor(u.dark ? 0x1fffffff : 0x14000000);
    var slp = new LinearLayout.LayoutParams(-1, Math.max(1, u.dp(1) / 2));
    slp.leftMargin = u.dp(12);
    slp.rightMargin = u.dp(12);
    panel.addView(sep, slp);
   }
  }

  panel.setAlpha(0f);
  panel.setScaleX(0.9f);
  panel.setScaleY(0.9f);
  panel.setPivotX(width - u.dp(20));
  panel.setPivotY(0f);

  int xOff = Math.max(0, anchor.getWidth() - width - u.dp(4));
  pop.showAsDropDown(anchor, xOff, -u.dp(4));
  panel.post(() -> {
   Motion.alphaSpring(panel).to(1f, 500f, 0.9f);
   Motion.scaleSpring(panel).snap(0.9f);
   Motion.scaleSpring(panel).to(1f, 440f, 0.78f);
  });
 }

 private void addRow(LinearLayout card, String label, String value, boolean chevron, boolean last, Runnable onClick) {
  addRow(card, label, value, chevron, last, v -> onClick.run());
 }

 private void addRow(LinearLayout card, String label, String value, boolean chevron, boolean last, Consumer<View> onClick) {
  var row = new LinearLayout(p);
  row.setGravity(Gravity.CENTER_VERTICAL);
  row.setPadding(u.dp(16), 0, u.dp(14), 0);
  Motion.attachRow(row, u.highlight, u.dp(last ? 18 : 8));
  var title = u.label(label, 16, u.white);
  title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
  row.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
  if (value != null && !value.isBlank()) {
   var val = u.label(value, 15, u.grey);
   val.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
   var vlp = new LinearLayout.LayoutParams(-2, -1);
   vlp.leftMargin = u.dp(10);
   vlp.rightMargin = chevron ? u.dp(6) : 0;
   row.addView(val, vlp);
  }
  if (chevron) {
   row.addView(u.image("next", null, 14, u.grey), u.dp(16), u.dp(20));
  }
  row.setOnClickListener(v -> {
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   onClick.accept(v);
  });
  card.addView(row, -1, u.dp(52));
 }

 private TextView sectionHeader(String text) {
  var tv = u.label(text, 12, u.grey);
  tv.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
  tv.setLetterSpacing(0.05f);
  tv.setPadding(u.dp(16), u.dp(18), u.dp(16), u.dp(7));
  return tv;
 }

 private LinearLayout column() {
  var v = new LinearLayout(p);
  v.setOrientation(LinearLayout.VERTICAL);
  return v;
 }

 private LinearLayout card() {
  var c = column();
  c.setBackground(panel());
  return c;
 }

 View divider() {
  var v = new View(p);
  v.setBackgroundColor(u.dark ? 0x24ffffff : 0x1a000000);
  var lp = new LinearLayout.LayoutParams(-1, Math.max(1, u.dp(1) / 2));
  lp.leftMargin = u.dp(16);
  v.setLayoutParams(lp);
  return v;
 }

 private int tint() {
  return u.dark ? 0x66314055 : 0x85ffffff;
 }

 private GradientDrawable panel() {
  var d = u.rounded(u.dark ? 0xff1c1c1e : 0xffffffff, 20);
  d.setStroke(1, u.dark ? 0x22ffffff : 0x14000000);
  return d;
 }

 @Override
 public boolean dispatchTouchEvent(MotionEvent ev) {
  int action = ev.getActionMasked();
  if (action == MotionEvent.ACTION_DOWN) {
   if (!closing && ev.getRawX() <= u.dp(36)) {
    edgeDown = true;
    dragging = false;
    downX = lastX = ev.getRawX();
    downY = ev.getRawY();
    velX = 0f;
    lastTime = ev.getEventTime();
   } else {
    edgeDown = false;
   }
  } else if (edgeDown && action == MotionEvent.ACTION_MOVE) {
   float dx = ev.getRawX() - downX, dy = ev.getRawY() - downY;
   if (!dragging && dx > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
    dragging = true;
    MotionEvent cancel = MotionEvent.obtain(ev);
    cancel.setAction(MotionEvent.ACTION_CANCEL);
    super.dispatchTouchEvent(cancel);
    cancel.recycle();
   }
   if (dragging) {
    velX = (ev.getRawX() - lastX) / Math.max(1f, ev.getEventTime() - lastTime);
    lastX = ev.getRawX();
    lastTime = ev.getEventTime();
    float tx = Math.max(0f, dx);
    page.setTranslationX(tx);
    int w = Math.max(1, page.getWidth());
    page.setAlpha(1f - 0.12f * Math.min(1f, tx / w));
    return true;
   }
  } else if (edgeDown && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
   boolean wasDragging = dragging;
   dragging = false;
   edgeDown = false;
   if (wasDragging) {
    int w = page.getWidth() > 0 ? page.getWidth() : u.dp(360);
    if (page.getTranslationX() > w * 0.30f || velX > 0.65f) {
     closeAnimated();
    } else {
     Motion.txSpring(page).snap(page.getTranslationX());
     Motion.txSpring(page).to(0f, 340f, 0.85f);
     Motion.alphaSpring(page).to(1f, 340f, 0.95f);
    }
    return true;
   }
  }
  return super.dispatchTouchEvent(ev);
 }

 void closeAnimated() {
  if (closing) return;
  if(!screen.equals("Settings")){
   Motion.txSpring(page).snap(0);Motion.alphaSpring(page).snap(1);
   navigate(screen.equals("Recordings")?"Call Recording":screen.equals("Blocklist")||screen.equals("Allowlist")||screen.equals("Prefixes")||screen.equals("Blocked History")?"Block & Filter":"Settings");return;
  }
  closing = true;
  Motion.popOutRight(page, page.getWidth() > 0 ? page.getWidth() : u.dp(360), super::dismiss);
 }

 @Override
 public void onBackPressed() {
  closeAnimated();
 }
}
