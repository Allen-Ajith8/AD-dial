package dev.ad.phone;
import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.CallLog;
import android.provider.ContactsContract.Contacts;
import android.provider.ContactsContract.CommonDataKinds;
import android.telephony.PhoneNumberUtils;
import android.text.format.DateUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

final class ContactDetails extends Dialog {
 record PhoneEntry(String raw,String formatted,String label,long rowId){
  PhoneEntry(String raw,String formatted,String label){this(raw,formatted,label,-1);}
 }
 record CallEntry(int type,long date,long duration){}

 final dev.ad.phone.Phone p;
 final Ui u;
 final String name,number;
 final FrameLayout page,posterHero;
 final ImageView posterImg;
 final TextView title;
 final LinearLayout body,phonesSlot,posterSlot,recentsSlot,actionsSlot;
 final int touchSlop;
 boolean closing,starred,showAllRecents=false;
 boolean edgeDown,dragging;
 float downX,downY,lastX,velX;
 long lastTime;
 List<CallEntry> loadedCalls=List.of();
 TextView starBtn;
 final Map<TextView,String> ringtoneLabels=new HashMap<>();
 void updateStar(){
  if(starBtn==null)return;
  starBtn.setText(starred?"★":"☆");
  starBtn.setTextColor(starred?0xffffd60a:u.white);
  starBtn.setContentDescription(starred?"Remove from Favorites":"Add to Favorites");
 }
 void refreshRingtones(){
  ringtoneLabels.forEach((label,key)->label.setText(RingSettings.title(p,key)));
 }
 String resolvedId="";

