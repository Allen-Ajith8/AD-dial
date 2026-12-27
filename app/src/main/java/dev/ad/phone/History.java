package dev.ad.phone;

import android.provider.CallLog.Calls;
import android.widget.*;
import java.util.*;

final class History {
 final SettingsPage page;
 final Phone p;
 int type,generation;
 long day;
 String line;
 final String[] types={"All calls","Incoming","Outgoing","Missed","Voicemail","Declined","Blocked","Answered elsewhere"};
 record Row(String title,String number,long date,int type,long duration,long id){}
 History(SettingsPage page){this.page=page;p=page.p;}
 void render(){
  if(!p.granted(android.Manifest.permission.READ_CALL_LOG)){
   page.link(page.group("ACCESS"),"Allow Call History",()->p.dispatch("perm:r"));return;
  }
  var filters=page.group("FILTERS");
  page.link(filters,types[type],()->{
   var choices=new ArrayList<ActionSheet.Option>();
   for(int i=0;i<types.length;i++){
    int n=i;choices.add(ActionSheet.Option.of(types[i],type==i,()->{type=n;reset();}));
   }
   p.showSheet(new ActionSheet(p,"Call type",null,choices));
  });
  page.link(filters,day==0?"Choose date":java.text.DateFormat.getDateInstance().format(new Date(day)),()->{
   var date=new DatePicker(p);date.setCalendarViewShown(true);
   if(day!=0){var cal=Calendar.getInstance();cal.setTimeInMillis(day);date.updateDate(cal.get(1),cal.get(2),cal.get(5));}
   p.showSheet(new ActionSheet(p,"Choose date",date,List.of(ActionSheet.Option.of("Apply",()->{
    var cal=Calendar.getInstance();cal.clear();cal.set(date.getYear(),date.getMonth(),date.getDayOfMonth());
    day=cal.getTimeInMillis();reset();
   }))));
  });
  var accounts=Lines.available(p);
  if(!accounts.isEmpty())page.link(filters,line==null?"All lines":"Selected SIM",()->{
   var options=new ArrayList<ActionSheet.Option>();
   for(var h:accounts)options.add(ActionSheet.Option.of(Lines.label(p,h,accounts.indexOf(h)),h.getId().equals(line),()->{line=h.getId();reset();}));
   p.showSheet(new ActionSheet(p,"Line",null,options));
  });
  if(type!=0||day!=0||line!=null)page.link(filters,"Clear filters",()->{type=0;day=0;line=null;reset();});
  load(page.group("CALLS"),null);
 }
 void reset(){page.rebuild();page.scroll.scrollTo(0,0);}
 void load(LinearLayout group,Row after){
  int request=++generation;
  var args=new ArrayList<String>();var terms=new ArrayList<String>();
  if(type>0){terms.add(Calls.TYPE+"=?");args.add(""+type);}
  if(line!=null){terms.add(Calls.PHONE_ACCOUNT_ID+"=?");args.add(line);}
  if(day!=0){
   var end=Calendar.getInstance();end.setTimeInMillis(day);end.add(Calendar.DATE,1);
   terms.add("date>=? AND date<?");args.add(""+day);args.add(""+end.getTimeInMillis());
  }
  if(after!=null){
   terms.add("(date<? OR (date=? AND _id<?))");args.add(""+after.date);args.add(""+after.date);args.add(""+after.id);
  }
  var loading=page.u.label("Loading…",15,page.u.grey);group.addView(loading,-1,page.u.dp(48));
  Directory.worker.execute(()->{
   var rows=new ArrayList<Row>();boolean ok=false;
   try(var c=p.getContentResolver().query(Calls.CONTENT_URI.buildUpon().appendQueryParameter("limit","41").build(),
    new String[]{Calls.CACHED_NAME,Calls.NUMBER,Calls.DATE,Calls.TYPE,Calls.DURATION,Calls._ID,Calls.NUMBER_PRESENTATION},
    terms.isEmpty()?null:String.join(" AND ",terms),terms.isEmpty()?null:args.toArray(new String[0]),"date DESC, _id DESC")){
    if(c!=null){
     while(rows.size()<41&&c.moveToNext()){
      String n=c.getInt(6)==1?Core.safe(c.getString(1)):"";
      String name=n.isBlank()?"Private number":Core.safe(c.getString(0));
      rows.add(new Row(name.isBlank()?n:name,n,c.getLong(2),c.getInt(3),c.getLong(4),c.getLong(5)));
     }
     ok=true;
    }
   }catch(RuntimeException ignored){}
   String empty=ok?"No matching calls":"Call history unavailable";
   p.runOnUiThread(()->{
    if(request!=generation||!page.isShowing()||!page.screen.equals("History"))return;
    if(rows.isEmpty()){loading.setText(empty);return;}
    group.removeView(loading);
    for(var r:rows.subList(0,Math.min(40,rows.size()))){
     String typeLabel=r.type>0&&r.type<types.length?types[r.type]:"Call";
     String info=typeLabel+" · "+java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(r.date))+" · "+CallAlerts.talkTime(1000*r.duration);
     var v=page.u.label(r.title+"\n"+info,15,page.u.white);
     v.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);v.setSingleLine(false);
     int pad=page.u.dp(14);v.setPadding(pad,pad,pad,pad);
     v.setOnClickListener(x->p.showDetails(new String[]{"person",r.title,r.number,info}));
     if(group.getChildCount()>0)group.addView(page.divider());
     group.addView(v,-1,-2);
    }
    if(rows.size()>40){
     var more=page.u.label("Load older calls",16,page.u.blue);group.addView(more,-1,page.u.dp(54));
     more.setOnClickListener(x->{group.removeView(more);load(group,rows.get(39));});
    }
   });
  });
 }
}
