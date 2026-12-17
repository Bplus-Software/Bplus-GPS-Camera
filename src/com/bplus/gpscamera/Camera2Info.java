package com.bplus.gpscamera;

import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.util.Range;
import android.util.SizeF;
import java.util.*;

/** Read metadata only: no camera session is opened from this diagnostics panel. */
final class Camera2Info {
 private static String local(boolean ar,String en,String arabic){return ar?arabic:en;}
 static String report(CameraManager manager,boolean ar){
  if(manager==null)return local(ar,"Camera2 information unavailable","معلومات Camera2 غير متاحة");
  List<String> lines=new ArrayList<>();
  try{
   for(String id:manager.getCameraIdList()){
    CameraCharacteristics c=manager.getCameraCharacteristics(id);
    Integer face=c.get(CameraCharacteristics.LENS_FACING);
    if(face==null||face!=CameraCharacteristics.LENS_FACING_BACK)continue;
    Range<Float> zoom=Build.VERSION.SDK_INT>=30?c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE):null;
    lines.add(local(ar,"Rear camera #","كاميرا خلفية رقم ")+id+" · "+local(ar,"Zoom: ","الزوم: ")+(zoom==null?local(ar,"not reported","غير متاح"):ratio(zoom.getLower())+"–"+ratio(zoom.getUpper())));
    Set<String> ids=new TreeSet<>(c.getPhysicalCameraIds());
    for(String physical:ids){
     String label=local(ar,"Physical lens #","عدسة فعلية رقم ")+physical;
     try{CameraCharacteristics p=manager.getCameraCharacteristics(physical);float[] mm=p.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);SizeF sensor=p.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);String field=fieldOfView(mm,sensor);if(!field.isEmpty())label+=" · "+field;}catch(CameraAccessException|RuntimeException ignored){}
     lines.add(label);
    }
   }
  }catch(CameraAccessException|RuntimeException ignored){return local(ar,"Camera2 information unavailable","معلومات Camera2 غير متاحة");}
  if(lines.isEmpty())return local(ar,"Camera2 did not report a rear camera","لم تعرض Camera2 كاميرا خلفية");
  lines.add(local(ar,"Detection only. Listed lenses are not tested for capture.","قراءة معلومات العدسات فقط. لم يتم اختبار التصوير بها."));
  return String.join("\n",lines);
 }
 static String ratio(float value){return String.format(Locale.US,"%.2f",value).replaceAll("0+$","").replaceAll("\\.$","")+"×";}
 static String fieldOfView(float[] f,SizeF sensor){if(f==null||f.length==0||!Float.isFinite(f[0])||f[0]<=0)return "";String label=String.format(Locale.US,"%.1f mm",f[0]);if(sensor!=null&&sensor.getWidth()>0&&Float.isFinite(sensor.getWidth()))label+=String.format(Locale.US," · %.0f°",Math.toDegrees(2*Math.atan(sensor.getWidth()/(2*f[0]))));return label;}
}