 ContactDetails(dev.ad.phone.Phone phone,String[] row){
  super(phone,phone.ui.dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
  p=phone;u=p.ui;
  touchSlop=ViewConfiguration.get(p).getScaledTouchSlop();
  name=row[1].isBlank()?"Unknown caller":row[1];number=row[2];
  if(getWindow()!=null){
   getWindow().setWindowAnimations(0);
   getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  }
  page=new FrameLayout(p);
  int bgBottom=u.dark?0xff0d1017:0xfff3f4f9;
  GradientDrawable wash=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,u.dark?
    new int[]{0xff536781,0xff35445b,0xff171f2c,bgBottom}:
    new int[]{0xffc3d8ef,0xffdce8f6,0xffedf1f8,bgBottom});
  page.setBackground(wash);
  page.setForceDarkAllowed(false);

  int heroH=u.dp(Math.max(260,p.getResources().getConfiguration().screenHeightDp*46/100));
  posterHero=new FrameLayout(p);posterHero.setAlpha(0f);
  posterImg=new ImageView(p);posterImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
  posterHero.addView(posterImg,new FrameLayout.LayoutParams(-1,-1));
  var posterFade=new View(p);
  posterFade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
    new int[]{0x66000000,0x10000000,bgBottom}));
  posterHero.addView(posterFade,new FrameLayout.LayoutParams(-1,-1));
  page.addView(posterHero,new FrameLayout.LayoutParams(-1,heroH,Gravity.TOP));

  var foreground=column();
  foreground.setOnApplyWindowInsetsListener((v,w)->{
   var in=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   v.setPadding(in.left+u.dp(16),in.top+u.dp(6),in.right+u.dp(16),in.bottom);
   return w;
  });
  var toolbar=new LinearLayout(p);toolbar.setGravity(Gravity.CENTER_VERTICAL);
  var back=u.image("back","Back",21,u.white);
  back.setBackground(u.glass(tint()));Motion.attachPress(back,0.88f,0.78f);
  back.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);closeAnimated();});
  toolbar.addView(back,u.dp(46),u.dp(46));
  toolbar.addView(new Space(p),new LinearLayout.LayoutParams(0,1,1));
  starBtn=u.label("☆",22,u.white);
  starBtn.setBackground(u.glass(tint()));
  Motion.attachPress(starBtn,0.88f,0.78f);
  starBtn.setVisibility(View.INVISIBLE);
  starBtn.setOnClickListener(v->{
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   Motion.bounceIcon(starBtn);
   toggleFavorite();
  });
  var slp=new LinearLayout.LayoutParams(u.dp(44),u.dp(44));slp.rightMargin=u.dp(8);
  toolbar.addView(starBtn,slp);
  var editContact=u.label("Edit",16,u.white);editContact.setBackground(u.glass(tint()));
  Motion.attachPress(editContact,0.90f,0.78f);
  editContact.setVisibility(View.INVISIBLE);toolbar.addView(editContact,u.dp(74),u.dp(44));
  foreground.addView(toolbar,-1,-2);

  var scroll=new ScrollView(p);scroll.setVerticalScrollBarEnabled(false);
  body=column();body.setGravity(Gravity.CENTER_HORIZONTAL);
  body.setPadding(0,u.dp(6),0,u.dp(28));
  scroll.addView(body);foreground.addView(scroll,-1,-1);
  page.addView(foreground,new FrameLayout.LayoutParams(-1,-1));
  page.setAlpha(0f);
  setContentView(page);
  page.post(()->Motion.pushInRight(page,page.getWidth()>0?page.getWidth():u.dp(360)));

  var avatar=u.avatar(name,112);
  body.addView(avatar,u.dp(112),u.dp(112));
  title=u.label(name,34,u.white);
  title.setTypeface(Typeface.create(Typeface.SANS_SERIF,600,false));
  title.setLetterSpacing(-.025f);
  title.setSingleLine(false);title.setMaxLines(3);
  title.setPadding(0,u.dp(14),0,u.dp(18));
  body.addView(title,-1,-2);

  if(!number.isBlank()){
   var actions=new LinearLayout(p);
   var call=quick("Calls","call");
   call.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);dismiss();p.dispatch("call:"+number);});
   var message=quick("message","message");
   message.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);openSms(number);});
   var share=quick("share","share");
   share.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);showShareMenu(v);});
   for(var action:new View[]{call,message,share}){
    var lp=new LinearLayout.LayoutParams(0,u.dp(64),1);
    if(actions.getChildCount()>0)lp.leftMargin=u.dp(9);
    actions.addView(action,lp);
   }
   body.addView(actions,-1,-2);
  }

  posterSlot=column();body.addView(posterSlot,-1,-2);
  phonesSlot=column();body.addView(phonesSlot,-1,-2);
  recentsSlot=column();body.addView(recentsSlot,-1,-2);
  actionsSlot=column();body.addView(actionsSlot,-1,-2);

  if(!number.isBlank()){
   renderPhones(List.of(new PhoneEntry(number,formatPhone(number),"mobile")));
   renderBottomActions();
  }else{
   var card=card();
   card.addView(sectionHeader("Recent call"));
   var text=u.label(row[3],16,u.white);text.setGravity(Gravity.START);
   text.setPadding(u.dp(16),u.dp(4),u.dp(16),u.dp(14));
   card.addView(text,-1,-2);
   recentsSlot.addView(card,topMargin(14));
   return;
  }

  String key=row.length>4?row[4]:"";
  boolean canCallLog=p.granted(android.Manifest.permission.READ_CALL_LOG);
  Posters.worker.execute(()->{
   String id=key.isBlank()?Posters.lookup(p,number):key;
   var photo=Posters.read(p,id);
   long contactId=ContactEdit.resolveContactId(p,id);
   boolean isStarred=false;
   List<PhoneEntry> phones=new ArrayList<>();
   if(contactId>=0){
    try(var c=p.getContentResolver().query(
      ContentUris.withAppendedId(Contacts.CONTENT_URI,contactId),
      new String[]{Contacts.STARRED},null,null,null)){
     if(c!=null&&c.moveToFirst())isStarred=c.getInt(0)!=0;
    }catch(RuntimeException ignored){}
    try(var c=p.getContentResolver().query(
      CommonDataKinds.Phone.CONTENT_URI,
      new String[]{CommonDataKinds.Phone.NUMBER,CommonDataKinds.Phone.TYPE,CommonDataKinds.Phone.LABEL,CommonDataKinds.Phone._ID},
      CommonDataKinds.Phone.CONTACT_ID+"=?",new String[]{Long.toString(contactId)},null)){
     while(c!=null&&c.moveToNext()){
      String raw=Core.safe(c.getString(0));
      if(raw.isBlank())continue;
      CharSequence label=CommonDataKinds.Phone.getTypeLabel(p.getResources(),c.getInt(1),c.getString(2));
      PhoneEntry next=new PhoneEntry(raw,formatPhone(raw),label.toString().toLowerCase(Locale.ROOT),c.getLong(3));
      int dup=-1;
      for(int i=0;i<phones.size();i++){
       if(PhoneNumberUtils.compare(p,phones.get(i).raw(),raw)){dup=i;break;}
      }
      if(dup>=0){
       if(raw.startsWith("+")&&!phones.get(dup).raw().startsWith("+"))phones.set(dup,next);
       continue;
      }
      phones.add(next);
     }
    }catch(RuntimeException ignored){}
   }
   if(phones.isEmpty())phones.add(new PhoneEntry(number,formatPhone(number),"mobile"));

   List<CallEntry> calls=new ArrayList<>();
   if(canCallLog){
    try(var c=p.getContentResolver().query(
      CallLog.Calls.CONTENT_URI,
      new String[]{CallLog.Calls.NUMBER,CallLog.Calls.TYPE,CallLog.Calls.DATE,CallLog.Calls.DURATION,CallLog.Calls.NUMBER_PRESENTATION},
      null,null,CallLog.Calls.DATE+" DESC")){
     while(c!=null&&c.moveToNext()){
      if(c.getInt(4)!=1)continue;
      String cn=Core.safe(c.getString(0));
      if(cn.isBlank())continue;
      boolean matches=false;
      for(PhoneEntry pe:phones){
       if(PhoneNumberUtils.compare(p,pe.raw(),cn)){matches=true;break;}
      }
      if(matches)calls.add(new CallEntry(c.getInt(1),c.getLong(2),c.getLong(3)));
     }
    }catch(RuntimeException ignored){}
   }

   boolean finalStarred=isStarred;
   p.runOnUiThread(()->{
    if(!isShowing()||p.isDestroyed())return;
    resolvedId=id;
    if(photo!=null)for(var pe:phones)CallPosters.remember(p,pe.raw(),id,photo);
    starred=finalStarred;
    updateStar();
    if(photo!=null)displayPhoto(photo);
    if(!id.isBlank()){
     if(starBtn!=null)starBtn.setVisibility(View.VISIBLE);
     editContact.setVisibility(View.VISIBLE);
     editContact.setOnClickListener(v->{
      v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
      for(var pe:phones)if(PhoneNumberUtils.stripSeparators(pe.raw()).equals(PhoneNumberUtils.stripSeparators(number))){
       editPhone(pe);return;
      }
      if(phones.size()==1&&RingSettings.numberKey(p,number).equals(RingSettings.numberKey(p,phones.get(0).raw()))){
       editPhone(phones.get(0));return;
      }
      var choices=new ArrayList<ActionSheet.Option>();
      for(var pe:phones)choices.add(ActionSheet.Option.of(pe.formatted(),()->editPhone(pe)));
      p.showSheet(new ActionSheet(p,"Edit Phone Number",null,choices));
     });
    }
    posterSlot.removeAllViews();
    var edit=new LinearLayout(p);edit.setGravity(Gravity.CENTER_VERTICAL);
    edit.setBackground(panel());edit.setPadding(u.dp(14),0,u.dp(12),0);
    Motion.attachRow(edit,u.highlight,u.dp(21));
    edit.addView(u.image(id.isBlank()?"add":"Contacts",null,25,u.blue),u.dp(30),u.dp(36));
    var link=u.label(id.isBlank()?"Add to Contacts":"Contact Photo & Poster",16,u.white);
    link.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);link.setPadding(u.dp(10),0,0,0);
    edit.addView(link,new LinearLayout.LayoutParams(0,-1,1));
    edit.addView(u.image("next",null,15,u.grey),u.dp(18),u.dp(22));
    edit.setOnClickListener(v->{
     v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
     if(id.isBlank())p.editContact("",name,number);
     else p.editor.open(id,name);
    });
    posterSlot.addView(edit,topMargin(20,u.dp(58)));
    String lookup=CallerNames.key(number,CallerNames.india(p));
    if(id.isBlank()&&!lookup.isEmpty()&&p.granted(android.Manifest.permission.READ_CONTACTS)){
     var search=u.label("Look Up Caller",16,u.blue);
     search.setBackground(panel());
     Motion.attachRow(search,u.highlight,u.dp(21));
     search.setOnClickListener(v->confirmLookup(lookup));
     posterSlot.addView(search,topMargin(10,u.dp(52)));
    }

    renderPhones(phones);
    renderRecents(calls);
    renderBottomActions();
   });
  });
 }

 static Uri lookupUri(String key){
  if(key.isEmpty()||!key.equals(CallerNames.key(key,false)))throw new IllegalArgumentException();
  return Uri.parse("https://www.tellows.in/num").buildUpon().appendPath(key).build();
 }
 void confirmLookup(String key){
  p.showSheet(new ActionSheet(p,"Search tellows India for "+key+"? Your browser will share this number with tellows. Community reports may be inaccurate.",
   null,List.of(ActionSheet.Option.of("Search tellows India",()->{
    if(!isShowing()||p.ui.active)return;
    Directory.worker.execute(()->{
     boolean unknown=false;
     var uri=Uri.withAppendedPath(android.provider.ContactsContract.PhoneLookup.CONTENT_FILTER_URI,Uri.encode(key));
     try(var c=p.getContentResolver().query(uri,new String[]{Contacts._ID},null,null,null)){
      unknown=c!=null&&!c.moveToFirst();
     }catch(RuntimeException ignored){}
     boolean allowed=unknown;
     p.runOnUiThread(()->{
      if(!isShowing()||p.ui.active||Phone.visible!=p)return;
      if(allowed)open(new Intent(Intent.ACTION_VIEW,lookupUri(key)));
      else p.message("Lookup is only available for unsaved numbers with Contacts access.");
     });
    });
   }))));
 }
 void displayPhoto(Posters.Photo photo){
  body.removeViewAt(0);
  if(photo==null){
   posterImg.setImageDrawable(null);
   Motion.alphaSpring(posterHero).snap(0f);
   title.setTextColor(u.white);title.setShadowLayer(0,0,0,0);
   body.addView(u.avatar(name,112),0,new LinearLayout.LayoutParams(u.dp(112),u.dp(112)));
   return;
  }
  PosterCrop.show(posterImg,photo,u.root);
  Motion.alphaSpring(posterHero).to(1f,260f,0.95f);
  title.setTextColor(Color.WHITE);title.setShadowLayer(u.dp(6),0,u.dp(2),0x88000000);
  var img=new ImageView(p);
  img.setBackground(u.rounded(u.surface,56));img.setClipToOutline(true);
  body.addView(img,0,new LinearLayout.LayoutParams(u.dp(112),u.dp(112)));
  PosterCrop.show(img,photo);
 }

 void editPhone(PhoneEntry pe){p.editContact(resolvedId,name,pe.raw(),pe.rowId());}
 void renderPhones(List<PhoneEntry> phones){
  phonesSlot.removeAllViews();
  ringtoneLabels.clear();
  var card=card();
  for(int i=0;i<phones.size();i++){
   if(i>0)card.addView(divider());
   PhoneEntry pe=phones.get(i);
   var row=column();row.setPadding(u.dp(16),u.dp(12),u.dp(16),u.dp(12));
   Motion.attachRow(row,u.highlight,u.dp(i==0||i==phones.size()-1?18:6));
   var typeLabel=u.label(pe.label(),13,u.grey);typeLabel.setGravity(Gravity.START);
   row.addView(typeLabel,-1,-2);
   var numText=u.label(pe.formatted(),18,u.blue);numText.setGravity(Gravity.START);
   numText.setPadding(0,u.dp(3),0,0);
   row.addView(numText,-1,-2);
   row.setOnClickListener(v->{
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    dismiss();p.dispatch("call:"+pe.raw());
   });
   row.setOnLongClickListener(v->{
    v.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
    var cm=p.getSystemService(ClipboardManager.class);
    cm.setPrimaryClip(ClipData.newPlainText("Phone number",pe.raw()));
    p.message("Copied number");
    return true;
   });
   if(!resolvedId.isEmpty()&&pe.rowId()>=0){
    var line=new LinearLayout(p);line.setGravity(Gravity.CENTER_VERTICAL);
    line.addView(row,new LinearLayout.LayoutParams(0,-2,1));
    var edit=u.label("Edit",16,u.blue);
    edit.setContentDescription("Edit "+pe.formatted());
    Motion.attachRow(edit,u.highlight,u.dp(14));
    edit.setOnClickListener(v->editPhone(pe));
    line.addView(edit,u.dp(70),u.dp(50));
    card.addView(line,-1,-2);
   }else card.addView(row,-1,-2);
   String ringKey=RingSettings.numberKey(p,pe.raw());
   if(!ringKey.equals(RingSettings.DEFAULT)){
    card.addView(divider());
    var tone=new LinearLayout(p);tone.setGravity(Gravity.CENTER_VERTICAL);
    tone.setPadding(u.dp(16),0,u.dp(14),0);
    tone.addView(u.label("Ringtone",16,u.white),-2,-2);
    var selected=u.label(RingSettings.title(p,ringKey),15,u.grey);
    selected.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
    selected.setPadding(u.dp(12),0,u.dp(8),0);
    tone.addView(selected,new LinearLayout.LayoutParams(0,-2,1));
    ringtoneLabels.put(selected,ringKey);
    tone.addView(u.image("next",null,15,u.grey),u.dp(18),u.dp(22));
    tone.setContentDescription("Ringtone for "+pe.formatted());
    Motion.attachRow(tone,u.highlight,u.dp(16));
    tone.setOnClickListener(v->p.rings.choose(ringKey));
    card.addView(tone,-1,u.dp(48));
   }
  }
  phonesSlot.addView(card,topMargin(14));
 }

 void renderRecents(List<CallEntry> calls){
  loadedCalls=calls;
  recentsSlot.removeAllViews();
  if(calls.isEmpty())return;
  var card=card();
  card.addView(sectionHeader("Recents"));
  long total=calls.stream().mapToLong(CallEntry::duration).sum();
  long missedCount=calls.stream().filter(r->r.type()==CallLog.Calls.MISSED_TYPE).count();
  var stats=u.label(calls.size()+" recent · "+missedCount+" missed · "+CallAlerts.talkTime(total*1000),14,u.grey);
  card.addView(stats,-1,u.dp(38));
  int limit=showAllRecents?calls.size():Math.min(3,calls.size());
  for(int i=0;i<limit;i++){
   CallEntry ce=calls.get(i);
   card.addView(divider());
   var row=new LinearLayout(p);row.setGravity(Gravity.CENTER_VERTICAL);
   row.setPadding(u.dp(16),u.dp(11),u.dp(16),u.dp(11));
   var left=column();
   var when=u.label(formatCallTime(ce.date()),15,u.white);
   when.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
   when.setGravity(Gravity.START);
   left.addView(when,-1,-2);
   boolean missed=ce.type()==CallLog.Calls.MISSED_TYPE;
   String kind=switch(ce.type()){
    case CallLog.Calls.INCOMING_TYPE -> "↙  Incoming Call";
    case CallLog.Calls.OUTGOING_TYPE -> "↗  Outgoing Call";
    case CallLog.Calls.MISSED_TYPE -> "Missed Call";
    case CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail";
    case CallLog.Calls.REJECTED_TYPE -> "Declined";
    case CallLog.Calls.BLOCKED_TYPE -> "Blocked";
    default -> "Call";
   };
   var kindView=u.label(kind,13,missed?0xffff453a:u.grey);kindView.setGravity(Gravity.START);
   kindView.setPadding(0,u.dp(2),0,0);
   left.addView(kindView,-1,-2);
   row.addView(left,new LinearLayout.LayoutParams(0,-2,1));
   String dur=formatDuration(ce.duration());
   if(!dur.isEmpty()){
    var durView=u.label(dur,13,u.grey);durView.setGravity(Gravity.END);
    row.addView(durView,-2,-2);
   }
   card.addView(row,-1,-2);
  }
  if(calls.size()>3){
   card.addView(divider());
   String label=showAllRecents?"Show Less":"More ("+(calls.size()-3)+" more)";
   var more=u.label(label,15,u.blue);
   more.setGravity(Gravity.CENTER);
   more.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
   Motion.attachRow(more,u.highlight,u.dp(18));
   more.setOnClickListener(v->{
    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    showAllRecents=!showAllRecents;
    renderRecents(loadedCalls);
   });
   card.addView(more,-1,u.dp(46));
  }
  recentsSlot.addView(card,topMargin(14));
 }

 void renderBottomActions(){
  actionsSlot.removeAllViews();
  String filterNumber=CallFilter.key(p,number);
  if(filterNumber.isEmpty()||p.emergency(filterNumber))return;

  var prefsCard=card();
  boolean spam=CallFilter.list(p,"Spam").contains(filterNumber);
  addActionRow(prefsCard,"Preferred Line",false,u.white,v->Lines.choose(p,filterNumber));
  prefsCard.addView(divider());
  addActionRow(prefsCard,"Call Notes",false,u.white,v->NumberTools.notes(p,filterNumber));
  prefsCard.addView(divider());
  addActionRow(prefsCard,spam?"Remove Spam Warning":"Mark as Spam",true,spam?0xffff9f0a:u.white,v->{
   var set=CallFilter.list(p,"Spam");
   if(spam)set.remove(filterNumber);else set.add(filterNumber);
   CallFilter.prefs(p).edit().putStringSet("Spam",set).apply();
   renderBottomActions();
  });
  actionsSlot.addView(prefsCard,topMargin(14));

  boolean blocked=CallFilter.list(p,"Blocklist").contains(filterNumber);
  var blockCard=card();
  addActionRow(blockCard,blocked?"Unblock this Caller":"Block this Caller",true,blocked?u.blue:0xffff453a,v->{
   String title=blocked?"Unblock "+name+"?":"Block "+name+"?";
   String note=blocked?"You will start receiving calls from this number again.":"You will not receive calls from this number.";
   p.showSheet(new ActionSheet(p,title+"\n"+note,null,List.of(
     blocked
       ?ActionSheet.Option.of("Unblock Caller",()->{
         CallFilter.put(p,"Blocklist",filterNumber,false);
         if(isShowing())renderBottomActions();
         p.message("Caller unblocked");
        })
       :ActionSheet.Option.destructive("Block Caller",()->{
         CallFilter.put(p,"Blocklist",filterNumber,true);
         if(isShowing())renderBottomActions();
         p.message("Caller blocked");
        }))));
  });
  actionsSlot.addView(blockCard,topMargin(14));
 }

 void addActionRow(LinearLayout card,String title,boolean last,int color,View.OnClickListener click){
  var tv=u.label(title,16,color);
  tv.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  tv.setPadding(u.dp(16),0,u.dp(16),0);
  Motion.attachRow(tv,u.highlight,u.dp(last?18:8));
  tv.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);click.onClick(v);});
  card.addView(tv,-1,u.dp(50));
 }

 boolean favoriteBusy;
 void toggleFavorite(){
  if(favoriteBusy||resolvedId.isBlank()||!isShowing())return;
  if(!p.granted(android.Manifest.permission.WRITE_CONTACTS)){
   p.pendingFavorite=this;
   p.requestPermissions(new String[]{android.Manifest.permission.WRITE_CONTACTS},72);
   return;
  }
  boolean next=!starred;
  favoriteBusy=true;
  String key=resolvedId;
  Posters.worker.execute(()->{
   boolean saved=false;
   try{
    long cid=ContactEdit.resolveContactId(p,key);
    if(cid>=0){
     var values=new ContentValues();
     values.put(Contacts.STARRED,next?1:0);
     saved=p.getContentResolver().update(ContentUris.withAppendedId(Contacts.CONTENT_URI,cid),values,null,null)>0;
    }
   }catch(RuntimeException ignored){}
   boolean success=saved;
   p.runOnUiThread(()->{
    favoriteBusy=false;
    if(p.isDestroyed())return;
    if(!success){p.message("Couldn’t update Favorites. Reopen the contact and try again.");return;}
    starred=next;
    updateStar();
    if(isShowing())renderBottomActions();
    p.reload();
    p.message(next?"Added to Favorites":"Removed from Favorites");
   });
  });
 }

 String formatPhone(String raw){
  if(raw==null||raw.isBlank())return "";
  String f=PhoneNumberUtils.formatNumber(raw,Locale.getDefault().getCountry());
  return f!=null&&!f.isBlank()?f:raw;
 }

 String formatCallTime(long millis){
  String time=DateUtils.formatDateTime(p,millis,DateUtils.FORMAT_SHOW_TIME);
  if(DateUtils.isToday(millis))return "Today, "+time;
  if(DateUtils.isToday(millis+DateUtils.DAY_IN_MILLIS))return "Yesterday, "+time;
  String day=DateUtils.formatDateTime(p,millis,DateUtils.FORMAT_SHOW_DATE|DateUtils.FORMAT_ABBREV_MONTH);
  return day+", "+time;
 }

 static String formatDuration(long seconds){
  if(seconds<=0)return "";
  long h=seconds/3600,m=(seconds%3600)/60,s=seconds%60;
  if(h>0)return String.format(Locale.ROOT,"%dh %02dm",h,m);
  if(m>0)return String.format(Locale.ROOT,"%dm %02ds",m,s);
  return s+"s";
 }

 void showShareMenu(View v){
  List<ActionSheet.Option> opts=List.of(
    ActionSheet.Option.of("Share as text",()->shareAs(false)),
    ActionSheet.Option.of("Share as vCard",()->shareAs(true)));
  p.showSheet(new ActionSheet(p,"Share Contact",null,opts));
 }
 void shareAs(boolean vcard){
  try{
   var send=CardShare.create(p,name,number,vcard);
   open(Intent.createChooser(send,"Share contact"));
  }catch(java.io.IOException e){p.message("Couldn’t create contact file.");}
 }

 void openSms(String num){
  open(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",num,null)));
 }

 @Override
 public boolean dispatchTouchEvent(MotionEvent ev){
  int action=ev.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN){
   if(!closing&&ev.getRawX()<=u.dp(36)){
    edgeDown=true;dragging=false;
    downX=lastX=ev.getRawX();downY=ev.getRawY();
    velX=0f;lastTime=ev.getEventTime();
   }else{
    edgeDown=false;
   }
  }else if(edgeDown&&action==MotionEvent.ACTION_MOVE){
   float dx=ev.getRawX()-downX,dy=ev.getRawY()-downY;
   if(!dragging&&dx>touchSlop&&Math.abs(dx)>Math.abs(dy)*1.2f){
    dragging=true;
    MotionEvent cancel=MotionEvent.obtain(ev);
    cancel.setAction(MotionEvent.ACTION_CANCEL);
    super.dispatchTouchEvent(cancel);
    cancel.recycle();
   }
   if(dragging){
    velX=(ev.getRawX()-lastX)/Math.max(1f,ev.getEventTime()-lastTime);
    lastX=ev.getRawX();lastTime=ev.getEventTime();
    float tx=Math.max(0f,dx);
    page.setTranslationX(tx);
    int w=Math.max(1,page.getWidth());
    page.setAlpha(1f-0.12f*Math.min(1f,tx/w));
    return true;
   }
  }else if(edgeDown&&(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)){
   boolean wasDragging=dragging;
   dragging=false;edgeDown=false;
   if(wasDragging){
    int w=page.getWidth()>0?page.getWidth():u.dp(360);
    if(page.getTranslationX()>w*0.30f||velX>0.65f){
     closeAnimated();
    }else{
     Motion.txSpring(page).snap(page.getTranslationX());
     Motion.txSpring(page).to(0f,340f,0.85f);
     Motion.alphaSpring(page).to(1f,340f,0.95f);
    }
    return true;
   }
  }
  return super.dispatchTouchEvent(ev);
 }

 void closeAnimated(){
  if(closing)return;
  closing=true;
  Motion.popOutRight(page,page.getWidth()>0?page.getWidth():u.dp(360),super::dismiss);
 }
 public void onBackPressed(){closeAnimated();}
 LinearLayout column(){
  var v=new LinearLayout(p);v.setOrientation(LinearLayout.VERTICAL);return v;
 }
 LinearLayout card(){
  var c=column();c.setBackground(panel());return c;
 }
 TextView sectionHeader(String text){
  var tv=u.label(text,14,u.grey);tv.setGravity(Gravity.START);
  tv.setPadding(u.dp(16),u.dp(12),u.dp(16),u.dp(8));
  return tv;
 }
 View divider(){
  var v=new View(p);
  v.setBackgroundColor(u.dark?0x24ffffff:0x1a000000);
  var lp=new LinearLayout.LayoutParams(-1,Math.max(1,u.dp(1)/2));
  lp.leftMargin=u.dp(16);
  v.setLayoutParams(lp);
  return v;
 }
 LinearLayout.LayoutParams topMargin(int dpVal){return topMargin(dpVal,-2);}
 LinearLayout.LayoutParams topMargin(int dpVal,int height){
  var lp=new LinearLayout.LayoutParams(-1,height);lp.topMargin=u.dp(dpVal);return lp;
 }
 void open(Intent intent){
  try{p.startActivity(intent);}catch(ActivityNotFoundException ex){p.message("No app available for this action");}
 }
 int tint(){return u.dark?0x66314055:0x85ffffff;}
 GradientDrawable panel(){
  var d=u.rounded(u.dark?0x82394251:0xc4ffffff,21);
  d.setStroke(1,u.dark?0x26ffffff:0x90ffffff);return d;
 }
 View quick(String icon,String text){
  var box=column();box.setGravity(Gravity.CENTER);
  box.setBackground(panel());
  Motion.attachPress(box,0.90f,u.dp(21));
  box.addView(u.image(icon,null,23,u.white),-1,u.dp(30));
  box.addView(u.label(text,13,u.white),-1,u.dp(21));
  return box;
 }
}
