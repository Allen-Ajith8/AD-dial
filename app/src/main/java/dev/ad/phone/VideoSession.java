package dev.ad.phone;

import android.hardware.camera2.*;
import android.telecom.*;
import android.view.*;
import android.widget.FrameLayout;
import java.util.List;

final class VideoSession extends InCallService.VideoCall.Callback {
 final Phone p;
 final Call call;
 final InCallService.VideoCall video;
 final ActionSheet sheet;
 boolean closed;
 static boolean supported(Call c){
  var d=c.getDetails();
  return Telecom.state(c)==Call.STATE_ACTIVE&&c.getVideoCall()!=null&&
   !d.can(Call.Details.CAPABILITY_CANNOT_DOWNGRADE_VIDEO_TO_AUDIO)&&
   !d.hasProperty(Call.Details.PROPERTY_CONFERENCE)&&
   !d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)&&
   d.can(Call.Details.CAPABILITY_SUPPORTS_VT_LOCAL_BIDIRECTIONAL)&&d.can(Call.Details.CAPABILITY_SUPPORTS_VT_REMOTE_BIDIRECTIONAL);
 }
 static void start(Phone p,Call c){
  if(!TextCall.current(p,c)||!supported(c)||p.emergency(Telecom.number(c))){p.message("Video unavailable");return;}
  if(!p.granted(android.Manifest.permission.CAMERA)){
   p.requestPermissions(new String[]{android.Manifest.permission.CAMERA},99);
   p.message("Allow camera access and choose Video again");return;
  }
  try{
   var manager=p.getSystemService(CameraManager.class);
   for(String camera:manager.getCameraIdList()){
    Integer facing=manager.getCameraCharacteristics(camera).get(CameraCharacteristics.LENS_FACING);
    if(facing!=null&&facing==CameraCharacteristics.LENS_FACING_FRONT){
     p.showSheet(new ActionSheet(p,"Request carrier video and turn on your front camera?",null,List.of(
      ActionSheet.Option.of("Start video",()->{
       if(TextCall.current(p,c)&&supported(c))new VideoSession(p,c,camera);
      }))));
     return;
    }
   }
  }catch(Exception ignored){}
  p.message("Front camera unavailable");
 }
 VideoSession(Phone p,Call c,String camera){
  this.p=p;call=c;video=c.getVideoCall();
  var frame=new FrameLayout(p);
  int height=p.ui.dp(Math.min(390,p.getResources().getConfiguration().screenHeightDp/2));
  frame.addView(surface(false),-1,height);
  var preview=surface(true);preview.setZOrderMediaOverlay(true);
  frame.addView(preview,new FrameLayout.LayoutParams(p.ui.dp(84),p.ui.dp(112),Gravity.TOP|Gravity.END));
  sheet=new ActionSheet(p,"Carrier video",frame,List.of(
   ActionSheet.Option.of("Back to audio",this::close),
   ActionSheet.Option.destructive("End call",()->{close();if(TextCall.current(p,c))c.disconnect();})));
  p.videoSession=this;
  sheet.onAbandon=()->release(false);
  try{
   p.showSheet(sheet);
   video.registerCallback(this);
   video.setDeviceOrientation(p.getDisplay().getRotation()*90);
   video.setCamera(camera);
   video.sendSessionModifyRequest(new VideoProfile(VideoProfile.STATE_BIDIRECTIONAL));
  }catch(RuntimeException e){close();p.message("Video unavailable");}
 }
 SurfaceView surface(boolean preview){
  var view=new SurfaceView(p);
  view.setSecure(true);
  view.getHolder().addCallback(new SurfaceHolder.Callback(){
   void set(Surface s){
    if(closed)return;
    try{if(preview)video.setPreviewSurface(s);else video.setDisplaySurface(s);}
    catch(RuntimeException e){p.ui.root.post(VideoSession.this::close);}
   }
   public void surfaceCreated(SurfaceHolder h){set(h.getSurface());}
   public void surfaceDestroyed(SurfaceHolder h){set(null);}
   public void surfaceChanged(SurfaceHolder h,int format,int w,int height){}
  });
  return view;
 }
 void close(){release(true);}
 void release(boolean dismiss){
  if(closed)return;
  closed=true;p.videoSession=null;
  try{video.setCamera(null);}catch(RuntimeException ignored){}
  try{video.setPreviewSurface(null);video.setDisplaySurface(null);}catch(RuntimeException ignored){}
  try{video.unregisterCallback(this);}catch(RuntimeException ignored){}
  try{if(Telecom.state(call)==Call.STATE_ACTIVE)video.sendSessionModifyRequest(new VideoProfile(VideoProfile.STATE_AUDIO_ONLY));}
  catch(RuntimeException ignored){}
  if(dismiss&&sheet.isShowing())sheet.dismiss();
 }
 public void onSessionModifyResponseReceived(int status,VideoProfile request,VideoProfile response){
  if(!closed&&(status!=Connection.VideoProvider.SESSION_MODIFY_REQUEST_SUCCESS||response==null||!VideoProfile.isVideo(response.getVideoState()))){
   close();p.message("Video request declined or unavailable");
  }
 }
 public void onSessionModifyRequestReceived(VideoProfile profile){
  if(!closed&&!VideoProfile.isVideo(profile.getVideoState())){video.sendSessionModifyResponse(profile);close();}
 }
 public void onCallDataUsageChanged(long usage){}
 public void onCallSessionEvent(int event){}
 public void onCameraCapabilitiesChanged(VideoProfile.CameraCapabilities caps){}
 public void onPeerDimensionsChanged(int w,int h){}
 public void onVideoQualityChanged(int quality){}
}
