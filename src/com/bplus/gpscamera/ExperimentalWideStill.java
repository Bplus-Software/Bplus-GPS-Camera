package com.bplus.gpscamera;

import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.*;
import android.util.*;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.util.*;

/** A local opt-in still capture on the same public rear Camera2 configuration tested by Lens Test. */
final class ExperimentalWideStill implements AutoCloseable {
 static final float WIDE=.5f;
 static final Size PREVIEW=new Size(1280,960), JPEG=new Size(4000,3000);
 interface Listener {void ready();void invalid();void still(byte[] bytes);}
 interface Session {void take(int displayDegrees);void close();}
 static final class Route {final String id;final int orientation;Route(String i,int o){id=i;orientation=o;}}
 static boolean supportedModel(String maker,String model,int api){return api>=37&&"HONOR".equalsIgnoreCase(maker)&&( "MTN-NX1".equalsIgnoreCase(model)||"HONOR X9d".equalsIgnoreCase(model)||"X9d".equalsIgnoreCase(model));}
 static boolean matchingProfile(Range<Float> r,SizeF s,float[] lengths){return r!=null&&r.getLower()==1f&&r.getUpper()==8f&&s!=null&&Math.abs(s.getWidth()-7.68f)<.03f&&Math.abs(s.getHeight()-5.76f)<.03f&&lengths!=null&&lengths.length==1&&Math.abs(lengths[0]-5.25f)<.03f;}
 static boolean eligibleMode(boolean rear,boolean video,boolean motion,boolean scanner){return rear&&!video&&!motion&&!scanner;}
 static Route find(CameraManager manager){
  if(manager==null||!supportedModel(Build.MANUFACTURER,Build.MODEL,Build.VERSION.SDK_INT))return null;
  try{Route route=null;for(String id:manager.getCameraIdList()){
   CameraCharacteristics c=manager.getCameraCharacteristics(id);if(!Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(c.get(CameraCharacteristics.LENS_FACING)))continue;
   if(route!=null||!c.getPhysicalCameraIds().isEmpty()||!matchingProfile(c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE),c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE),c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)))return null;
   StreamConfigurationMap streams=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);Integer orientation=c.get(CameraCharacteristics.SENSOR_ORIENTATION);
   if(streams==null||orientation==null||!includes(streams.getOutputSizes(SurfaceTexture.class),PREVIEW)||!includes(streams.getOutputSizes(ImageFormat.JPEG),JPEG)||!c.getAvailableCaptureRequestKeys().contains(CaptureRequest.CONTROL_ZOOM_RATIO))return null;
   route=new Route(id,orientation);
  }return route;}catch(CameraAccessException|RuntimeException e){return null;}
 }
 private static boolean includes(Size[] items,Size desired){return items!=null&&Arrays.asList(items).contains(desired);}
 static float ratio(boolean still){return still?WIDE:1f;}
 static boolean matched(Long frame,long image,Float applied){return frame!=null&&frame>0&&frame==image&&applied!=null&&Math.abs(applied-WIDE)<=.005f;}
 static boolean photo(byte[] b){return b!=null&&b.length>=4&&(b[0]&255)==255&&(b[1]&255)==216;}
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Route route;private final Listener listener;private final Runnable timeout=this::fail;
 private CameraDevice device;private CameraCaptureSession capture;private ImageReader reader;private Surface surface;
 private boolean closed,ready,busy;
 private Long frameTime;private Float frameZoom;private long imageTime;private byte[] image;
 ExperimentalWideStill(Route r,Listener l){route=r;listener=l;}
 void start(CameraManager manager,SurfaceTexture texture){
  try{texture.setDefaultBufferSize(PREVIEW.getWidth(),PREVIEW.getHeight());surface=new Surface(texture);
   reader=ImageReader.newInstance(JPEG.getWidth(),JPEG.getHeight(),ImageFormat.JPEG,2);reader.setOnImageAvailableListener(this::onImage,handler);arm(6500);
   manager.openCamera(route.id,new CameraDevice.StateCallback(){
    public void onOpened(CameraDevice cam){if(closed){cam.close();return;}device=cam;configure();}
    public void onDisconnected(CameraDevice cam){cam.close();fail();}
    public void onError(CameraDevice cam,int code){cam.close();fail();}
   },handler);
  }catch(CameraAccessException|RuntimeException ex){fail();}
 }
 private void configure(){try{arm(8500);device.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,Arrays.asList(new OutputConfiguration(surface),new OutputConfiguration(reader.getSurface())),handler::post,new CameraCaptureSession.StateCallback(){
  public void onConfigured(CameraCaptureSession s){if(closed){s.close();return;}capture=s;preview();}
  public void onConfigureFailed(CameraCaptureSession s){s.close();fail();}
 }));}catch(CameraAccessException|RuntimeException ex){fail();}}
 private void arm(long ms){handler.removeCallbacks(timeout);handler.postDelayed(timeout,ms);}
 private CaptureRequest.Builder request(boolean still)throws CameraAccessException{
  CaptureRequest.Builder b=device.createCaptureRequest(still?CameraDevice.TEMPLATE_STILL_CAPTURE:CameraDevice.TEMPLATE_PREVIEW);
  b.set(CaptureRequest.CONTROL_ZOOM_RATIO,ratio(still));b.addTarget(still?reader.getSurface():surface);return b;
 }
 private void preview(){try{arm(9000);capture.setRepeatingRequest(request(false).build(),new CameraCaptureSession.CaptureCallback(){
  public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest r,TotalCaptureResult result){if(closed||ready)return;ready=true;handler.removeCallbacks(timeout);listener.ready();}
 },handler);}catch(CameraAccessException|RuntimeException ex){fail();}}
 void take(int degrees){if(closed||busy||!ready)return;try{
   busy=true;image=null;frameTime=null;frameZoom=null;imageTime=-1;arm(16000);CaptureRequest.Builder still=request(true);
   still.set(CaptureRequest.JPEG_ORIENTATION,WidePhotoOrientation.requestDegrees(route.orientation,degrees));
   capture.capture(still.build(),new CameraCaptureSession.CaptureCallback(){
    public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest req,TotalCaptureResult got){if(closed||!busy)return;frameTime=got.get(CaptureResult.SENSOR_TIMESTAMP);frameZoom=got.get(CaptureResult.CONTROL_ZOOM_RATIO);if(frameTime==null||frameTime<=0||frameZoom==null||Math.abs(frameZoom-WIDE)>.005f||!Float.isFinite(frameZoom)){fail();return;}deliver();}
    public void onCaptureFailed(CameraCaptureSession s,CaptureRequest req,CaptureFailure reason){fail();}
   },handler);
  }catch(CameraAccessException|RuntimeException ex){fail();}
 }
 private void onImage(ImageReader from){try(Image got=from.acquireNextImage()){
   if(got==null||closed||!busy)return;ByteBuffer bytes=got.getPlanes()[0].getBuffer();int n=bytes.remaining();if(n<4||n>32000000){fail();return;}
   imageTime=got.getTimestamp();image=new byte[n];bytes.get(image);
  }catch(RuntimeException ex){fail();return;}deliver();}
 private void deliver(){if(closed||!busy||frameTime==null||image==null)return;if(!matched(frameTime,imageTime,frameZoom)){image=null;return;}if(!photo(image)){fail();return;}
  byte[] bytes=image;image=null;busy=false;handler.removeCallbacks(timeout);listener.still(bytes);
 }
 private void fail(){if(closed)return;close();listener.invalid();}
 public void close(){if(closed)return;closed=true;handler.removeCallbacks(timeout);image=null;if(capture!=null)capture.close();if(device!=null)device.close();if(reader!=null)reader.close();if(surface!=null)surface.release();}
}
