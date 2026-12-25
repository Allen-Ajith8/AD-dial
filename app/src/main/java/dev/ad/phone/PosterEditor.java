package dev.ad.phone;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.util.*;

final class PosterEditor {
 final Phone p;
 String key,name;
 ActionSheet dialog;
 int version;
 PosterEditor(Phone phone,Bundle b){
  p=phone;
  if(b!=null){key=b.getString("posterKey");name=b.getString("posterName");}
 }
 void saveState(Bundle b){b.putString("posterKey",key);b.putString("posterName",name);}
 void close(){version++;if(dialog!=null)dialog.dismiss();}
 void open(String id,String title){
  close();key=id;name=title;
  int token=version;
  Posters.worker.execute(()->{
   var photo=Posters.read(p,id);
   p.runOnUiThread(()->show(photo,false,token));
  });
 }
 void picked(Uri uri){
  if(key==null)return;
  int token=++version;
  p.message("Preparing contact poster…");
  Posters.worker.execute(()->{
   try{
    var photo=Posters.prepare(p,uri);
    p.runOnUiThread(()->show(photo,true,token));
   }catch(Exception e){p.runOnUiThread(()->p.message("Couldn’t read this photo. Try another image."));}
  });
 }
 void show(Posters.Photo photo,boolean draft,int token){
  if(token!=version||p.isDestroyed()||p.isFinishing()||p.ui.active)return;
  Ui u=p.ui;
  var box=new LinearLayout(p);box.setOrientation(LinearLayout.VERTICAL);box.setGravity(Gravity.CENTER_HORIZONTAL);
  box.setPadding(u.dp(16),u.dp(14),u.dp(16),u.dp(14));
  var art=new PosterArt(name,true);art.update(photo);
  if(!draft)art.depth=p.getSharedPreferences("depth",0).getBoolean(key,true);
  var frame=new FrameLayout(p);
  frame.setBackground(u.rounded(u.surface,18));
  frame.setClipToOutline(true);
  var preview=new View(p);preview.setBackground(art);
  frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
  int h=Math.min(300,p.getResources().getConfiguration().screenHeightDp*36/100);
  box.addView(frame,u.dp(Math.round(h*.48f)),u.dp(h));
  if(photo!=null&&photo.mask()!=null){
   var depth=new Switch(p);depth.setText("Depth effect   ");depth.setTextColor(u.white);
   depth.setChecked(art.depth);
   depth.setOnCheckedChangeListener((v,on)->{art.depth=on;art.invalidateSelf();});
   var dlp=new LinearLayout.LayoutParams(-2,u.dp(46));dlp.topMargin=u.dp(10);
   box.addView(depth,dlp);
  }
  String id=key;
  List<ActionSheet.Option> opts=new ArrayList<>();
  if(photo!=null){
   opts.add(ActionSheet.Option.of("Save Poster",()->{
    boolean depth=art.depth;
    Posters.worker.execute(()->{
     try{
      Posters.save(p,id,photo);
      p.getSharedPreferences("depth",0).edit().putBoolean(id,depth).apply();
      p.runOnUiThread(()->p.message("Contact poster saved"));
     }catch(Exception e){p.runOnUiThread(()->p.message("Couldn’t save photo"));}
    });
   }));
  }
  opts.add(ActionSheet.Option.of(photo==null?"Choose Photo":"Change Photo",()->{
   try{p.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"),42);}
   catch(ActivityNotFoundException e){p.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*"),42);}
  }));
  if(photo!=null&&!draft){
   opts.add(ActionSheet.Option.destructive("Remove Poster",()->Posters.worker.execute(()->{
    Posters.file(p,id).delete();
    p.getSharedPreferences("depth",0).edit().remove(id).apply();
   })));
  }
  dialog=new ActionSheet(p,"Contact Poster",box,opts);
  dialog.setOnDismissListener(d->{if(dialog==d)dialog=null;});
  dialog.show();
 }
}
