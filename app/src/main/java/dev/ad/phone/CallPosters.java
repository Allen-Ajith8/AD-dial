package dev.ad.phone;

import android.content.Context;
import android.os.SystemClock;
import android.telephony.PhoneNumberUtils;
import android.util.LruCache;
import java.util.concurrent.*;

// A contact card, call placement and Telecom callbacks can all request the same photo.
final class CallPosters {
 record Result(Posters.Photo photo,boolean depth,int mode,float cut,float textPos,float textSize,float textSpacing){
  Result(Posters.Photo photo,boolean depth){
   this(photo,depth,Posters.MODE_AUTO,Posters.DEFAULT_CUT,Posters.DEFAULT_TEXT_POS,Posters.DEFAULT_TEXT_SIZE,Posters.DEFAULT_TEXT_SPACING);
  }
 }
 record Entry(long time,CompletableFuture<Result> result){}
 private static final ExecutorService loader=Executors.newFixedThreadPool(2);
 private static final LruCache<String,Entry> cache=new LruCache<>(3);
 private static String key(String number){return PhoneNumberUtils.stripSeparators(number);}
 static synchronized void clear(){cache.evictAll();}
 static synchronized void remember(Context ctx,String number,String id,Posters.Photo photo){
  if(number.isBlank()||photo==null||id.isBlank())return;
  cache.put(key(number),new Entry(SystemClock.elapsedRealtime(),CompletableFuture.completedFuture(result(ctx,id,photo))));
 }
 static Result result(Context ctx,String id,Posters.Photo photo){
  if(photo!=null)photo.image().prepareToDraw();
  var prefs=ctx.getSharedPreferences("depth",0);
  boolean enabled=photo!=null&&prefs.getBoolean(id,true);
  int mode=prefs.getInt("mode:"+id,prefs.getBoolean("manual:"+id,false)?Posters.MODE_MANUAL:Posters.MODE_AUTO);
  float cut=prefs.getFloat("cut:"+id,Posters.DEFAULT_CUT);
  float textPos=prefs.getFloat("textPos:"+id,Posters.DEFAULT_TEXT_POS);
  float textSize=prefs.getFloat("textSize:"+id,Posters.DEFAULT_TEXT_SIZE);
  float textSpacing=prefs.getFloat("textSpacing:"+id,Posters.DEFAULT_TEXT_SPACING);
  return new Result(photo,enabled,mode,cut,textPos,textSize,textSpacing);
 }
 static final String SLOT="ad-phone:background:";
 static Result fallback(Context ctx){
  String id=CallFilter.prefs(ctx).getString("background","");
  return id.startsWith(SLOT)?result(ctx,id,Posters.read(ctx,id)):new Result(null,false);
 }
 static synchronized CompletableFuture<Result> request(Context context,String number){
  String key=key(number);
  if(key.isBlank()&&CallFilter.prefs(context).getString("background","").isEmpty())return CompletableFuture.completedFuture(new Result(null,false));
  long now=SystemClock.elapsedRealtime();
  Entry previous=cache.get(key);
  if(previous!=null&&now-previous.time()<30000)return previous.result();
  Context app=context.getApplicationContext();
  var future=CompletableFuture.supplyAsync(()->{
   String id=Posters.lookup(app,number);
   var photo=Posters.read(app,id);
   return photo==null?fallback(app):result(app,id,photo);
  },loader).exceptionally(error->new Result(null,false));
  cache.put(key,new Entry(now,future));
  return future;
 }
}
