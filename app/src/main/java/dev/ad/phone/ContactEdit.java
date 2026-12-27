package dev.ad.phone;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.*;
import android.provider.ContactsContract.CommonDataKinds.*;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.telephony.PhoneNumberUtils;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import static android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE;

final class ContactEdit extends Dialog {
 record Field(long id,long raw,String value,long version,boolean readOnly,String mime){}
 record Entry(Field name,Field phone){}
 record Extra(String label,String mime,int type){}
 static final List<Extra> extras=List.of(
  new Extra("Additional phone",CONTENT_ITEM_TYPE,Phone.TYPE_OTHER),
  new Extra("Email",Email.CONTENT_ITEM_TYPE,Email.TYPE_OTHER),
  new Extra("Company",Organization.CONTENT_ITEM_TYPE,Organization.TYPE_WORK),
  new Extra("Address",StructuredPostal.CONTENT_ITEM_TYPE,StructuredPostal.TYPE_HOME),
  new Extra("Birthday (YYYY-MM-DD)",Event.CONTENT_ITEM_TYPE,Event.TYPE_BIRTHDAY),
  new Extra("Contact notes",Note.CONTENT_ITEM_TYPE,-1));
 record Input(Extra kind,Field old,EditText box){}
 final List<Input> inputs=new ArrayList<>();
 static List<Field> extraRows(Context ctx,Field selected){
  var result=new ArrayList<Field>();
  try(var c=ctx.getContentResolver().query(Data.CONTENT_URI,
   new String[]{Data._ID,Data.MIMETYPE,Data.DATA1,Data.DATA2,Data.DATA_VERSION},
   Data.RAW_CONTACT_ID+"=? AND "+Data.MIMETYPE+" IN (?,?,?,?,?,?)",
   new String[]{""+selected.raw(),CONTENT_ITEM_TYPE,Email.CONTENT_ITEM_TYPE,Organization.CONTENT_ITEM_TYPE,
    StructuredPostal.CONTENT_ITEM_TYPE,Event.CONTENT_ITEM_TYPE,Note.CONTENT_ITEM_TYPE},Data._ID+" ASC")){
   if(c==null)throw new IllegalStateException();
   while(c.moveToNext()){
    String mime=c.getString(1);
    if(c.getLong(0)==selected.id()||Event.CONTENT_ITEM_TYPE.equals(mime)&&c.getInt(3)!=Event.TYPE_BIRTHDAY)continue;
    result.add(new Field(c.getLong(0),selected.raw(),Objects.toString(c.getString(2),""),c.getLong(4),false,mime));
   }
  }
  return result;
 }
 void moreFields(LinearLayout body,List<Field> rows){
  for(var kind:extras){
   boolean present=false;
   for(Field row:rows)if(kind.mime().equals(row.mime())){
    addField(body,kind,row);present=true;
   }
   if(!present||kind.mime().equals(CONTENT_ITEM_TYPE)||kind.mime().equals(Email.CONTENT_ITEM_TYPE))addField(body,kind,null);
  }
 }
 void addField(LinearLayout body,Extra kind,Field old){
  int type=kind.mime().equals(CONTENT_ITEM_TYPE)?InputType.TYPE_CLASS_PHONE:InputType.TYPE_CLASS_TEXT;
  if(kind.mime().equals(Email.CONTENT_ITEM_TYPE))type|=InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
  var box=field(body,kind.label(),type);
  if(old!=null)box.setText(old.value());
  inputs.add(new Input(kind,old,box));
 }
 static ContentProviderOperation extraChange(Entry entry,Extra kind,Field old,String value){
  if(old!=null)return update(old,value);
  var op=ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE,kind.mime()).withValue(Data.DATA1,value);
  if(entry==null)op.withValueBackReference(Data.RAW_CONTACT_ID,0);
  else op.withValue(Data.RAW_CONTACT_ID,entry.phone().raw());
  if(kind.type()>=0)op.withValue(Data.DATA2,kind.type());
  return op.build();
 }
 final dev.ad.phone.Phone p;
 final Ui u;
 final LinearLayout page;
 final ScrollView scroll;
 final EditText name,number;
 final TextView done;
 final String lookup;
 Entry entry;
 boolean saving,closing;
 ContactEdit(dev.ad.phone.Phone phone,String key,String title,String digits,long phoneRow){
  super(phone,phone.ui.dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
  p=phone;u=p.ui;lookup=key;
  if(getWindow()!=null){
   getWindow().setWindowAnimations(0);
   getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
  }
  page=new LinearLayout(p);page.setOrientation(1);
  scroll=new ScrollView(p);page.setBackgroundColor(u.dark?0xff111116:0xfff2f2f7);
  page.setOnApplyWindowInsetsListener((v,w)->{
   var in=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());
   v.setPadding(in.left+u.dp(16),in.top+u.dp(12),in.right+u.dp(16),in.bottom);return w;
  });
  var body=new LinearLayout(p);body.setOrientation(1);body.setGravity(Gravity.CENTER_HORIZONTAL);
  var top=new LinearLayout(p);
  var cancel=u.label("Cancel",16,u.white);cancel.setBackground(u.glass(u.surface));
  Motion.attachPress(cancel,0.90f,0.78f);
  cancel.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);closeAnimated();});
  top.addView(cancel,u.dp(80),u.dp(46));
  var heading=u.label(key.isEmpty()?"New Contact":"Edit Contact",17,u.white);heading.setTypeface(Typeface.DEFAULT_BOLD);
  top.addView(heading,new LinearLayout.LayoutParams(0,u.dp(46),1));
  done=u.label("Done",16,0xffffffff);done.setBackground(u.rounded(0xff007aff,25));
  Motion.attachPress(done,0.90f,0.80f);
  done.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);save();});
  top.addView(done,u.dp(72),u.dp(46));page.addView(top,-1,-2);heading.setAccessibilityHeading(true);
  var avatar=u.avatar(title.isBlank()?"?":title,92);
  var lp=new LinearLayout.LayoutParams(u.dp(92),u.dp(92));lp.setMargins(0,u.dp(30),0,u.dp(25));body.addView(avatar,lp);
  name=field(body,"Full name",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
  number=field(body,"Phone number",InputType.TYPE_CLASS_PHONE);
  name.setText(title.equals(digits)?"":title);number.setText(digits);
  if(key.isEmpty())moreFields(body,List.of());
  scroll.addView(body);
  page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  page.setAlpha(0f);
  setContentView(page);
  page.post(()->Motion.enterSheet(page,u.dp(110)));
  if(!key.isEmpty()){
   enabled(false);
   Posters.worker.execute(()->{
    try{
     Entry found=load(p,key,digits,phoneRow);
     var rows=extraRows(p,found.phone());
     p.runOnUiThread(()->{
      if(!isShowing())return;
      entry=found;
      moreFields(body,rows);
      if(found.name()!=null)name.setText(found.name().value());
      number.setText(found.phone().value());
      enabled(true);
     });
    }catch(Exception e){
     p.runOnUiThread(()->{
      if(!isShowing())return;
      dismiss();
      p.message("This number is read-only, unavailable or ambiguous. Reopen the contact to try again.");
     });
    }
   });
  }
 }
 void closeAnimated(){
  if(closing)return;
  closing=true;
  Motion.exitSheet(page,u.dp(110),super::dismiss);
 }
 public void onBackPressed(){closeAnimated();}
 EditText field(LinearLayout body,String label,int type){
  var box=new LinearLayout(p);box.setOrientation(1);box.setBackground(u.rounded(u.surface,18));
  box.setPadding(u.dp(16),u.dp(12),u.dp(16),u.dp(4));
  var caption=u.label(label,14,u.grey);caption.setGravity(Gravity.START);box.addView(caption,-1,-2);
  var input=new EditText(p);input.setSingleLine();input.setInputType(type);input.setBackground(null);
  input.setTextColor(u.white);input.setTextSize(18);input.setPadding(0,0,0,0);input.setContentDescription(label);
  input.setOnFocusChangeListener((v,focused)->Motion.springScale(box,focused?1.018f:1f,Motion.STIFF_ROW,0.75f));
  box.addView(input,-1,u.dp(48));var lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=u.dp(12);body.addView(box,lp);
  return input;
 }
 void enabled(boolean yes){
  done.setEnabled(yes);done.setAlpha(yes?1:.45f);name.setEnabled(yes&&(entry==null||entry.name()==null||!entry.name().readOnly()));number.setEnabled(yes);
 }
 static long resolveContactId(Context ctx,String key){
  if(key==null||key.isBlank())return -1;
  try(var c=ctx.getContentResolver().query(
    Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI,Uri.encode(key)),
    new String[]{Contacts._ID},null,null,null)){
   if(c!=null&&c.moveToFirst())return c.getLong(0);
  }catch(RuntimeException ignored){}
  return -1;
 }
 static Entry load(Context ctx,String key,String digits,long phoneRow){
  long contactId=resolveContactId(ctx,key);
  String selection=contactId>=0
    ? Data.CONTACT_ID+"=? AND "+Data.MIMETYPE+" IN (?,?)"
    : Data.LOOKUP_KEY+"=? AND "+Data.MIMETYPE+" IN (?,?)";
  String[] args=contactId>=0
    ? new String[]{Long.toString(contactId),StructuredName.CONTENT_ITEM_TYPE,CONTENT_ITEM_TYPE}
    : new String[]{key,StructuredName.CONTENT_ITEM_TYPE,CONTENT_ITEM_TYPE};
  // ColorOS rejects an explicit is_read_only projection. Read the published columns
  // of only this contact's name and phone rows and retain the provider's write checks.
  try(var c=ctx.getContentResolver().query(Data.CONTENT_URI,null,selection,args,null)){
   return readRows(c,digits,phoneRow);
  }
 }
 static Entry readRows(android.database.Cursor c,String digits,long phoneRow){
  if(c==null)throw new IllegalStateException();
  int id=c.getColumnIndexOrThrow(Data._ID),raw=c.getColumnIndexOrThrow(Data.RAW_CONTACT_ID);
  int version=c.getColumnIndexOrThrow(Data.DATA_VERSION),value=c.getColumnIndexOrThrow(Data.DATA1);
  int type=c.getColumnIndexOrThrow(Data.MIMETYPE),locked=c.getColumnIndex(Data.IS_READ_ONLY);
  int rawLocked=c.getColumnIndex(RawContacts.RAW_CONTACT_IS_READ_ONLY);
  List<Field> names=new ArrayList<>(),phones=new ArrayList<>();
  while(c.moveToNext()){
   String mime=c.getString(type);
   boolean readOnly=(locked>=0&&c.getInt(locked)!=0)||(rawLocked>=0&&c.getInt(rawLocked)!=0);
   Field f=new Field(c.getLong(id),c.getLong(raw),Objects.toString(c.getString(value),""),c.getLong(version),readOnly,mime);
   if(StructuredName.CONTENT_ITEM_TYPE.equals(mime))names.add(f);
   else if(CONTENT_ITEM_TYPE.equals(mime)&&(phoneRow<0||phoneRow==f.id()))phones.add(f);
  }
  return select(names,phones,digits);
 }
 static Entry select(List<Field> names,List<Field> phones,String digits){
  String target=PhoneNumberUtils.stripSeparators(digits);
  if(target==null||target.isBlank())throw new IllegalStateException();
  Field selected=null;
  for(Field f:phones){
   if(!target.equals(PhoneNumberUtils.stripSeparators(f.value()))||f.readOnly())continue;
   if(selected!=null)throw new IllegalStateException();
   selected=f;
  }
  if(selected==null)throw new IllegalStateException();
  Field match=null;
  for(Field f:names){
   if(f.raw()==selected.raw()){match=f;break;}
  }
  return new Entry(match,selected);
 }
 static ContentProviderOperation update(Field field,String value){
  if(field.readOnly())throw new IllegalStateException();
  var op=ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Data.CONTENT_URI,field.id()))
    .withSelection(Data.DATA_VERSION+"=?",new String[]{Long.toString(field.version())})
    .withExpectedCount(1)
    .withValue(Data.DATA1,value);
  if(CONTENT_ITEM_TYPE.equals(field.mime())){
   op.withValue(Phone.NORMALIZED_NUMBER,null);
  }
  return op.build();
 }
 static ArrayList<ContentProviderOperation> changes(Entry entry,String full,String phone){
  ArrayList<ContentProviderOperation> ops=new ArrayList<>();
  if(entry==null){
   ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
     .withValue(RawContacts.ACCOUNT_NAME,null).withValue(RawContacts.ACCOUNT_TYPE,null).build());
   ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID,0)
     .withValue(Data.MIMETYPE,StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME,full).build());
   ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID,0)
     .withValue(Data.MIMETYPE,CONTENT_ITEM_TYPE).withValue(Data.DATA1,phone)
     .withValue(Data.DATA2,Phone.TYPE_MOBILE).build());
   return ops;
  }
  if(entry.name()==null){
   ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
     .withValue(Data.RAW_CONTACT_ID,entry.phone().raw())
     .withValue(Data.MIMETYPE,StructuredName.CONTENT_ITEM_TYPE)
     .withValue(StructuredName.DISPLAY_NAME,full).build());
  }else if(!full.equals(entry.name().value())){
   ops.add(update(entry.name(),full));
  }
  if(!phone.equals(entry.phone().value())){
   ops.add(update(entry.phone(),phone));
  }
  return ops;
 }
 void save(){
  if(saving||!isShowing()||(!lookup.isEmpty()&&entry==null))return;
  String full=name.getText().toString().trim(),digits=number.getText().toString().trim();
  if(full.isBlank()){name.setError("Enter a name");return;}
  if(PhoneNumberUtils.normalizeNumber(digits).isEmpty()){number.setError("Enter a phone number");return;}
  if(!p.granted(android.Manifest.permission.WRITE_CONTACTS)){
   p.requestPermissions(new String[]{android.Manifest.permission.WRITE_CONTACTS},71);return;
  }
  var additional=new ArrayList<ContentProviderOperation>();
  for(var input:inputs){
   var box=input.box();var old=input.old();var kind=input.kind();
   String text=box.getText().toString();
   if(old!=null&&old.value().equals(text))continue;
   String value=text.trim();
   if(value.isEmpty()){
    if(old==null)continue;
    box.setError("Keep a value for existing fields");return;
   }
   if(kind.mime().equals(Event.CONTENT_ITEM_TYPE))try{java.time.LocalDate.parse(value);}
    catch(java.time.DateTimeException e){box.setError("Use YYYY-MM-DD");return;}
   if(kind.mime().equals(Email.CONTENT_ITEM_TYPE)&&!android.util.Patterns.EMAIL_ADDRESS.matcher(value).matches()){
    box.setError("Enter a valid email");return;
   }
   if(kind.mime().equals(CONTENT_ITEM_TYPE)&&PhoneNumberUtils.normalizeNumber(value).isEmpty()){
    box.setError("Enter a phone number");return;
   }
   additional.add(extraChange(entry,kind,old,value));
  }
  saving=true;enabled(false);setCancelable(false);
  Posters.worker.execute(()->{
   try{
    var ops=changes(entry,full,digits);
    ops.addAll(additional);
    if(!ops.isEmpty())p.getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);
    CallPosters.clear();
    String id=lookup.isEmpty()?Posters.lookup(p,digits):lookup;
    p.runOnUiThread(()->{
     if(!isShowing())return;
     dismiss();
     if(p.details!=null)p.details.dismiss();
     p.reload();
     p.ui.root.post(()->{if(!p.isDestroyed()&&!p.ui.active)p.showDetails(new String[]{"contact",full,PhoneNumberUtils.stripSeparators(digits),digits,id});});
    });
   }catch(Exception e){
    p.runOnUiThread(()->{
     saving=false;setCancelable(true);enabled(true);
     p.message("Couldn’t save this contact. Check permissions or reopen the contact.");
    });
   }
  });
 }
}
