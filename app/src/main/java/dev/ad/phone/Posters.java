package dev.ad.phone;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.net.Uri;
import android.provider.ContactsContract.PhoneLookup;
import android.util.AtomicFile;
import android.util.Log;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.*;
import org.tensorflow.lite.Interpreter;

final class Posters {
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 static final int HYBRID_MAGIC=-2;
 static final int MODE_AUTO=0, MODE_MATTE=1, MODE_DEPTH=2, MODE_MANUAL=3;
 static final float DEFAULT_CUT=0.55f;
 static final float DEFAULT_SOFT=0.045f;
 static final float DEFAULT_TEXT_POS=0f;
 static final float DEFAULT_TEXT_SIZE=1.0f;
 static final float DEFAULT_TEXT_SPACING=-0.035f;

 record Photo(Bitmap image,Bitmap mask,Bitmap depth,PosterCrop crop){
  Photo(Bitmap image,Bitmap mask){this(image,mask,null,null);}
  Photo(Bitmap image,Bitmap mask,PosterCrop crop){this(image,mask,null,crop);}
  Photo frame(PosterCrop crop){return new Photo(image,mask,depth,crop);}
  boolean hasAnyMask(){return mask!=null||depth!=null;}
  boolean hasDepth(){return depth!=null;}
  boolean hasMatte(){return mask!=null;}
  boolean isHybrid(){return mask!=null&&depth!=null;}
 }

 static float smoothstep(float lo,float hi,float x){
  float t=Math.min(1f,Math.max(0f,(x-lo)/Math.max(1e-4f,hi-lo)));
  return t*t*(3f-2f*t);
 }

 static float computeAutoCut(Bitmap depthMap){
  if(depthMap==null)return DEFAULT_CUT;
  int w=depthMap.getWidth(),h=depthMap.getHeight(),n=w*h;
  if(n<=0)return DEFAULT_CUT;
  int[] px=new int[n];
  depthMap.getPixels(px,0,w,0,0,w,h);
  int[] hist=new int[256];
  double sum=0;
  for(int c:px){
   int v=Color.red(c);
   hist[v]++;
   sum+=v;
  }
  double sumB=0,maxVar=-1;
  int wB=0,best=Math.round(DEFAULT_CUT*255f);
  for(int t=0;t<256;t++){
   wB+=hist[t];
   if(wB==0)continue;
   int wF=n-wB;
   if(wF==0)break;
   sumB+=t*hist[t];
   double mB=sumB/wB;
   double mF=(sum-sumB)/wF;
   double var=(double)wB*(double)wF*(mB-mF)*(mB-mF);
   if(var>maxVar){maxVar=var;best=t;}
  }
  float cut=best/255f;
  return Math.max(0.32f,Math.min(0.82f,cut));
 }

