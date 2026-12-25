package dev.ad.phone;
import android.content.Context;
import android.provider.*;
import android.text.format.DateUtils;
import java.util.*;
import static android.provider.ContactsContract.CommonDataKinds.Phone.*;

class Directory {
 static String read(Context ctx,boolean contacts,boolean logs){
  StringBuilder result=new StringBuilder();
  if(contacts)try(var c=ctx.getContentResolver().query(CONTENT_URI,new String[]{DISPLAY_NAME,NUMBER,STARRED,LOOKUP_KEY},null,null,DISPLAY_NAME+" COLLATE LOCALIZED")){
   Set<String> seen=new HashSet<>();
   while(c!=null&&c.moveToNext()){
    String n=Core.safe(c.getString(1)),name=Core.safe(c.getString(0));
    if(n.isBlank()||!seen.add(c.getString(3)+"\t"+n))continue;
    String line="\t"+(name.isBlank()?n:name)+"\t"+n+"\t0\t"+n+"\t"+Core.safe(c.getString(3))+"\n";
    result.append("C").append(line);
    if(c.getInt(2)!=0)result.append("F").append(line);
   }
  }catch(RuntimeException ignored){}
  if(logs)try(var c=ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter("limit","150").build(),new String[]{"name","number","type","date","presentation"},null,null,"date DESC")){
   while(c!=null&&c.moveToNext()){
    boolean allowed=c.getInt(4)==1;
    String n=allowed?Core.safe(c.getString(1)):"",name=allowed?Core.safe(c.getString(0)):"Private number";
    result.append("R\t").append(name.isBlank()?n:name).append("\t").append(n).append("\t").append(c.getInt(2)).append("\t")
      .append(DateUtils.getRelativeTimeSpanString(c.getLong(3),System.currentTimeMillis(),60000)).append("\n");
   }
  }catch(RuntimeException ignored){}
  return result.toString();
 }
}
