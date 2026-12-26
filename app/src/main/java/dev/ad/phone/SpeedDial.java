package dev.ad.phone;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class SpeedDial {
 static SharedPreferences store(Context c){return c.getSharedPreferences("speed",0);}
 static String number(Context c,int slot){return store(c).getString("n"+slot,"");}
 static void assign(Context c,int slot,String name,String number){
  if(slot<2||slot>9)throw new IllegalArgumentException();
  store(c).edit().putString("n"+slot,number).putString("label"+slot,name).apply();
 }
 static boolean hold(Phone p,int slot){
  if(p.ui.active||!p.ui.digits.isEmpty())return false;
  String n=number(p,slot);
  if(n.isEmpty()){p.settings();if(p.settingsPage!=null)p.settingsPage.navigate("Speed Dial");}
  else p.dispatch("call:"+n);
  return true;
 }
 static void grid(SettingsPage s){
  var p=s.p;var u=s.u;
  s.hint("Assign a number, then hold its key on an empty keypad to call. Hold 1 for voicemail.");
  for(int start=1;start<=7;start+=3){
   var row=new LinearLayout(p);s.body.addView(row,-1,u.dp(132));
   for(int i=start;i<start+3;i++){
    int slot=i;
    String name=store(p).getString("label"+i,"");
    var box=new LinearLayout(p);box.setGravity(Gravity.CENTER);box.setOrientation(1);
    var key=u.label(""+i,28,u.white);key.setBackground(u.rounded(u.surface,38));
    box.addView(key,u.dp(74),u.dp(74));
    box.addView(u.label(i==1?"Voicemail":name.isBlank()?"Add":name,14,i>1&&name.isBlank()?u.blue:u.white),-1,u.dp(34));
    if(i>1){
     Motion.attachPress(box,.94f,.8f);
     box.setOnClickListener(v->choose(s,slot));
    }
    row.addView(box,new LinearLayout.LayoutParams(0,-1,1));
   }
  }
 }
 static void choose(SettingsPage s,int slot){
  var p=s.p;var u=s.u;
  var content=new LinearLayout(p);content.setOrientation(1);
  var field=new EditText(p);field.setSingleLine();field.setHint("Search or enter a number");
  field.setTextColor(u.white);field.setHintTextColor(u.grey);field.setPadding(u.dp(16),0,u.dp(12),0);
  content.addView(field,-1,u.dp(52));
  var list=new ListView(p);
  var options=new ArrayList<ActionSheet.Option>();
  var old=number(p,slot);
  if(!old.isEmpty())options.add(ActionSheet.Option.destructive("Remove assignment",()->{assign(p,slot,"","");s.rebuild();}));
  options.add(ActionSheet.Option.of("Use typed number",()->save(s,slot,"",field.getText().toString())));
  var sheet=new ActionSheet(p,"Speed dial "+slot+(old.isEmpty()?"":" · "+old),content,options);
  var rows=new ArrayList<String[]>();
  for(String line:p.data.split("\n"))if(line.startsWith("C\t")){
   var f=line.split("\t",-1);if(f.length>=3)rows.add(f);
  }
  var matches=new ArrayList<>(rows);
  var adapter=new BaseAdapter(){
   public int getCount(){return matches.size();}
   public String[] getItem(int i){return matches.get(i);}
   public long getItemId(int i){return i;}
   public View getView(int i,View v,ViewGroup parent){
    var f=matches.get(i);var label=u.label(f[1]+"\n"+f[2],15,u.white);
    label.setSingleLine(false);label.setMaxLines(2);label.setHeight(u.dp(58));return label;
   }
  };
  list.setAdapter(adapter);
  list.setOnItemClickListener((v,item,i,id)->{var f=matches.get(i);sheet.dismiss();save(s,slot,f[1],f[2]);});
  if(rows.isEmpty())field.setHint("Enter a phone number");
  else content.addView(list,-1,u.dp(174));
  field.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence a,int b,int c,int d){}
   public void onTextChanged(CharSequence a,int b,int c,int d){}
   public void afterTextChanged(android.text.Editable a){
    String q=a.toString().trim().toLowerCase(Locale.ROOT);
    matches.clear();
    for(var f:rows)if(f[1].toLowerCase(Locale.ROOT).contains(q)||f[2].contains(q))matches.add(f);
    adapter.notifyDataSetChanged();
   }
  });
  p.showSheet(sheet);
 }
 static void save(SettingsPage s,int slot,String name,String raw){
  String n=raw.replaceAll("[ ()\\-.]","");
  if(!n.matches("\\+?[0-9]{3,20}([,;][0-9*#,;]+)?")||s.p.emergency(n)){
   s.p.message("Choose a regular phone number.");return;
  }
  assign(s.p,slot,name.isBlank()?n:name,n);s.rebuild();
 }
}
