package dev.ad.phone;

import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.widget.*;
import java.util.*;

final class RecentEditor {
 record Entry(String label,String ids){}
 static List<Entry> entries(String[] rows){
  List<Entry> result=new ArrayList<>();
  for(String row:rows){
   var f=row.split("\t",-1);
   if(f.length<7||!(f[0].equals("person")||f[0].equals("miss"))||!f[6].matches("[0-9]+(,[0-9]+)*"))continue;
   String suffix=f[5].isEmpty()?"":" ("+f[5]+")";
   result.add(new Entry(f[1]+suffix+"\n"+f[3],f[6]));
  }
  return result;
 }
 static void show(Phone p){show(p,null);}
 static void show(Phone p,String initialIds){
  var entries=entries(p.ui.rows);
  if(entries.isEmpty()){p.message("No recent calls in this view.");return;}
  var list=new ListView(p);
  list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
  var labels=new ArrayList<String>();
  for(var entry:entries)labels.add(entry.label());
  list.setAdapter(new ArrayAdapter<>(p,android.R.layout.simple_list_item_multiple_choice,labels){
   public android.view.View getView(int i,android.view.View v,android.view.ViewGroup parent){
    var label=(CheckedTextView)super.getView(i,v,parent);
    label.setTextColor(p.ui.white);label.setTextSize(15);label.setSingleLine(false);label.setMaxLines(2);
    label.setHeight(p.ui.dp(62));return label;
   }
  });
  if(initialIds!=null&&!initialIds.isEmpty()){
   for(int i=0;i<entries.size();i++){
    if(entries.get(i).ids().equals(initialIds)){list.setItemChecked(i,true);break;}
   }
  }
  var body=new LinearLayout(p);body.setOrientation(1);
  var all=p.ui.label(list.getCheckedItemCount()==entries.size()?"Deselect All":"Select All",16,p.ui.blue);
  Runnable syncAll=()->all.setText(list.getCheckedItemCount()==entries.size()?"Deselect All":"Select All");
  all.setOnClickListener(v->{
   boolean select=list.getCheckedItemCount()!=entries.size();
   for(int i=0;i<entries.size();i++)list.setItemChecked(i,select);
   syncAll.run();
  });
  list.setOnItemClickListener((parent,view,pos,id)->syncAll.run());
  // Click-and-drag multi-select across rows (ODialer-style).
  list.setOnTouchListener(new android.view.View.OnTouchListener(){
   int startPos=-1,lastPos=-1;
   boolean targetChecked=true,dragging=false;
   float downX,downY;
   final int slop=android.view.ViewConfiguration.get(p).getScaledTouchSlop();
   public boolean onTouch(android.view.View v,MotionEvent e){
    int act=e.getActionMasked();
    int pos=list.pointToPosition((int)e.getX(),(int)e.getY());
    if(act==MotionEvent.ACTION_DOWN){
     downX=e.getX();downY=e.getY();
     startPos=pos;lastPos=pos;dragging=false;
     if(pos>=0)targetChecked=!list.isItemChecked(pos);
     return false;
    }
    if(act==MotionEvent.ACTION_MOVE){
     if(!dragging&&startPos>=0&&Math.abs(e.getY()-downY)>slop&&pos!=startPos){
      dragging=true;
      if(list.getParent()!=null)list.getParent().requestDisallowInterceptTouchEvent(true);
      list.setItemChecked(startPos,targetChecked);
      lastPos=startPos;
      list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
     }
     if(dragging&&pos>=0&&pos!=lastPos){
      int lo=Math.min(lastPos,pos),hi=Math.max(lastPos,pos);
      for(int i=lo;i<=hi;i++)if(i>=0&&i<entries.size())list.setItemChecked(i,targetChecked);
      lastPos=pos;
      list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
      syncAll.run();
      return true;
     }
     return dragging;
    }
    if(act==MotionEvent.ACTION_UP||act==MotionEvent.ACTION_CANCEL){
     boolean wasDragging=dragging;
     dragging=false;startPos=-1;lastPos=-1;
     if(wasDragging){syncAll.run();return true;}
    }
    return false;
   }
  });
  body.addView(all,-1,p.ui.dp(46));
  body.addView(list,-1,Math.min(p.getResources().getDisplayMetrics().heightPixels/2,p.ui.dp(64*entries.size())));
  p.showSheet(new ActionSheet(p,"Edit Recents",body,List.of(ActionSheet.Option.destructive("Delete Selected",()->{
   var ids=new LinkedHashSet<String>();
   for(int i=0;i<entries.size();i++)if(list.isItemChecked(i))Collections.addAll(ids,entries.get(i).ids.split(","));
   if(ids.isEmpty()){p.message("No calls selected.");return;}
   p.showSheet(new ActionSheet(p,"Remove "+ids.size()+" call log entries? This cannot be undone.",null,List.of(
    ActionSheet.Option.destructive("Delete",()->p.deleteCalls(String.join(",",ids))))));
  }))));
 }
}
