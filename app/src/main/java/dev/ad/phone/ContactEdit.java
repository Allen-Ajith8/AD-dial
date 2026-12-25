package dev.ad.phone;
import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.provider.ContactsContract;
import android.provider.ContactsContract.*;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.telephony.PhoneNumberUtils;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import static android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE;

final class ContactEdit extends Dialog {
 record Field(long id,long raw,String value,long version,boolean readOnly){}
 record Entry(Field name,Field phone){}
 final Phone p;
 final Ui u;
 final EditText name,number;
 final TextView done;
 final String lookup;
 Entry entry;
 boolean saving;
 ContactEdit(Phone phone,String key,String title,String digits){
  super(phone,phone.ui.dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
  p=phone;u=p.ui;lookup=key;
  var scroll=new ScrollView(p);scroll.setBackgroundColor(u.dark?0xff111116:0xfff2f2f7);
  scroll.setOnApplyWindowInsetsListener((v,w)->{
   var in=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());
   v.setPadding(in.left+u.dp(16),in.top+u.dp(12),in.right+u.dp(16),in.bottom);return w;
  });
  var body=new LinearLayout(p);body.setOrientation(1);body.setGravity(Gravity.CENTER_HORIZONTAL);
  var top=new LinearLayout(p);
  var cancel=u.label("Cancel",16,u.white);cancel.setBackground(u.glass(u.surface));cancel.setOnClickListener(v->dismiss());
  top.addView(cancel,u.dp(80),u.dp(46));
  var heading=u.label(key.isEmpty()?"New Contact":"Edit Contact",17,u.white);heading.setTypeface(Typeface.DEFAULT_BOLD);
  top.addView(heading,new LinearLayout.LayoutParams(0,u.dp(46),1));
  done=u.label("Done",16,0xffffffff);done.setBackground(u.rounded(0xff007aff,25));done.setOnClickListener(v->save());
  top.addView(done,u.dp(72),u.dp(46));body.addView(top,-1,-2);
  var avatar=u.avatar(title.isBlank()?"?":title,92);
  var lp=new LinearLayout.LayoutParams(u.dp(92),u.dp(92));lp.setMargins(0,u.dp(30),0,u.dp(25));body.addView(avatar,lp);
  name=field(body,"Full name",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
  number=field(body,"Phone number",InputType.TYPE_CLASS_PHONE);
  name.setText(title.equals(digits)?"":title);number.setText(digits);
  scroll.addView(body);setContentView(scroll);
  if(!key.isEmpty()){
   enabled(false);
   Posters.worker.execute(()->{
    try{
     Entry found=load(p,key,digits);
     p.runOnUiThread(()->{
      if(!isShowing())return;
      entry=found;
      if(found.name()!=null)name.setText(found.name().value());
      number.setText(found.phone().value());enabled(true);
      name.setEnabled(found.name()==null||!found.name().readOnly());
      number.setEnabled(!found.phone().readOnly());
     });
    }catch(Exception e){p.runOnUiThread(()->{if(isShowing()){dismiss();p.message("This number is read-only or no longer available.");}});}
   });
  }
 }
 EditText field(LinearLayout body,String label,int type){
  var box=new LinearLayout(p);box.setOrientation(1);box.setBackground(u.rounded(u.surface,18));
  box.setPadding(u.dp(16),u.dp(12),u.dp(16),u.dp(4));
  var caption=u.label(label,14,u.grey);caption.setGravity(Gravity.START);box.addView(caption,-1,-2);
  var input=new EditText(p);input.setSingleLine();input.setInputType(type);input.setBackground(null);
  input.setTextColor(u.white);input.setTextSize(18);input.setPadding(0,0,0,0);input.setContentDescription(label);
  box.addView(input,-1,u.dp(48));var lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=u.dp(12);body.addView(box,lp);
  return input;
 }
 void enabled(boolean yes){
  done.setEnabled(yes);done.setAlpha(yes?1:.45f);name.setEnabled(yes);number.setEnabled(yes);
 }
 static Entry load(Context ctx,String key,String digits){
  List<Field> names=new ArrayList<>();Field selected=null;
  try(var c=ctx.getContentResolver().query(Data.CONTENT_URI,
    new String[]{Data._ID,Data.RAW_CONTACT_ID,Data.DATA1,Data.DATA_VERSION,Data.IS_READ_ONLY,Data.MIMETYPE},
    Data.LOOKUP_KEY+"=? AND "+Data.MIMETYPE+" IN (?,?)",new String[]{key,StructuredName.CONTENT_ITEM_TYPE,CONTENT_ITEM_TYPE},null)){
   while(c!=null&&c.moveToNext()){
    Field f=new Field(c.getLong(0),c.getLong(1),Objects.toString(c.getString(2),""),c.getLong(3),c.getInt(4)!=0);
    if(StructuredName.CONTENT_ITEM_TYPE.equals(c.getString(5)))names.add(f);
    else if(PhoneNumberUtils.compare(ctx,f.value(),digits)&&
      (selected==null||selected.readOnly()&&!f.readOnly()))selected=f;
   }
  }
  if(selected==null)throw new IllegalStateException();
  Field match=null;
  for(Field f:names)if(f.raw()==selected.raw()){match=f;break;}
  if(selected.readOnly()&&(match==null||match.readOnly()))throw new IllegalStateException();
  return new Entry(match,selected);
 }
 static ContentProviderOperation update(Field field,String value){
  if(field.readOnly())throw new IllegalStateException();
  return ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Data.CONTENT_URI,field.id()))
    .withSelection(Data.DATA_VERSION+"=?",new String[]{Long.toString(field.version())})
    .withValue(Data.DATA1,value).withExpectedCount(1).build();
 }
 static ArrayList<ContentProviderOperation> changes(Entry entry,String full,String phone){
  ArrayList<ContentProviderOperation> ops=new ArrayList<>();
  if(entry==null)ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
    .withValue(RawContacts.ACCOUNT_NAME,null).withValue(RawContacts.ACCOUNT_TYPE,null).build());
  if(entry==null||entry.name()==null){
   var op=ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE,StructuredName.CONTENT_ITEM_TYPE)
     .withValue(StructuredName.DISPLAY_NAME,full);
   if(entry==null)op.withValueBackReference(Data.RAW_CONTACT_ID,0);
   else op.withValue(Data.RAW_CONTACT_ID,entry.phone().raw());
   ops.add(op.build());
  }else if(!full.equals(entry.name().value()))ops.add(update(entry.name(),full));
  if(entry==null)ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID,0)
   .withValue(Data.MIMETYPE,CONTENT_ITEM_TYPE).withValue(Data.DATA1,phone)
   .withValue(Data.DATA2,CommonDataKinds.Phone.TYPE_MOBILE).build());
  else if(!phone.equals(entry.phone().value()))ops.add(update(entry.phone(),phone));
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
  saving=true;enabled(false);setCancelable(false);
  Posters.worker.execute(()->{
   try{
    var ops=changes(entry,full,digits);
    if(!ops.isEmpty())p.getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);
    String id=Posters.lookup(p,digits);
    p.runOnUiThread(()->{
     if(!isShowing())return;
     dismiss();
     if(p.details!=null)p.details.dismiss();
     p.reload();
     p.ui.root.post(()->{if(!p.isDestroyed()&&!p.ui.active)p.showDetails(new String[]{"contact",full,PhoneNumberUtils.normalizeNumber(digits),digits,id});});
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
