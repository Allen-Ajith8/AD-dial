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
  write(target,bytes,photo.mask);
 }
 static Photo edit(Context ctx,String key){
  Photo saved=read(ctx,key);
  if(saved==null)return null;
  try{return new Photo(saved.image,segment(ctx,saved.image),saved.crop);}
  catch(IOException|RuntimeException|LinkageError unavailable){return saved;}
 }
 static void saveMask(Context ctx,String key,Bitmap mask)throws IOException{
  AtomicFile target=file(ctx,key);
  var bytes=new ByteArrayOutputStream();
  try(var in=new DataInputStream(target.openRead())){
   int size=in.readInt();
   if(size<=0||size>16000000)throw new IOException();
   byte[] data=new byte[size];in.readFully(data);bytes.write(data);
  }
  write(target,bytes,mask);
 }
 static void write(AtomicFile target,ByteArrayOutputStream bytes,Bitmap mask)throws IOException{
  FileOutputStream stream=target.startWrite();
  try{
   var out=new DataOutputStream(stream);
   out.writeInt(bytes.size());bytes.writeTo(out);
   if(mask!=null&&!mask.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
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
  for(int c:rgb)for(int shift=16;shift>=0;shift-=8)input.putFloat(((c>>shift)&255)/255f);
  input.rewind();
  var output=buffer(128*128*16*4);
  try(var engine=new Interpreter(model,new Interpreter.Options().setNumThreads(2))){
   engine.run(input,output);
  }
  float[] weights=new float[65],features=new float[16];
  try(var stream=ctx.getAssets().open("portrait-head.bin")){
   ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(weights);
  }
  output.rewind();
  var map=output.asFloatBuffer();
  // MediaPipe's final stride-2 transpose convolution has no overlapping tiles.
  int foreground=0;
  for(int y=0;y<128;y++)for(int x=0;x<128;x++){
   map.get(features);
   for(int k=0;k<4;k++){
    float logit=weights[64];
    for(int i=0;i<16;i++)logit+=features[i]*weights[k*16+i];
    float prob=(float)(1/(1+Math.exp(-logit)));
    float edge=Math.min(1,Math.max(0,(prob-.28f)/.44f));
    int alpha=Math.round(255*edge*edge*(3-2*edge));
    if(alpha>160)foreground++;
    rgb[(y*2+k/2)*n+x*2+k%2]=Color.argb(alpha,255,255,255);
   }
  }
  if(foreground<pixels/100||foreground>pixels*.98f)return null;
  // Smooth the 2x2 non-overlapping transpose-conv tiles with a separable [1, 2, 1] pass.
  int[] temp=new int[pixels];
  for(int y=0;y<n;y++){
   int row=y*n;
   for(int x=0;x<n;x++){
    int a0=Color.alpha(rgb[row+Math.max(0,x-1)]);
    int a1=Color.alpha(rgb[row+x]);
    int a2=Color.alpha(rgb[row+Math.min(n-1,x+1)]);
    temp[row+x]=(a0+a1*2+a2+2)>>2;
   }
  }
  for(int y=0;y<n;y++){
   int r0=Math.max(0,y-1)*n,r1=y*n,r2=Math.min(n-1,y+1)*n;
   for(int x=0;x<n;x++){
    int a=(temp[r0+x]+temp[r1+x]*2+temp[r2+x]+2)>>2;
    rgb[r1+x]=Color.argb(a,255,255,255);
   }
  }
  return Bitmap.createBitmap(rgb,n,n,Bitmap.Config.ARGB_8888);
 }
}
