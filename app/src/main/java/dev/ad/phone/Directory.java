package dev.ad.phone;
import android.content.Context;
import android.provider.*;
import android.text.format.DateUtils;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static android.provider.ContactsContract.CommonDataKinds.Phone.*;

class Directory {
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 static final AtomicLong generation=new AtomicLong();
 record Snapshot(String key,String body){}
 static volatile Snapshot cached;

 static String permKey(boolean contacts,boolean logs){
  return (contacts?"p":"")+(logs?"r":"");
 }

 static String cacheKey(Context ctx,boolean contacts,boolean logs){
  String base=permKey(contacts,logs);
  return contacts?base+"|"+ContactAccounts.filterSignature(ctx):base;
 }

 static AtomicFile cacheFile(Context ctx){
  return new AtomicFile(new File(ctx.getFilesDir(),"directory.cache"));
 }

 static synchronized String loadCache(Context ctx,boolean contacts,boolean logs){
  String key=cacheKey(ctx,contacts,logs);
  if(permKey(contacts,logs).isEmpty())return "";
  if(cached!=null&&key.equals(cached.key()))return cached.body();
  try{
   byte[] bytes=cacheFile(ctx).readFully();
   String text=new String(bytes,StandardCharsets.UTF_8);
   int nl=text.indexOf('\n');
   if(nl>=0&&text.substring(0,nl).equals(key)){
    String body=text.substring(nl+1);
    cached=new Snapshot(key,body);
    return body;
   }
  }catch(IOException|RuntimeException ignored){}
  return "";
 }

 static synchronized void saveCache(Context ctx,boolean contacts,boolean logs,String data,long token){
  if(token!=generation.get())return;
  String key=cacheKey(ctx,contacts,logs);
  cached=new Snapshot(key,data);
  AtomicFile target=cacheFile(ctx);
  FileOutputStream out=null;
  try{
   out=target.startWrite();
   out.write((key+"\n"+data).getBytes(StandardCharsets.UTF_8));
   out.flush();
   target.finishWrite(out);
  }catch(IOException|RuntimeException e){
   if(out!=null)target.failWrite(out);
  }
 }

