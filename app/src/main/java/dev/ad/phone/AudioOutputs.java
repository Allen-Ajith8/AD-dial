package dev.ad.phone;

import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.telecom.CallAudioState;
import android.telecom.CallEndpoint;
import java.util.*;
import java.util.regex.Pattern;

final class AudioOutputs {
 enum Kind {
  EAR("Earpiece","earpiece"), SPEAKER("Speaker","audio"), HEADSET("Headphones","headphones"),
  CAR("Car","car"), BLUETOOTH("Bluetooth","bluetooth"), OTHER("Audio","audio");
  final String label,glyph;
  Kind(String label,String glyph){this.label=label;this.glyph=glyph;}
 }
 record Output(String title,Kind kind,boolean active,CallEndpoint endpoint,int route,BluetoothDevice bluetooth){}
 private static final Pattern CAR=Pattern.compile("(?i)\\b(car|carplay|car kit|carkit|car audio|android auto|honda|bmw|hyundai|kia|mahindra|suzuki|toyota|ford|tata|audi|tesla|volkswagen|nissan|mazda|mercedes|volvo|renault|skoda|jeep|infotainment|sync 3)\\b");
 private static final Pattern HEADSET=Pattern.compile("(?i)(buds|headset|earphone|headphone|airpods|earpods|neckband|beats|earbuds|wh-\\d|wf-\\d)");
 static Kind bluetoothKind(BluetoothDevice device,String name){
  if(device!=null)try{
   var cls=device.getBluetoothClass();
   if(cls!=null)switch(cls.getDeviceClass()){
    case BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO:return Kind.CAR;
    case BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES:
    case BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET:return Kind.HEADSET;
   }
  }catch(SecurityException ignored){}
  if(CAR.matcher(name.replace('_',' ')).find())return Kind.CAR;
  return HEADSET.matcher(name).find()?Kind.HEADSET:Kind.BLUETOOTH;
 }
 static String deviceName(BluetoothDevice device){
  try{if(device!=null)return Objects.toString(device.getName(),"");}catch(SecurityException ignored){}
  return "";
 }
 static int legacy(int type){
  return switch(type){
   case CallEndpoint.TYPE_EARPIECE -> CallAudioState.ROUTE_EARPIECE;
   case CallEndpoint.TYPE_SPEAKER -> CallAudioState.ROUTE_SPEAKER;
   case CallEndpoint.TYPE_WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET;
   case CallEndpoint.TYPE_BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH;
   default -> CallAudioState.ROUTE_STREAMING;
  };
 }
 static Output output(CallEndpoint ep,int route,BluetoothDevice bt,boolean active,boolean identify){
  if(!identify&&route==CallAudioState.ROUTE_BLUETOOTH)
   return new Output("Bluetooth",Kind.BLUETOOTH,active,ep,route,bt);
  String name=ep==null?deviceName(bt):ep.getEndpointName().toString().trim();
  Kind kind=switch(route){
   case CallAudioState.ROUTE_EARPIECE -> Kind.EAR;
   case CallAudioState.ROUTE_SPEAKER -> Kind.SPEAKER;
   case CallAudioState.ROUTE_WIRED_HEADSET -> Kind.HEADSET;
   case CallAudioState.ROUTE_BLUETOOTH -> bluetoothKind(bt,name+" "+deviceName(bt));
   default -> Kind.OTHER;
  };
  return new Output(name.isBlank()?kind.label:name,kind,active,ep,route,bt);
 }
 static List<Output> list(List<CallEndpoint> available,CallEndpoint current,CallAudioState state){
  return list(available,current,state,true);
 }
 static List<Output> list(List<CallEndpoint> available,CallEndpoint current,CallAudioState state,boolean identify){
  List<Output> outputs=new ArrayList<>();
  int route=state==null?0:state.getRoute();
  BluetoothDevice activeBt=state==null?null:state.getActiveBluetoothDevice();
  if(available.isEmpty()&&current!=null&&state==null){
   outputs.add(output(current,legacy(current.getEndpointType()),null,true,identify));
  }else if(!available.isEmpty()){
   boolean known=current!=null&&available.stream().anyMatch(e->e.getIdentifier().equals(current.getIdentifier()));
   for(var ep:available){
    int r=legacy(ep.getEndpointType());
    boolean active=known?ep.getIdentifier().equals(current.getIdentifier()):r==route;
    if(!known&&active&&r==CallAudioState.ROUTE_BLUETOOTH&&available.stream().filter(e->legacy(e.getEndpointType())==r).count()>1)
     active=identify&&!deviceName(activeBt).isEmpty()&&deviceName(activeBt).contentEquals(ep.getEndpointName());
    outputs.add(output(ep,r,active&&r==CallAudioState.ROUTE_BLUETOOTH?activeBt:null,active,identify));
   }
  }else if(state!=null){
   var devices=state.getSupportedBluetoothDevices();
   for(int r:new int[]{CallAudioState.ROUTE_EARPIECE,CallAudioState.ROUTE_WIRED_HEADSET,CallAudioState.ROUTE_SPEAKER,CallAudioState.ROUTE_BLUETOOTH,CallAudioState.ROUTE_STREAMING}){
    if((state.getSupportedRouteMask()&r)==0)continue;
    if(r==CallAudioState.ROUTE_BLUETOOTH&&devices!=null&&!devices.isEmpty()){
     for(var d:devices)outputs.add(output(null,r,d,route==r&&(devices.size()==1||d.equals(activeBt)),identify));
    }else outputs.add(output(null,r,null,route==r,identify));
   }
  }
  return outputs;
 }
 static Output alternative(List<Output> outputs){
  if(outputs.size()!=2||outputs.get(0).active()==outputs.get(1).active())return null;
  return outputs.get(0).active()?outputs.get(1):outputs.get(0);
 }
 static Kind current(List<Output> outputs){
  for(var o:outputs)if(o.active())return o.kind();
  return Kind.OTHER;
 }
}
