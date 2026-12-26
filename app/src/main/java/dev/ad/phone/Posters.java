package dev.ad.phone;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.ContactsContract.PhoneLookup;
import android.util.AtomicFile;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.tensorflow.lite.Interpreter;

final class Posters {
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 record Photo(Bitmap image,Bitmap mask,PosterCrop crop){
  Photo(Bitmap image,Bitmap mask){this(image,mask,null);}
  Photo frame(PosterCrop crop){return new Photo(image,mask,crop);}
 }
 static String lookup(Context ctx,String number){
  if(number.isBlank())return "";
  try(var c=ctx.getContentResolver().query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode(number)),new String[]{PhoneLookup.LOOKUP_KEY},null,null,null)){
   if(c!=null&&c.moveToFirst())return Core.safe(c.getString(0));
  }catch(RuntimeException ignored){}
  return "";
 }
 static AtomicFile file(Context ctx,String key){
  if(key.isBlank())throw new IllegalArgumentException();
  return new AtomicFile(new File(ctx.getFilesDir(),"poster-"+java.util.UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8))));
 }
 static Photo read(Context ctx,String key){
  if(key.isBlank())return null;
  try(var in=new DataInputStream(file(ctx,key).openRead())){
   int size=in.readInt();
   if(size<=0||size>16000000)return null;
   byte[] data=new byte[size];in.readFully(data);
   Bitmap b=BitmapFactory.decodeByteArray(data,0,size);
   return b==null?null:new Photo(b,BitmapFactory.decodeStream(in),PosterCrop.read(ctx,key));
  }catch(IOException ignored){return null;}
 }
 static void save(Context ctx,String key,Photo photo)throws IOException{
  AtomicFile target=file(ctx,key);
  var bytes=new ByteArrayOutputStream();
  if(!photo.image.compress(Bitmap.CompressFormat.JPEG,92,bytes))throw new IOException();
  FileOutputStream stream=target.startWrite();
  try{
   var out=new DataOutputStream(stream);
   out.writeInt(bytes.size());bytes.writeTo(out);
   if(photo.mask!=null&&!photo.mask.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
   out.flush();target.finishWrite(stream);
  }catch(IOException|RuntimeException e){target.failWrite(stream);throw e;}
 }
 static Photo prepare(Context ctx,Uri uri)throws IOException{
  Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.getContentResolver(),uri),(d,i,s)->{
   d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
   int w=i.getSize().getWidth(),h=i.getSize().getHeight();
   double factor=Math.min(1,2048.0/Math.max(w,h));
   d.setTargetSize(Math.max(1,(int)(w*factor)),Math.max(1,(int)(h*factor)));
  });
  try{return new Photo(b,segment(ctx,b));}
  catch(IOException|RuntimeException|LinkageError e){return new Photo(b,null);}
 }
 static ByteBuffer buffer(int bytes){return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());}
 static Bitmap segment(Context ctx,Bitmap b)throws IOException{
  ByteBuffer model;
  try(var in=ctx.getAssets().open("portrait.tflite")){
   byte[] bytes=in.readAllBytes();model=buffer(bytes.length);model.put(bytes).rewind();
  }
  final int n=256,pixels=n*n;
  int[] rgb=new int[pixels];
  Bitmap.createScaledBitmap(b,n,n,true).getPixels(rgb,0,n,0,0,n,n);
  var input=buffer(pixels*12);
  for(int c:rgb)for(int shift=16;shift>=0;shift-=8)input.putFloat(((c>>shift)&255)/127.5f-1);
  input.rewind();
  var output=buffer(pixels*6*4);
  try(var engine=new Interpreter(model,new Interpreter.Options().setNumThreads(2))){
   engine.run(input,output);
  }
  output.rewind();
  // The six output logits start with background. Apply softmax before feathering.
  for(int i=0;i<pixels;i++){
   float bg=output.getFloat();double sum=0;
   for(int k=1;k<6;k++)sum+=Math.exp(output.getFloat()-bg);
   int alpha=(int)(255*Math.min(1,Math.max(0,(1-1/(1+sum)-.2)/.6)));
   rgb[i]=Color.argb(alpha,255,255,255);
  }
  return Bitmap.createBitmap(rgb,n,n,Bitmap.Config.ARGB_8888);
 }
}