 static String badges(int features){
  String network=(features&CallLog.Calls.FEATURES_WIFI)!=0?"Wi-Fi  ":
   (features&CallLog.Calls.FEATURES_VOLTE)!=0?"VoLTE  ":"";
  return network+((features&CallLog.Calls.FEATURES_HD_CALL)!=0?"HD  ":"");
 }
 static void loadUnfilteredNames(Context ctx,boolean domestic,Map<String,String> saved){
  Set<String> locked=new HashSet<>();
  try(var c=ctx.getContentResolver().query(CONTENT_URI,
    new String[]{DISPLAY_NAME,NUMBER,ContactsContract.RawContacts.ACCOUNT_TYPE,ContactsContract.RawContacts.ACCOUNT_NAME},
    null,null,null)){
   while(c!=null&&c.moveToNext()){
    String n=Core.safe(c.getString(1)),name=Core.safe(c.getString(0));
    if(n.isBlank()||name.isBlank())continue;
    String key=CallerNames.key(n,domestic);
    if(key.isEmpty())continue;
    if(ContactAccounts.isPrimaryAccount(ctx,c.getString(2),c.getString(3))){
     saved.put(key,name);
     locked.add(key);
    }else if(!locked.contains(key)){
     saved.putIfAbsent(key,name);
    }
   }
  }catch(RuntimeException ignored){}
 }
 static String read(Context ctx,boolean contacts,boolean logs){
  StringBuilder result=new StringBuilder();
  boolean domestic=logs&&CallerNames.india(ctx);
  Map<String,String> saved=new HashMap<>();
  var names=CallerNames.prefs(ctx);
  long now=System.currentTimeMillis();
  CallerNames.prune(names,now);
  ContactAccounts.Filter filter=contacts?ContactAccounts.buildPhoneFilter(ctx):null;
  boolean hasPrimary=contacts&&ContactAccounts.hasPrimary(ctx);
  if(contacts&&(filter==null||!filter.empty())){
   String sel=filter==null?null:filter.selection();
   String[] args=filter==null?null:filter.args();
   try(var c=ctx.getContentResolver().query(CONTENT_URI,
     new String[]{DISPLAY_NAME,NUMBER,STARRED,LOOKUP_KEY,CONTACT_ID,ContactsContract.RawContacts.ACCOUNT_TYPE,ContactsContract.RawContacts.ACCOUNT_NAME},
     sel,args,DISPLAY_NAME+" COLLATE LOCALIZED")){
    List<String[]> primaryRows=new ArrayList<>();
    List<String[]> otherRows=new ArrayList<>();
    while(c!=null&&c.moveToNext()){
     String n=Core.safe(c.getString(1)),name=Core.safe(c.getString(0));
     if(n.isBlank())continue;
     String[] entry=new String[]{name,n,Integer.toString(c.getInt(2)),Core.safe(c.getString(3)),Long.toString(c.getLong(4))};
     if(hasPrimary&&ContactAccounts.isPrimaryAccount(ctx,c.getString(5),c.getString(6)))primaryRows.add(entry);
     else otherRows.add(entry);
    }
    Set<String> seen=new HashSet<>();
    Set<String> primaryNums=new HashSet<>();
    for(int pass=0;pass<2;pass++){
     List<String[]> batch=pass==0?primaryRows:otherRows;
     for(String[] e:batch){
      String name=e[0],n=e[1],lookup=e[3],contactId=e[4];
      boolean starred=!"0".equals(e[2]);
      String norm=android.telephony.PhoneNumberUtils.stripSeparators(n);
      if(norm.isEmpty())norm=n.trim();
      if(pass==0)primaryNums.add(norm);
      else if(hasPrimary&&primaryNums.contains(norm))continue;
      boolean newById=seen.add(contactId+"\t"+norm);
      boolean newByLookup=lookup.isEmpty()||seen.add(lookup+"\t"+norm);
      if(!newById||!newByLookup)continue;
      if(filter==null&&!hasPrimary&&logs&&!name.isBlank()){
       String key=CallerNames.key(n,domestic);
       if(!key.isEmpty())saved.putIfAbsent(key,name);
      }
      String line="\t"+(name.isBlank()?n:name)+"\t"+n+"\t0\t"+n+"\t"+lookup+"\n";
      result.append("C").append(line);
      if(starred)result.append("F").append(line);
     }
    }
   }catch(RuntimeException ignored){}
  }
  if(contacts&&logs&&(filter!=null||hasPrimary))loadUnfilteredNames(ctx,domestic,saved);
  if(logs)appendLog(ctx,result,domestic,saved);
  return result.toString();
 }
 static String refreshLog(Context ctx,String previous){
  boolean domestic=CallerNames.india(ctx);
  boolean useUnfiltered=ContactAccounts.isFiltering(ctx)||ContactAccounts.hasPrimary(ctx);
  Map<String,String> saved=new HashMap<>();
  StringBuilder result=new StringBuilder();
  for(String row:previous.split("\n")){
   if(row.startsWith("R\t"))break;
   if(row.isEmpty())continue;
   result.append(row).append('\n');
   if(!useUnfiltered){
    String[] f=row.split("\t",-1);
    if(f.length>=3&&f[0].equals("C")){
     String key=CallerNames.key(f[2],domestic);
     if(!key.isEmpty()&&!f[1].equals(f[2]))saved.putIfAbsent(key,f[1]);
    }
   }
  }
  if(useUnfiltered)loadUnfilteredNames(ctx,domestic,saved);
  return appendLog(ctx,result,domestic,saved)?result.toString():null;
 }
 static boolean appendLog(Context ctx,StringBuilder result,boolean domestic,Map<String,String> saved){
  var names=CallerNames.prefs(ctx);
  long now=System.currentTimeMillis();
  try(var c=ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter("limit","300").build(),new String[]{"name","number","type","date","presentation","_id",CallLog.Calls.POST_DIAL_DIGITS,CallLog.Calls.FEATURES},null,null,"date DESC, _id DESC")){
   if(c==null)return false;
   while(c!=null&&c.moveToNext()){
    boolean allowed=c.getInt(4)==1;
    String n=allowed?Core.safe(c.getString(1)):"",name=allowed?Core.safe(c.getString(0)):"Private number";
    String key=CallerNames.key(n,domestic);
    if(!key.isEmpty())name=CallerNames.recent(saved.get(key),name,n,CallerNames.cached(names,key,now));
    String post=Core.safe(c.getString(6));
    if(!n.isBlank()&&post.matches("[,;][0-9*#,;]*")&&!n.contains(",")&&!n.contains(";"))n+=post;
    result.append("R\t").append(name.isBlank()?n:name).append("\t").append(n).append("\t").append(c.getInt(2)).append("\t")
      .append(badges(c.getInt(7))).append(DateUtils.getRelativeTimeSpanString(c.getLong(3),System.currentTimeMillis(),60000)).append("\t").append(c.getLong(5)).append("\n");
   }
  }catch(RuntimeException ignored){return false;}
  return true;
 }
}
