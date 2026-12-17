package com.bplus.gpscamera;

import android.hardware.Camera;
import android.util.Range;
import android.util.SizeF;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ZoomReviewTest {
 public static class Host extends MainActivity {
  boolean noNine,legacy;
  ExperimentalWideStill.Listener listener;
  @Override boolean allowed(String permission){return android.Manifest.permission.CAMERA.equals(permission);}
  @Override boolean experimentalSurfaceReady(){return true;}
  @Override ExperimentalWideStill.Route experimentalChoice(){return legacy?null:new ExperimentalWideStill.Route("0",90);}
  @Override WideZoom findWideZoom(Camera.Parameters p){return legacy&&cameraId==0?new WideZoom(1,"0.5×"):null;}
  @Override void openCamera(){
   if(camera!=null||experimentalWide!=null||!page.equals("camera"))return;
   camera=Camera.open(0);Camera.Parameters p=camera.getParameters();p.set("zoom-supported","true");p.set("zoom-ratios",noNine?"100,150,200,300,500,700,800":"100,150,200,300,500,700,900");p.set("max-zoom","6");p.setZoom(0);camera.setParameters(p);
  }
  @Override ExperimentalWideStill.Session openExperimentalSession(ExperimentalWideStill.Route route,ExperimentalWideStill.Listener listener){
   this.listener=listener;return new ExperimentalWideStill.Session(){public void take(int degrees){}public void close(){}};
  }
 }
 static List<String> labels(Host h){List<String> rows=new ArrayList<>();for(int i=0;i<h.zoomBar.getChildCount();i++)rows.add(((TextView)h.zoomBar.getChildAt(i)).getText().toString());return rows;}
 @Test public void camera2RequestProfileIsScopedNotEvidenceOfOpticalWidening(){
  assertTrue(ExperimentalWideStill.supportedModel("HONOR","MTN-NX1",37));
  assertFalse(ExperimentalWideStill.supportedModel("HONOR","MTN-NX1",36));
  assertTrue(ExperimentalWideStill.matchingProfile(new Range<>(1f,8f),new SizeF(7.68f,5.76f),new float[]{5.25f}));
  assertEquals(1f,ExperimentalWideStill.ratio(false),0);assertEquals(.5f,ExperimentalWideStill.ratio(true),0);
  assertTrue(ExperimentalWideStill.matched(11L,11L,.5f));assertFalse(ExperimentalWideStill.matched(11L,12L,.5f));assertFalse(ExperimentalWideStill.matched(11L,11L,1f));
 }
 @Test public void camera2WideDoesNotDropRegularStops(){
  var state=Robolectric.buildActivity(Host.class).create().start().resume();Host h=state.get();try{
   h.toggleZoomBar();List<String> regular=labels(h);assertEquals(List.of("0.5×","1×","3×","5×","7×","9×"),regular);
   h.zoomBar.getChildAt(0).performClick();assertNotNull(h.experimentalWide);assertNull(h.camera);h.listener.ready();h.toggleZoomBar();
   assertEquals(regular,labels(h));assertTrue(h.zoomBar.getChildAt(0).isSelected());h.zoomBar.getChildAt(3).performClick();
   assertEquals("5×",h.zoomControl.getText().toString());assertEquals(4,h.camera.getParameters().getZoom());assertNull(h.experimentalWide);assertTrue(h.mainStillMode());
  }finally{state.pause().stop().destroy();}
 }
 @Test public void separateRearLensKeepsOnlySupportedStopsAndCanSwitchDirectly(){
  var state=Robolectric.buildActivity(Host.class).create().start().resume();Host h=state.get();try{
   h.closeCamera();h.legacy=true;h.noNine=true;h.openCamera();h.toggleZoomBar();List<String> regular=labels(h);
   assertEquals(List.of("0.5×","1×","3×","5×","7×"),regular);h.zoomBar.getChildAt(0).performClick();assertEquals(1,h.cameraId);
   h.toggleZoomBar();assertEquals(regular,labels(h));assertTrue(h.zoomBar.getChildAt(0).isSelected());h.zoomBar.getChildAt(4).performClick();
   assertEquals(0,h.cameraId);assertEquals("7×",h.zoomControl.getText().toString());assertEquals(5,h.camera.getParameters().getZoom());
  }finally{state.pause().stop().destroy();}
 }
}
