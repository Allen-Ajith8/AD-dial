package dev.ad.phone;

import android.telecom.Call;
import java.util.*;

final class Participants {
 static void show(Phone p,Telecom t,Call parent){
  if(t.primary!=parent)return;
  List<ActionSheet.Option> rows=new ArrayList<>();
  for(Call child:parent.getChildren()){
   String name=t.nameOf(child);
   rows.add(ActionSheet.Option.of(name,()->{
    if(t.primary!=parent||child.getParent()!=parent){p.message("Participant left");return;}
    List<ActionSheet.Option> choices=new ArrayList<>();
    for(int cap:new int[]{Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE,Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE}){
     if(!child.getDetails().can(cap))continue;
     boolean separate=cap==Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE;
     Runnable act=()->{
      if(t.primary!=parent||child.getParent()!=parent||!child.getDetails().can(cap)){p.message("Participant unavailable");return;}
      try{if(separate)child.splitFromConference();else child.disconnect();}
      catch(RuntimeException e){p.message("Carrier could not change the conference");}
     };
     choices.add(separate?ActionSheet.Option.of("Talk privately",act):ActionSheet.Option.destructive("Disconnect participant",act));
    }
    if(choices.isEmpty())p.message("Your carrier manages this participant");
    else p.showSheet(new ActionSheet(p,name,null,choices));
   }));
  }
  if(rows.isEmpty())p.message("No participants available");
  else p.showSheet(new ActionSheet(p,"Participants",null,rows));
 }
}
