package dev.ad.phone;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;

final class PosterEditor {
 final Phone p;
 String key,name;
 android.app.Dialog dialog;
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
   var photo=Posters.edit(p,id);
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
  var editor=new PosterStudio(p,key,name,photo,draft);
  dialog=editor;
  editor.setOnDismissListener(d->{if(dialog==d)dialog=null;});
  editor.show();
 }
 void choose(){
  try{p.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"),42);}
  catch(ActivityNotFoundException e){
   try{p.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*"),42);}
   catch(ActivityNotFoundException missing){p.message("Photo picker unavailable.");}
  }
 }
}
