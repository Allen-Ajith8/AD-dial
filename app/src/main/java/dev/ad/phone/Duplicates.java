package dev.ad.phone;

import android.content.*;
import android.provider.ContactsContract.*;
import java.util.*;

final class Duplicates {
 record Pair(ContactLists.Person a,ContactLists.Person b,String number){}
 static List<Pair> find(List<ContactLists.Person> people){
  var seen=new HashMap<String,ContactLists.Person>();
  var pairs=new ArrayList<Pair>();
  for(var person:people)for(String raw:person.phones()){
   String number=raw.replaceAll("[ ()\\-.]","");
   if(!number.matches("[+]?[0-9]{7,15}"))continue;
   var previous=seen.putIfAbsent(number,person);
   if(previous!=null&&!previous.key().equals(person.key()))pairs.add(new Pair(previous,person,number));
  }
  return pairs;
 }
 static void review(Phone p){
  if(!p.granted(android.Manifest.permission.READ_CONTACTS)){p.dispatch("perm:p");return;}
  var options=new ArrayList<ActionSheet.Option>();
  for(var pair:find(ContactLists.people(p.data))){
   String title=pair.a.name()+" + "+pair.b.name();
   options.add(ActionSheet.Option.of(title,()->p.showSheet(new ActionSheet(p,
    "Link these contacts in Android? Both source records will be kept.\n\n"+pair.a.label()+"\n\n"+pair.b.label(),null,List.of(
     ActionSheet.Option.of("Link contacts",()->link(p,pair)))))));
  }
  if(options.isEmpty())p.message("No shared phone numbers found");
  else p.showSheet(new ActionSheet(p,"Review shared numbers",null,options));
 }
 static long raw(Phone p,ContactLists.Person person,String number){
  long contact=ContactEdit.resolveContactId(p,person.key());
  if(contact<0)throw new IllegalStateException();
  try(var c=p.getContentResolver().query(Data.CONTENT_URI,new String[]{Data.RAW_CONTACT_ID,Data.DATA1},
    Data.CONTACT_ID+"=? AND "+Data.MIMETYPE+"=?",new String[]{""+contact,CommonDataKinds.Phone.CONTENT_ITEM_TYPE},null)){
   while(c!=null&&c.moveToNext())if(number.equals(Objects.toString(c.getString(1),"").replaceAll("[ ()\\-.]","")))return c.getLong(0);
  }
  throw new IllegalStateException();
 }
 static void link(Phone p,Pair pair){
  if(!p.granted(android.Manifest.permission.WRITE_CONTACTS)){
   p.requestPermissions(new String[]{android.Manifest.permission.WRITE_CONTACTS},90);p.message("Allow editing and review the pair again");return;
  }
  Directory.worker.execute(()->{
   try{
    long first=raw(p,pair.a,pair.number),second=raw(p,pair.b,pair.number);
    if(first==second)throw new IllegalStateException();
    ContentValues values=new ContentValues();
    values.put(AggregationExceptions.TYPE,AggregationExceptions.TYPE_KEEP_TOGETHER);
    values.put(AggregationExceptions.RAW_CONTACT_ID1,first);
    values.put(AggregationExceptions.RAW_CONTACT_ID2,second);
    if(p.getContentResolver().update(AggregationExceptions.CONTENT_URI,values,null,null)<1)throw new IllegalStateException();
    CallPosters.clear();p.runOnUiThread(()->{if(!p.isDestroyed()){p.reload();p.message("Contacts linked");}});
   }catch(RuntimeException e){p.runOnUiThread(()->p.message("Unable to link. Check the contacts and permissions."));}
  });
 }
}