 static Bitmap fuseMask(Bitmap matte,Bitmap depth,int mode,float cut,float softness){
  if(matte==null&&depth==null)return null;
  if(mode==MODE_MATTE||depth==null)return matte;
  if(mode==MODE_DEPTH||mode==MODE_MANUAL||matte==null){
   return thresholdDepth(depth,cut,softness);
  }
  // MODE_AUTO (Hybrid Fusion): MODNet crisp hair alpha + Depth Anything V2 3D distance gate.
  int w=matte.getWidth(),h=matte.getHeight(),n=w*h;
  Bitmap dScaled=depth;
  boolean created=false;
  if(depth.getWidth()!=w||depth.getHeight()!=h){
   dScaled=Bitmap.createScaledBitmap(depth,w,h,true);
   created=true;
  }
  int[] mpx=new int[n];
  int[] dpx=new int[n];
  matte.getPixels(mpx,0,w,0,0,w,h);
  dScaled.getPixels(dpx,0,w,0,0,w,h);
  if(created)dScaled.recycle();
  int[] out=new int[n];
  for(int i=0;i<n;i++){
   float m=Color.alpha(mpx[i])/255f;
   float d=Color.red(dpx[i])/255f;
   float gate=smoothstep(cut-0.16f,cut+0.12f,d);
   // Keep razor-sharp MODNet hair where depth supports foreground; suppress distant background leaks.
   float fused=m*(0.30f+0.70f*gate);
   // Promote very close non-human foreground objects (pets, cars, statues) smoothly.
   float objectBoost=smoothstep(cut+0.18f,cut+0.30f,d);
   float a=Math.max(fused,objectBoost);
   out[i]=Color.argb(Math.round(Math.min(1f,Math.max(0f,a))*255f),255,255,255);
  }
  return Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888);
 }

 static Bitmap thresholdDepth(Bitmap depthMap,float cut,float softness){
  int w=depthMap.getWidth(),h=depthMap.getHeight(),n=w*h;
  int[] px=new int[n];
  depthMap.getPixels(px,0,w,0,0,w,h);
  float lo=cut-softness,hi=cut+softness;
  for(int i=0;i<n;i++){
   float d=Color.red(px[i])/255f;
   int alpha=Math.round(255f*smoothstep(lo,hi,d));
   px[i]=Color.argb(alpha,255,255,255);
  }
  return Bitmap.createBitmap(px,w,h,Bitmap.Config.ARGB_8888);
 }

 static boolean detectDepthOnly(Bitmap mask){
  if(mask==null)return false;
  int w=mask.getWidth(),h=mask.getHeight();
  if(w<=0||h<=0)return false;
  int[] samples={
    mask.getPixel(0,0),
    mask.getPixel(w/2,h/2),
    mask.getPixel(w-1,h-1),
    mask.getPixel(w/4,h/4)
  };
  for(int c:samples)if(Color.alpha(c)!=255)return false;
  return Color.red(samples[0])==Color.green(samples[0])&&Color.green(samples[0])==Color.blue(samples[0]);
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
   int first=in.readInt();
   if(first==HYBRID_MAGIC){
    int jLen=in.readInt();
    if(jLen<=0||jLen>16000000)return null;
    byte[] jb=new byte[jLen];in.readFully(jb);
    Bitmap img=BitmapFactory.decodeByteArray(jb,0,jLen);
    if(img==null)return null;
    Bitmap matte=null,depth=null;
    int mLen=in.readInt();
    if(mLen>0&&mLen<=16000000){
     byte[] mb=new byte[mLen];in.readFully(mb);
     matte=BitmapFactory.decodeByteArray(mb,0,mLen);
    }
    int dLen=in.readInt();
    if(dLen>0&&dLen<=16000000){
     byte[] db=new byte[dLen];in.readFully(db);
     depth=BitmapFactory.decodeByteArray(db,0,dLen);
    }
    return new Photo(img,matte,depth,PosterCrop.read(ctx,key));
   }
   if(first<=0||first>16000000)return null;
   byte[] data=new byte[first];in.readFully(data);
   Bitmap b=BitmapFactory.decodeByteArray(data,0,first);
   if(b==null)return null;
   Bitmap mask=BitmapFactory.decodeStream(in);
   if(detectDepthOnly(mask))return new Photo(b,null,mask,PosterCrop.read(ctx,key));
   return new Photo(b,mask,null,PosterCrop.read(ctx,key));
  }catch(IOException ignored){return null;}
 }
 static byte[] readJpegBytes(Context ctx,String key)throws IOException{
  try(var in=new DataInputStream(file(ctx,key).openRead())){
   int first=in.readInt();
   int jLen=(first==HYBRID_MAGIC)?in.readInt():first;
   if(jLen<=0||jLen>16000000)throw new IOException();
   byte[] jb=new byte[jLen];in.readFully(jb);
   return jb;
  }
 }
 static void save(Context ctx,String key,Photo photo)throws IOException{
  var bytes=new ByteArrayOutputStream();
  if(!photo.image.compress(Bitmap.CompressFormat.JPEG,92,bytes))throw new IOException();
  writeHybrid(file(ctx,key),bytes.toByteArray(),photo.mask,photo.depth);
 }
 static void saveMasks(Context ctx,String key,Bitmap matte,Bitmap depth)throws IOException{
  byte[] jb=readJpegBytes(ctx,key);
  writeHybrid(file(ctx,key),jb,matte,depth);
 }
 static void writeHybrid(AtomicFile target,byte[] jpeg,Bitmap matte,Bitmap depth)throws IOException{
  byte[] mb=encodePng(matte);
  byte[] db=encodePng(depth);
  FileOutputStream stream=target.startWrite();
  try{
   var out=new DataOutputStream(stream);
   out.writeInt(HYBRID_MAGIC);
   out.writeInt(jpeg.length);out.write(jpeg);
   out.writeInt(mb.length);if(mb.length>0)out.write(mb);
   out.writeInt(db.length);if(db.length>0)out.write(db);
   out.flush();target.finishWrite(stream);
  }catch(IOException|RuntimeException e){target.failWrite(stream);throw e;}
 }
 static byte[] encodePng(Bitmap b)throws IOException{
  if(b==null)return new byte[0];
  var out=new ByteArrayOutputStream();
  if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();
  return out.toByteArray();
 }
 static Photo analyze(Context ctx,Bitmap image,PosterCrop crop){
  Bitmap matte=matteMap(ctx,image);
  if(matte==null){
   try{matte=segment(ctx,image);}catch(IOException|RuntimeException|LinkageError ignored){}
  }
  Bitmap depth=depthMap(ctx,image);
  return new Photo(image,matte,depth,crop);
 }
 static Photo edit(Context ctx,String key){
  Photo saved=read(ctx,key);
  if(saved==null)return null;
  if(saved.isHybrid())return saved;
  return analyze(ctx,saved.image,saved.crop);
 }
 static Photo prepare(Context ctx,Uri uri)throws IOException{
  Bitmap b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.getContentResolver(),uri),(d,i,s)->{
   d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
   int w=i.getSize().getWidth(),h=i.getSize().getHeight();
   double factor=Math.min(1,2048.0/Math.max(w,h));
   d.setTargetSize(Math.max(1,(int)(w*factor)),Math.max(1,(int)(h*factor)));
  });
  return analyze(ctx,b,null);
 }
 static ByteBuffer buffer(int bytes){return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());}
 static ByteBuffer loadAssetModel(Context ctx,String name)throws IOException{
  File local=ModelPacks.file(ctx,name);
  if(local.isFile()&&local.length()>100000){
   try(FileInputStream fis=new FileInputStream(local)){
    return fis.getChannel().map(FileChannel.MapMode.READ_ONLY,0,local.length());
   }
  }
  try(AssetFileDescriptor fd=ctx.getAssets().openFd(name);
      FileInputStream fis=new FileInputStream(fd.getFileDescriptor())){
   return fis.getChannel().map(FileChannel.MapMode.READ_ONLY,fd.getStartOffset(),fd.getDeclaredLength());
  }catch(IOException compressed){
   try(var in=ctx.getAssets().open(name)){
    byte[] bytes=in.readAllBytes();
    ByteBuffer buf=buffer(bytes.length);buf.put(bytes).rewind();
    return buf;
   }
  }
 }
 static Bitmap matteMap(Context ctx,Bitmap b){
  try{
   ByteBuffer model=loadAssetModel(ctx,"matte.tflite");
   var opts=new Interpreter.Options().setNumThreads(4);
   try(var engine=new Interpreter(model,opts)){
    int[] inShape=engine.getInputTensor(0).shape();
    if(inShape.length!=4)return null;
    boolean nchw=(inShape[1]==3);
    int inH=nchw?inShape[2]:inShape[1];
    int inW=nchw?inShape[3]:inShape[2];
    if(inH<=0||inW<=0)return null;

    int[] rgb=new int[inW*inH];
    Bitmap.createScaledBitmap(b,inW,inH,true).getPixels(rgb,0,inW,0,0,inW,inH);
    var input=buffer(inW*inH*3*4);
    if(nchw){
     for(int ch=0;ch<3;ch++){
      int shift=16-ch*8;
      for(int c:rgb)input.putFloat((((c>>shift)&255)/127.5f)-1f);
     }
    }else{
     for(int c:rgb){
      input.putFloat((((c>>16)&255)/127.5f)-1f);
      input.putFloat((((c>>8)&255)/127.5f)-1f);
      input.putFloat(((c&255)/127.5f)-1f);
     }
    }
    input.rewind();

    int[] outShape=engine.getOutputTensor(0).shape();
    int outH=outShape.length>=2?outShape[outShape.length-2]:inH;
    int outW=outShape.length>=2?outShape[outShape.length-1]:inW;
    int total=outW*outH;
    var output=buffer(total*4);
    engine.run(input,output);
    output.rewind();

    float[] alpha=new float[total];
    output.asFloatBuffer().get(alpha);
    int[] out=new int[total];
    int fg=0;
    for(int i=0;i<total;i++){
     float a=Math.min(1f,Math.max(0f,alpha[i]));
     int ai=Math.round(a*255f);
     if(ai>160)fg++;
     out[i]=Color.argb(ai,255,255,255);
    }
    if(fg<total/120||fg>total*0.98f)return null;
    Bitmap full=Bitmap.createBitmap(out,outW,outH,Bitmap.Config.ARGB_8888);
    int dstW=256;
    int dstH=Math.max(128,Math.min(384,Math.round(256f*outH/Math.max(1f,outW))));
    Bitmap scaled=Bitmap.createScaledBitmap(full,dstW,dstH,true);
    full.recycle();
    return scaled;
   }
  }catch(IOException|RuntimeException|LinkageError e){
   Log.w("ADPhone","MODNet matte unavailable, falling back",e);
   return null;
  }
 }
 static Bitmap depthMap(Context ctx,Bitmap b){
  try{
   ByteBuffer model=loadAssetModel(ctx,"depth.tflite");
   var opts=new Interpreter.Options().setNumThreads(4);
   try(var engine=new Interpreter(model,opts)){
    int[] inShape=engine.getInputTensor(0).shape();
    if(inShape.length!=4)return null;
    boolean nchw=(inShape[1]==3);
    int inH=nchw?inShape[2]:inShape[1];
    int inW=nchw?inShape[3]:inShape[2];
    if(inH<=0||inW<=0)return null;

    int[] rgb=new int[inW*inH];
    Bitmap.createScaledBitmap(b,inW,inH,true).getPixels(rgb,0,inW,0,0,inW,inH);
    var input=buffer(inW*inH*3*4);
    float[] mean={0.485f,0.456f,0.406f};
    float[] std={0.229f,0.224f,0.225f};
    if(nchw){
     for(int ch=0;ch<3;ch++){
      int shift=16-ch*8;
      float m=mean[ch],s=std[ch];
      for(int c:rgb)input.putFloat((((c>>shift)&255)/255f-m)/s);
     }
    }else{
     for(int c:rgb){
      input.putFloat((((c>>16)&255)/255f-mean[0])/std[0]);
      input.putFloat((((c>>8)&255)/255f-mean[1])/std[1]);
      input.putFloat(((c&255)/255f-mean[2])/std[2]);
     }
    }
    input.rewind();

    int[] outShape=engine.getOutputTensor(0).shape();
    int outH=outShape.length>=2?outShape[outShape.length-2]:inH;
    int outW=outShape.length>=2?outShape[outShape.length-1]:inW;
    int total=outW*outH;
    var output=buffer(total*4);
    engine.run(input,output);
    output.rewind();

    float[] raw=new float[total];
    output.asFloatBuffer().get(raw);

    float[] sample=new float[(total+15)/16];
    int si=0;
    for(int i=0;i<total;i+=16)sample[si++]=raw[i];
    Arrays.sort(sample,0,si);
    float lo=sample[Math.max(0,(int)(si*0.02f))];
    float hi=sample[Math.min(si-1,(int)(si*0.98f))];
    float span=hi-lo;
    if(!(span>1e-5f))return null;

    int[] gray=new int[total];
    for(int i=0;i<total;i++){
     float v=Math.min(1f,Math.max(0f,(raw[i]-lo)/span));
     int g=Math.round(v*255f);
     gray[i]=Color.argb(255,g,g,g);
    }
    Bitmap full=Bitmap.createBitmap(gray,outW,outH,Bitmap.Config.ARGB_8888);
    int dstW=256;
    int dstH=Math.max(128,Math.min(384,Math.round(256f*outH/Math.max(1f,outW))));
    Bitmap scaled=Bitmap.createScaledBitmap(full,dstW,dstH,true);
    full.recycle();
    int sn=dstW*dstH;
    int[] spx=new int[sn];
    scaled.getPixels(spx,0,dstW,0,0,dstW,dstH);
    smoothGray(spx,dstW,dstH);
    scaled.setPixels(spx,0,dstW,0,0,dstW,dstH);
    return scaled;
   }
  }catch(IOException|RuntimeException|LinkageError e){
   Log.w("ADPhone","Depth Anything V2 unavailable",e);
   return null;
  }
 }
 static void smoothGray(int[] px,int w,int h){
  int n=w*h;
  int[] temp=new int[n];
  for(int y=0;y<h;y++){
   int row=y*w;
   for(int x=0;x<w;x++){
    int a0=Color.red(px[row+Math.max(0,x-1)]);
    int a1=Color.red(px[row+x]);
    int a2=Color.red(px[row+Math.min(w-1,x+1)]);
    temp[row+x]=(a0+a1*2+a2+2)>>2;
   }
  }
  for(int y=0;y<h;y++){
   int r0=Math.max(0,y-1)*w,r1=y*w,r2=Math.min(h-1,y+1)*w;
   for(int x=0;x<w;x++){
    int g=(temp[r0+x]+temp[r1+x]*2+temp[r2+x]+2)>>2;
    px[r1+x]=Color.argb(255,g,g,g);
   }
  }
 }
 static Bitmap segment(Context ctx,Bitmap b)throws IOException{
  ByteBuffer model=loadAssetModel(ctx,"portrait.tflite");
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
