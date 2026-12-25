package dev.ad.phone;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;

final class PosterEditor {
 final Phone p;
 String key,name;
 AlertDialog dialog;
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
  var box=new LinearLayout(p);box.setOrientation(1);box.setGravity(17);
  var art=new PosterArt(name,true);art.update(photo);
  if(!draft)art.depth=p.getSharedPreferences("depth",0).getBoolean(key,true);
  var preview=new View(p);preview.setBackground(art);
  int h=Math.min(368,p.getResources().getConfiguration().screenHeightDp*44/100);
  box.addView(preview,u.dp(Math.round(h*.46f)),u.dp(h));
  if(photo!=null&&photo.mask()!=null){
   var depth=new Switch(p);depth.setText("Depth effect   ");depth.setChecked(art.depth);
   depth.setOnCheckedChangeListener((v,on)->{art.depth=on;art.invalidateSelf();});
   box.addView(depth,-2,u.dp(48));
  }
  var choose=new Button(p);choose.setText(photo==null?"Choose photo":"Change photo");
  choose.setOnClickListener(v->{
   try{p.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"),42);dialog.dismiss();}
   catch(ActivityNotFoundException e){p.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*"),42);dialog.dismiss();}
  });
  box.addView(choose);
  var scroll=new ScrollView(p);scroll.addView(box);
  String id=key;
  var builder=new AlertDialog.Builder(p).setTitle("Contact poster").setView(scroll).setNegativeButton("Close",null);
  if(photo!=null){
   builder.setPositiveButton("Save",(d,i)->{
    boolean depth=art.depth;
    Posters.worker.execute(()->{
     try{
      Posters.save(p,id,photo);
      p.getSharedPreferences("depth",0).edit().putBoolean(id,depth).apply();
      p.runOnUiThread(()->p.message("Contact poster saved"));
     }catch(Exception e){p.runOnUiThread(()->p.message("Couldn’t save photo"));}
    });
   });
   if(!draft)builder.setNeutralButton("Remove",(d,i)->Posters.worker.execute(()->{
    Posters.file(p,id).delete();
    p.getSharedPreferences("depth",0).edit().remove(id).apply();
   }));
  }

  dialog=builder.show();
 }
}
