package dev.ad.phone;
import android.content.*;
import android.net.Uri;
import android.provider.MediaStore.Audio.Media;
import java.util.*;

final class Recordings {
 static void load(SettingsPage page){
  Phone p=page.p;
  var group=page.group("SAVED ON THIS PHONE");
  var status=page.u.label("Loading…",15,page.u.grey);
  group.addView(status,-1,page.u.dp(52));
  Directory.worker.execute(()->{
   var files=new LinkedHashMap<Uri,String>();
   boolean failed=false;
   try(var c=p.getContentResolver().query(Media.EXTERNAL_CONTENT_URI,
     new String[]{Media._ID,Media.DATE_ADDED,Media.DURATION},
     Media.RELATIVE_PATH+"=? AND "+Media.OWNER_PACKAGE_NAME+"=? AND "+Media.IS_PENDING+"=0",
     new String[]{"Recordings/AD Phone/",p.getPackageName()},Media.DATE_ADDED+" DESC")){
    if(c==null)failed=true;
    else while(c.moveToNext()){
     String date=android.text.format.DateUtils.formatDateTime(p,c.getLong(1)*1000,android.text.format.DateUtils.FORMAT_SHOW_DATE|android.text.format.DateUtils.FORMAT_SHOW_TIME|android.text.format.DateUtils.FORMAT_SHOW_YEAR);
     files.put(ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI,c.getLong(0)),date+" · "+CallAlerts.talkTime(c.getLong(2)));
    }
   }catch(RuntimeException e){failed=true;}
   String empty=failed?"Couldn’t read recordings":"No recordings yet";
   p.runOnUiThread(()->{
    if(!page.screen.equals("Recordings"))return;
    if(files.isEmpty()){status.setText(empty);return;}
    group.removeAllViews();
    files.forEach((uri,label)->page.link(group,label,()->p.showSheet(new ActionSheet(p,label,null,List.of(
     ActionSheet.Option.of("Play",()->open(p,uri,false)),ActionSheet.Option.of("Share",()->open(p,uri,true)))))));
   });
  });
 }
 static void open(Phone p,Uri uri,boolean share){
  var i=share?new Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM,uri)
   :new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"audio/mp4");
  i.setClipData(ClipData.newRawUri("Recording",uri));
  i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  try{p.startActivity(Intent.createChooser(i,share?"Share recording":"Play recording"));}
  catch(RuntimeException e){p.message("Recording unavailable");}
 }
}
