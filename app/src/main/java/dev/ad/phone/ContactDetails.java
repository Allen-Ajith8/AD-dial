package dev.ad.phone;
import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.graphics.drawable.GradientDrawable;

import android.telephony.PhoneNumberUtils;
import android.view.*;
import android.widget.*;

final class ContactDetails extends Dialog {
 final Phone p;
 final Ui u;
 final String name,number;
 final LinearLayout body,options;

 ContactDetails(Phone phone,String[] row){
  super(phone,phone.ui.dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
  p=phone;u=p.ui;
  name=row[1].isBlank()?"Unknown caller":row[1];number=row[2];
  LinearLayout page=column();
  GradientDrawable wash=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,u.dark?
    new int[]{0xff536781,0xff35445b,0xff171f2c,0xff0d1017}:
    new int[]{0xffc3d8ef,0xffdce8f6,0xffedf1f8,0xfff3f4f9});
  page.setBackground(wash);
  page.setForceDarkAllowed(false);
  page.setOnApplyWindowInsetsListener((v,w)->{
   var in=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
   v.setPadding(in.left+u.dp(16),in.top+u.dp(6),in.right+u.dp(16),in.bottom);
   return w;
  });
  var toolbar=new LinearLayout(p);toolbar.setGravity(Gravity.CENTER_VERTICAL);
  var back=u.image("back","Back",21,u.white);
  back.setBackground(u.glass(tint()));back.setOnClickListener(v->dismiss());
  toolbar.addView(back,u.dp(46),u.dp(46));
  toolbar.addView(new Space(p),new LinearLayout.LayoutParams(0,1,1));
  var editContact=u.label("Edit",16,u.white);editContact.setBackground(u.glass(tint()));
  editContact.setVisibility(View.INVISIBLE);toolbar.addView(editContact,u.dp(74),u.dp(44));
  page.addView(toolbar,-1,-2);
  var scroll=new ScrollView(p);
  body=column();body.setGravity(Gravity.CENTER_HORIZONTAL);
  body.setPadding(0,u.dp(2),0,u.dp(24));
  scroll.addView(body);page.addView(scroll,-1,-1);
  setContentView(page);
  var avatar=u.avatar(name,106);
  body.addView(avatar,u.dp(106),u.dp(106));
  var title=u.label(name,32,u.white);title.setTypeface(Typeface.create(Typeface.SANS_SERIF,600,false));title.setLetterSpacing(-.025f);
  title.setSingleLine(false);title.setMaxLines(3);title.setPadding(0,u.dp(12),0,u.dp(16));
  body.addView(title,-1,-2);
  if(!number.isBlank()){
   var actions=new LinearLayout(p);
   var call=quick("Calls","call");call.setOnClickListener(v->{dismiss();p.dispatch("call:"+number);});
   var message=quick("message","message");message.setOnClickListener(v->open(new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null))));
   var share=quick("share","share");
   share.setOnClickListener(v->{
    var menu=new PopupMenu(p,v,Gravity.END);
    menu.getMenu().add(0,1,0,"Share as text");
    menu.getMenu().add(0,2,1,"Share as vCard");
    menu.setOnMenuItemClickListener(item->{
     try{
      var send=CardShare.create(p,name,number,item.getItemId()==2);
      open(Intent.createChooser(send,"Share contact"));
     }catch(java.io.IOException e){p.message("Couldn’t create contact file.");}
     return true;
    });
    menu.show();
   });
   for(var action:new View[]{message,call,share}){
    var lp=new LinearLayout.LayoutParams(0,u.dp(64),1);
    if(actions.getChildCount()>0)lp.leftMargin=u.dp(9);
    actions.addView(action,lp);
   }
   body.addView(actions,-1,-2);
  }
  options=column();body.addView(options,-1,-2);
  if(!number.isBlank())card("phone",number);
  String snapshot=p.data;
  String key=row.length>4?row[4]:"";
  if(number.isEmpty()){
   card("Recent call",row[3]);
   return;
  }
  Posters.worker.execute(()->{
   String id=key.isBlank()?Posters.lookup(p,number):key;
   var photo=Posters.read(p,id);
   StringBuilder history=new StringBuilder();
   for(String line:snapshot.split("\n")){
    if(!line.startsWith("R\t"))continue;
    String[] f=line.split("\t",-1);
    if(f.length<5||f[2].isBlank()||!PhoneNumberUtils.compare(p,number,f[2]))continue;
    if(history.length()>0)history.append("\n");
    history.append(switch(f[3]){
     case "1"->"Incoming";case "2"->"Outgoing";case "3"->"Missed";
     case "4"->"Voicemail";case "5"->"Declined";case "6"->"Blocked";default->"Call";
    }).append("  ·  ").append(f[4]);
   }
   p.runOnUiThread(()->{
    if(!isShowing()||p.isDestroyed())return;
    if(photo!=null){
     var img=new ImageView(p);img.setImageBitmap(photo.image());img.setScaleType(ImageView.ScaleType.CENTER_CROP);
     img.setBackground(u.rounded(u.surface,53));img.setClipToOutline(true);
     body.removeView(avatar);body.addView(img,0,new LinearLayout.LayoutParams(u.dp(106),u.dp(106)));
    }
    if(!id.isBlank()){
     editContact.setVisibility(View.VISIBLE);
     editContact.setOnClickListener(v->p.editContact(id,name,number));
    }
    var edit=new LinearLayout(p);edit.setGravity(Gravity.CENTER_VERTICAL);
    edit.setBackground(panel());edit.setPadding(u.dp(14),0,u.dp(12),0);
    edit.addView(u.image(id.isBlank()?"add":"Contacts",null,25,u.blue),u.dp(30),u.dp(36));
    var link=u.label(id.isBlank()?"Add to Contacts":"Contact Photo & Poster",16,u.white);
    link.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);link.setPadding(u.dp(10),0,0,0);
    edit.addView(link,new LinearLayout.LayoutParams(0,-1,1));
    edit.addView(u.image("next",null,15,u.grey),u.dp(18),u.dp(22));
    edit.setOnClickListener(v->{
     if(id.isBlank())p.editContact("",name,number);
     else p.editor.open(id,name);
    });
    options.setPadding(0,u.dp(20),0,0);options.addView(edit,-1,u.dp(60));
    if(history.length()>0)card("Recent calls",history.toString());
   });
  });
 }
 LinearLayout column(){
  var v=new LinearLayout(p);v.setOrientation(LinearLayout.VERTICAL);return v;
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
  box.addView(u.image(icon,null,23,u.white),-1,u.dp(30));
  box.addView(u.label(text,13,u.white),-1,u.dp(21));
  return box;
 }
 void card(String heading,String value){
  var card=column();card.setBackground(panel());
  card.setPadding(u.dp(17),u.dp(13),u.dp(17),u.dp(13));
  var label=u.label(heading,14,u.white);label.setGravity(Gravity.START);card.addView(label);
  var text=u.label(value,17,heading.equals("phone")?u.blue:u.white);text.setSingleLine(false);text.setMaxLines(Integer.MAX_VALUE);
  text.setGravity(Gravity.START);text.setPadding(0,u.dp(5),0,0);text.setLineSpacing(u.dp(6),1);
  text.setTextIsSelectable(true);card.addView(text,-1,-2);
  var lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=u.dp(14);body.addView(card,lp);
 }
}
