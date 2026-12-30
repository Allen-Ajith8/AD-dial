package dev.ad.phone;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Read-only, individually granted contact exports. */
public final class CardShare extends ContentProvider {
 static final String MIME="text/x-vcard";
 static final long TTL=24L*60*60*1000;
 static File directory(Context c){return new File(c.getCacheDir(),"contact-exports");}
 static void expire(Context c){
  File[] files=directory(c).listFiles();
  if(files!=null)for(File f:files)if(f.lastModified()<System.currentTimeMillis()-TTL)f.delete();
 }
 public boolean onCreate(){expire(getContext());return true;}
 static String escape(String value){
  return value.replace("\\","\\\\").replace("\r\n","\n").replace("\r","\n")
      .replace("\n","\\n").replace(";","\\;").replace(",","\\,");
 }
 static String fold(String line){
  StringBuilder result=new StringBuilder();
  int length=0;
  for(int i=0;i<line.length();){
   int cp=line.codePointAt(i);
   int bytes=cp<128?1:cp<2048?2:cp<65536?3:4;
   if(length+bytes>75){result.append("\r\n ");length=1;}
   result.appendCodePoint(cp);length+=bytes;i+=Character.charCount(cp);
  }
  return result.append("\r\n").toString();
 }
 static Intent create(Context c,String name,String number,boolean card)throws IOException{
  Intent send=new Intent(Intent.ACTION_SEND);
  if(!card)return send.setType("text/plain").putExtra(Intent.EXTRA_TEXT,name.equals(number)?number:name+"\n"+number);
  String text="BEGIN:VCARD\r\nVERSION:3.0\r\n"+fold("FN:"+escape(name))+fold("N:"+escape(name)+";;;;")+
    fold("TEL;TYPE=VOICE:"+escape(number))+"END:VCARD\r\n";
  return export(c,text);
 }
 static Intent export(Context c,String text)throws IOException{
  Intent send=new Intent(Intent.ACTION_SEND);
  File dir=directory(c);dir.mkdirs();expire(c);
  String token=UUID.randomUUID().toString();
  try(var out=new FileOutputStream(new File(dir,token))){
   out.write(text.getBytes(StandardCharsets.UTF_8));
  }
  Uri uri=new Uri.Builder().scheme("content").authority(c.getPackageName()+".cards").appendPath(token).appendPath("Contact.vcf").build();
  send.setType(MIME).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  send.setClipData(ClipData.newRawUri("Contact.vcf",uri));return send;
 }
 private File resolve(Uri uri){
  var parts=uri.getPathSegments();
  if(parts.size()==2&&"update".equals(parts.get(0))&&"AD-Phone-update.apk".equals(parts.get(1))){
   File apk=Updater.apkFile(getContext());
   return apk.isFile()?apk:null;
  }
  if(parts.size()!=2||!parts.get(0).matches("[0-9a-f-]{36}")||!"Contact.vcf".equals(parts.get(1)))return null;
  File file=new File(directory(getContext()),parts.get(0));
  return file.isFile()&&file.lastModified()>=System.currentTimeMillis()-TTL?file:null;
 }
 public String getType(Uri uri){
  var parts=uri.getPathSegments();
  if(parts.size()==2&&"update".equals(parts.get(0)))return "application/vnd.android.package-archive";
  return MIME;
 }
 public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  File file=resolve(uri);
  if(!"r".equals(mode)||file==null)throw new FileNotFoundException();
  return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
 }
 public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
  File f=resolve(uri);
  if(projection==null)projection=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
  MatrixCursor cursor=new MatrixCursor(projection);
  if(f!=null){
   var row=cursor.newRow();
   for(String col:projection){
    if(OpenableColumns.DISPLAY_NAME.equals(col))row.add(f.getName().endsWith(".apk")?"AD-Phone-update.apk":"Contact.vcf");
    else if(OpenableColumns.SIZE.equals(col))row.add(f.length());
    else row.add(null);
   }
  }
  return cursor;
 }
 public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
 public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
 public int update(Uri uri,ContentValues values,String s,String[] a){throw new UnsupportedOperationException();}
}
