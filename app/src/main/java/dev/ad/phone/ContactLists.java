package dev.ad.phone;

import android.content.*;
import android.widget.*;
import java.util.*;

final class ContactLists {
 record Person(String key,String name,List<String> phones){
  String label(){return name+"\n"+String.join(", ",phones);}
  String vcard(){
   StringBuilder s=new StringBuilder("BEGIN:VCARD\r\nVERSION:3.0\r\n");
   s.append(CardShare.fold("FN:"+CardShare.escape(name))).append(CardShare.fold("N:"+CardShare.escape(name)+";;;;"));
   for(String number:phones)s.append(CardShare.fold("TEL;TYPE=VOICE:"+CardShare.escape(number)));
   return s.append("END:VCARD\r\n").toString();
  }
 }
 static List<Person> people(String data){
  var result=new LinkedHashMap<String,Person>();
  for(String row:data.split("\n")){
   if(!row.startsWith("C\t"))continue;
   var f=row.split("\t",-1);
   if(f.length<6||f[5].isBlank()||f[2].isBlank())continue;
   var person=result.computeIfAbsent(f[5],key->new Person(key,f[1],new ArrayList<>()));
   if(!person.phones.contains(f[2]))person.phones.add(f[2]);
  }
  return new ArrayList<>(result.values());
 }
 static void open(Phone p,String group){
  if(!p.granted(android.Manifest.permission.READ_CONTACTS)){p.dispatch("perm:p");return;}
  var all=people(p.data);
  if(all.isEmpty()){p.message("No contacts loaded");return;}
  var store=p.getSharedPreferences("groups",0);
  if(group==null){
   var options=new ArrayList<ActionSheet.Option>();
   options.add(ActionSheet.Option.of("Select contacts",()->open(p,"")));
   options.add(ActionSheet.Option.of("New group",()->{
    var name=new EditText(p);name.setHint("Group name");name.setTextColor(p.ui.white);name.setHintTextColor(p.ui.grey);name.setSingleLine();
    p.showSheet(new ActionSheet(p,"New local group",name,List.of(ActionSheet.Option.of("Choose members",()->{
     String text=name.getText().toString().trim();
     if(text.isEmpty()||store.contains(text)){p.message("Enter a unique group name");return;}
     open(p,text);
    }))));
   }));
   for(String key:new TreeSet<>(store.getAll().keySet()))options.add(ActionSheet.Option.of(key,()->open(p,key)));
   p.showSheet(new ActionSheet(p,"Groups on this phone",null,options));return;
  }
  Set<String> members=group.isEmpty()?Set.of():store.getStringSet(group,Set.of());
  all.sort(Comparator.comparing(a->!members.contains(a.key)));
  var list=new ListView(p);list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
  list.setAdapter(new ArrayAdapter<>(p,android.R.layout.simple_list_item_multiple_choice,all.stream().map(Person::label).toList()){
   public android.view.View getView(int i,android.view.View v,android.view.ViewGroup parent){
    var row=(CheckedTextView)super.getView(i,v,parent);
    row.setTextColor(p.ui.white);row.setTextSize(15);row.setSingleLine(false);row.setMaxLines(2);row.setHeight(p.ui.dp(62));return row;
   }
  });
  for(int i=0;i<all.size();i++)if(members.contains(all.get(i).key))list.setItemChecked(i,true);
  var body=new LinearLayout(p);body.setOrientation(1);body.addView(list,-1,p.ui.dp(285));
  var actions=new ArrayList<ActionSheet.Option>();
  if(!group.isEmpty())actions.add(ActionSheet.Option.of("Save members",()->{
   var ids=new HashSet<String>();
   for(int i=0;i<all.size();i++)if(list.isItemChecked(i))ids.add(all.get(i).key);
   store.edit().putStringSet(group,ids).apply();p.message("Saved "+ids.size()+" members");
  }));
  actions.add(ActionSheet.Option.of("Share selected as vCard",()->{
   var selected=new ArrayList<Person>();
   for(int i=0;i<all.size();i++)if(list.isItemChecked(i))selected.add(all.get(i));
   if(selected.isEmpty()){p.message("Select at least one contact");return;}
   Directory.worker.execute(()->{
    try{
     var text=new StringBuilder();for(var person:selected)text.append(person.vcard());
     var send=CardShare.export(p,text.toString());
     p.runOnUiThread(()->{
      if(Phone.visible==p&&!p.ui.active)try{p.startActivity(Intent.createChooser(send,"Share "+selected.size()+" contacts"));}
      catch(RuntimeException e){p.message("Sharing unavailable");}
     });
    }catch(Exception e){p.runOnUiThread(()->p.message("Export failed"));}
   });
  }));
  if(store.contains(group))actions.add(ActionSheet.Option.destructive("Delete group",()->p.showSheet(new ActionSheet(p,
    "Remove "+group+"? Contacts will be kept.",null,List.of(ActionSheet.Option.destructive("Delete group",()->store.edit().remove(group).apply()))))));
  p.showSheet(new ActionSheet(p,group.isEmpty()?"Select contacts":group,body,actions));
 }
}
