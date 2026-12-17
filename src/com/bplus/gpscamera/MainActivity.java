package com.bplus.gpscamera;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInstaller;
import android.graphics.*;
import android.hardware.Camera;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

@SuppressWarnings("deprecation")
public class MainActivity extends Activity {
 final int BLUE=0xff4c88c8,INK=0xff182939,BG=0xfff3f6fa,GRAY=0xff4c6074,LINE=0xffdce5ef;
 SharedPreferences pref; Locale locale; boolean rtl; TextureView texture; FrameLayout root,viewfinder; TextView status; ImageView thumb; Uri thumbnailUri; Bitmap galleryGlyph; StampView stamp; Camera camera; int cameraId; boolean capturing, locationStarted, started; String page="camera"; int cameraGeneration;
 LocationManager lm; Location last; String address; StreetAddress streetAddress; Bitmap custom,cutout,cutoutSource,map,brand; ImageView logoPreview; LogoTouchup logoTouchup; boolean savingLogoTouchup; boolean mapAttemptOnline; volatile long mapGeneration; String mapKey="",addressKey=""; long tileAttempt, addressAttempt;
 final ExecutorService io=Executors.newSingleThreadExecutor(); final ExecutorService tiles=Executors.newSingleThreadExecutor(); final ExecutorService addressIo=Executors.newSingleThreadExecutor(); boolean addressPending; final ExecutorService updateIo=Executors.newSingleThreadExecutor(); boolean checkingUpdate,autoInstallPending; int permissionReturnGeneration=-1; Updates.Release availableUpdate; int downloadState=-1,downloadPct,installId=-1; String downloadTag=""; Updates.Release downloading; File updateFile; volatile int updateGeneration; TextView updateStatus; ProgressBar updateProgress; BroadcastReceiver installReceiver; AlertDialog updateNotice;
 final ScannerMode scanner=new ScannerMode(this);
 final Handler handler=new Handler(Looper.getMainLooper()); 
 final Runnable refreshClock=new Runnable(){public void run(){if(started){if(!scanner.active||scanner.overlay)requestExtras();refresh();handler.postDelayed(this,15000);}}};
 final LocationListener listener=new LocationListener(){public void onLocationChanged(Location location){onLocation(location);} public void onProviderEnabled(String p){} public void onProviderDisabled(String p){refresh();}public void onStatusChanged(String p,int s,Bundle b){}};
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 String t(String en,String ar){return rtl?ar:en;}
 boolean yes(String k,boolean d){return pref.getBoolean(k,d);} int num(String k,int d){return pref.getInt(k,d);}
 String str(String k,String d){return pref.getString(k,d);} void put(String k,int v){pref.edit().putInt(k,v).apply();refresh();}
 void put(String k,boolean v){pref.edit().putBoolean(k,v).apply();if(k.equals("testUpdates")&&!v){if(availableUpdate!=null&&availableUpdate.test)availableUpdate=null;if(downloading!=null&&downloading.test)clearUpdate();}refresh();}
 @Override public void onCreate(Bundle b){super.onCreate(b);scanner.restore(b);if(b!=null){reportPhotos=b.getParcelableArrayList("reportPhotos");reportTitle=b.getString("reportTitle","");}pref=getSharedPreferences("camera-settings",0);retireSatelliteOptions();retireClosestMapZoom();setLocale();lm=(LocationManager)getSystemService(LOCATION_SERVICE);custom=BitmapFactory.decodeFile(new File(getFilesDir(),"logo.png").getPath());try(InputStream in=getAssets().open("approved_watermark.png")){brand=BitmapFactory.decodeStream(in);}catch(IOException ignored){}if(yes("logoCutout",false))queueCutout();show(b==null?"camera":b.getString("page","camera"));}
 void retireSatelliteOptions(){if(pref.contains("pilotSatelliteConsent")||pref.contains("expandedSatelliteConsent2026q2"))pref.edit().remove("pilotSatelliteConsent").remove("expandedSatelliteConsent2026q2").apply();}
 int mapZoomPreset(){return num("mapZoom",1)==0?0:1;}
 void retireClosestMapZoom(){if(pref.contains("mapZoom")&&num("mapZoom",1)>1)pref.edit().putInt("mapZoom",1).apply();}
 // Review builds do not fetch or install updates.
 void checkUpdates(boolean manual){if(manual)toast(t("Updates are disabled in the review build","التحديثات معطلة في نسخة المراجعة"));}
 boolean updateAllowed(Updates.Release release){return false;}
 void showUpdateNotice(Updates.Release release){
  if(!started||capturing||recordingVideo||!updateAllowed(release)||updateNotice!=null&&updateNotice.isShowing()||downloadState==0||downloadState==1||downloadState==3)return;
  availableUpdate=null;if(downloading!=null&&downloadState==2&&downloadTag.equals(release.tag))return;
  if(!Updates.validAsset(release)){toast(t("Update file could not be verified","تعذر التحقق من ملف التحديث"));return;}
  if(useReviewedUpdateCard()){showUpdateCardCandidate(release);return;}
  updateNotice=appDialog().setTitle(release.test?t("Test build available","نسخة تجريبية متاحة"):t("Update available","تحديث متاح"))
   .setMessage(release.tag+"\n"+t("Download here, then confirm installation in Android.","نزّل التحديث هنا، ثم أكّد التثبيت في أندرويد."))
   .setNegativeButton(t("Later","لاحقًا"),null).setPositiveButton(t("Download","تنزيل"),(d,w)->beginUpdate(release)).show();
 }
 boolean useReviewedUpdateCard(){return true;}
 void showUpdateCardCandidate(Updates.Release release){
  ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackground(shape(Color.WHITE,24));
  LinearLayout content=column();content.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);content.setPadding(dp(22),dp(20),dp(22),dp(16));scroll.addView(content);
  LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);
  CameraIcon icon=new CameraIcon(this,"updates");icon.tint=0xff246099;icon.setBackground(shape(0xffeaf3ff,15));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);header.addView(icon,dp(44),dp(44));
  TextView title=text(release.test?t("Test update available","تحديث تجريبي متاح"):t("Update available","تحديث متاح"),20,INK);styleArabicUi(title,true);title.setAccessibilityHeading(true);LinearLayout.LayoutParams titleSpace=new LinearLayout.LayoutParams(0,-2,1);titleSpace.setMarginStart(dp(12));header.addView(title,titleSpace);content.addView(header);
  TextView version=text(release.tag,13,0xff245689);version.setPadding(dp(11),dp(4),dp(11),dp(4));version.setTextDirection(View.TEXT_DIRECTION_LTR);version.setBackground(shape(0xffedf5ff,10));version.setContentDescription(t("Version ","الإصدار ")+release.tag);LinearLayout.LayoutParams versionSpace=new LinearLayout.LayoutParams(-2,-2);versionSpace.topMargin=dp(13);content.addView(version,versionSpace);
  TextView body=text(t("Download the update here. Android will ask you to confirm installation.","نزّل التحديث من هنا. أندرويد هيطلب منك تأكيد التثبيت."),14,GRAY);styleArabicUi(body,false);body.setLineSpacing(dp(4),1f);LinearLayout.LayoutParams bodySpace=new LinearLayout.LayoutParams(-1,-2);bodySpace.topMargin=dp(12);bodySpace.bottomMargin=dp(16);content.addView(body,bodySpace);
  LinearLayout actions=row();TextView later=action(t("Later","لاحقًا"),()->updateNotice.dismiss());styleArabicUi(later,true);later.setTextColor(0xff245689);later.setBackground(settingsCard(false));TextView get=action(t("Download update","تنزيل التحديث"),()->{updateNotice.dismiss();beginUpdate(release);});styleArabicUi(get,true);get.setTextColor(Color.WHITE);get.setBackground(shape(0xff245689,14));
  actions.addView(later,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams getSpace=new LinearLayout.LayoutParams(0,-2,1.7f);getSpace.setMarginStart(dp(9));actions.addView(get,getSpace);content.addView(actions);
  updateNotice=new AlertDialog.Builder(this).create();updateNotice.setView(scroll,0,0,0,0);prepareCustomCard(updateNotice,352);updateNotice.show();
 }
 void updatePage(){if(started&&page.equals("updates")&&!isFinishing()&&!isDestroyed())show("updates");}
 void clearUpdate(){updateGeneration++;autoInstallPending=false;permissionReturnGeneration=-1;if(updateFile!=null){updateFile.delete();updateFile=null;}if(installReceiver!=null){unregisterReceiver(installReceiver);installReceiver=null;}UpdateInstaller.abandon(getPackageManager().getPackageInstaller(),installId);installId=-1;downloading=null;downloadTag="";downloadState=-1;handler.post(this::updatePage);}
 void beginUpdate(Updates.Release release){
  if(!updateAllowed(release)||!Updates.validAsset(release)||capturing||recordingVideo)return;clearUpdate();int generation=updateGeneration;downloading=release;downloadState=0;downloadPct=0;downloadTag=release.tag;autoInstallPending=true;show("updates");
  updateIo.execute(()->{File temp=null;try{
   temp=File.createTempFile("camera-update-",".apk",getCacheDir());Updates.download(release,temp,pct->{if(generation!=updateGeneration)throw new IOException("Download canceled");handler.post(()->{if(generation!=updateGeneration)return;downloadPct=pct;if(updateProgress!=null)updateProgress.setProgress(pct);if(updateStatus!=null)updateStatus.setText(String.format(locale,"%d%%",pct));});});
   handler.post(()->{if(generation!=updateGeneration)return;downloadState=1;updatePage();});UpdateInstaller.verify(getPackageManager(),getPackageName(),temp,release);File ready=temp;temp=null;
   handler.post(()->onUpdateFileVerified(ready,generation,release));
  }catch(IOException|RuntimeException e){if(temp!=null)temp.delete();handler.post(()->{if(generation!=updateGeneration)return;autoInstallPending=false;downloadState=4;updatePage();});}});
 }
 void onUpdateFileVerified(File ready,int generation,Updates.Release release){
  if(generation!=updateGeneration||downloading!=release||!updateAllowed(release)||isFinishing()||isDestroyed()){ready.delete();return;}
  updateFile=ready;downloadState=2;
  if(!maybeContinueVerifiedUpdate())updatePage();
 }
 boolean maybeContinueVerifiedUpdate(){
  if(!autoInstallPending||downloadState!=2||updateFile==null||!started||!page.equals("updates")||!updateAllowed(downloading)||isFinishing()||isDestroyed())return false;
  autoInstallPending=false;installUpdate();return true;
 }
 static final int ALLOW_INSTALL_SOURCE=25;
 void installUpdate(){
  if(downloadState!=2||updateFile==null||!updateAllowed(downloading)||!started)return;
  autoInstallPending=false;
  PackageManager pm=getPackageManager();try{if(!pm.canRequestPackageInstalls()){
   updatePage();
   appDialog().setTitle(t("Allow installation from Camera","السماح بالتثبيت من الكاميرا")).setMessage(t("Allow installation from this app in Android settings. Then return to confirm installation with Android.","اسمح بالتثبيت من هذا التطبيق في إعدادات أندرويد، ثم ارجع لتأكيد التثبيت."))
    .setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Android settings","إعدادات أندرويد"),(d,w)->{try{permissionReturnGeneration=updateGeneration;startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())),ALLOW_INSTALL_SOURCE);}catch(ActivityNotFoundException|SecurityException e){permissionReturnGeneration=-1;toast(t("Cannot open Android settings","تعذر فتح إعدادات أندرويد"));}}).show();return;}
  }catch(SecurityException e){updatePage();toast(t("Android blocked installation","منع أندرويد التثبيت"));return;}
  int generation=updateGeneration;File file=updateFile;Updates.Release release=downloading;downloadState=3;updatePage();PackageInstaller installer=pm.getPackageInstaller();
  updateIo.execute(()->{try{UpdateInstaller.verify(pm,getPackageName(),file,release);int id=UpdateInstaller.stage(installer,getPackageName(),file);handler.post(()->{if(generation!=updateGeneration||!started||!updateAllowed(release)||isFinishing()||isDestroyed()){UpdateInstaller.abandon(installer,id);if(generation==updateGeneration){downloadState=2;updatePage();}return;}commitUpdate(installer,id);});}
   catch(IOException|RuntimeException e){handler.post(()->{if(generation==updateGeneration){downloadState=2;updatePage();if(started)toast(t("Could not start installation","تعذر بدء التثبيت"));}});}});
 }
 void commitUpdate(PackageInstaller installer,int id){
  installId=id;String action=getPackageName()+".INSTALL_"+UUID.randomUUID();int generation=updateGeneration;
  installReceiver=new BroadcastReceiver(){@Override public void onReceive(Context context,Intent intent){if(generation!=updateGeneration||!action.equals(intent.getAction()))return;
   int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
   if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){Intent confirm=intent.getParcelableExtra(Intent.EXTRA_INTENT);if(started&&updateAllowed(downloading)&&confirm!=null){try{startActivity(confirm);return;}catch(ActivityNotFoundException|SecurityException ignored){}}}
   finishUpdateSession(status==PackageInstaller.STATUS_SUCCESS);
  }};
  try{if(Build.VERSION.SDK_INT>=33)registerReceiver(installReceiver,new IntentFilter(action),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(installReceiver,new IntentFilter(action));
   PendingIntent result=PendingIntent.getBroadcast(this,id,new Intent(action).setPackage(getPackageName()),PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0));
   try(PackageInstaller.Session session=installer.openSession(id)){session.commit(result.getIntentSender());}
  }catch(IOException|RuntimeException e){finishUpdateSession(false);}
 }
 void finishUpdateSession(boolean success){if(installReceiver!=null){try{unregisterReceiver(installReceiver);}catch(IllegalArgumentException ignored){}installReceiver=null;}UpdateInstaller.abandon(getPackageManager().getPackageInstaller(),installId);installId=-1;
  if(success){clearUpdate();return;}downloadState=2;updatePage();if(started)toast(t("Update was not installed","لم يُثبّت التحديث"));}
 void setLocale(){Locale before=locale;String l=str("lang","");locale=l.isEmpty()?getResources().getConfiguration().getLocales().get(0):Locale.forLanguageTag(l);rtl=locale.getLanguage().equals("ar");if(!rtl&&!locale.getLanguage().equals("en"))locale=Locale.ENGLISH;if(before!=null&&!before.equals(locale)){addressKey="";address=null;streetAddress=null;addressAttempt=0;}}
 @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("page",page);scanner.state(b);if(reportPhotos!=null)b.putParcelableArrayList("reportPhotos",reportPhotos);b.putString("reportTitle",reportTitle);}
 @Override protected void onResume(){super.onResume();started=true;watchMapNetwork();maybeContinueVerifiedUpdate();handler.removeCallbacks(refreshClock);handler.post(refreshClock);if(yes("autoCheckUpdates",true))handler.postDelayed(()->{if(started&&yes("autoCheckUpdates",true))checkUpdates(false);},2500);if(page.equals("camera")){openCamera();if(!scanner.active||scanner.overlay)startLocation();loadThumb();}}
 @Override protected void onPause(){started=false;unwatchMapNetwork();if(recordingVideo)stopVideo();closeCamera();stopLocation();handler.removeCallbacks(refreshClock);super.onPause();}
 @Override protected void onDestroy(){releaseShutterSound();clearUpdate();io.execute(scanner::cleanup);io.shutdown();tiles.shutdownNow();addressIo.shutdownNow();updateIo.shutdownNow();super.onDestroy();}
 @Override public void onBackPressed(){if(page.equals("scanReview")){scanner.back();return;}if(page.equals("camera")&&scanner.active&&!capturing){scanner.enter(false);updateModePill();updateShutter();fitPreview();startLocation();return;}if(page.equals("logoTouchup")){if(!savingLogoTouchup){logoTouchup=null;show("logos");}return;}if(page.equals("updates"))autoInstallPending=false;if(page.equals("camera")){if(exposureTray!=null&&exposureTray.getVisibility()==View.VISIBLE){hideExposureTray();return;}if(zoomTray!=null&&zoomTray.getVisibility()==View.VISIBLE){showZoomTray(false);return;}super.onBackPressed();}else show(page.equals("settings")||page.equals("gallery")?"camera":"settings");}
 static int orientationForPage(String which){return "camera".equals(which)?ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR:ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;}
 void show(String which){reportSelection=null;closeCamera();stopLocation();page=which;int orientation=orientationForPage(which);if(getRequestedOrientation()!=orientation)setRequestedOrientation(orientation);logoPreview=null;root=new FrameLayout(this){@Override protected void onMeasure(int w,int h){
  if(page.equals("camera")&&viewfinder!=null){boolean wide=MeasureSpec.getSize(w)>MeasureSpec.getSize(h);configureCameraHeader(wide);boolean dock=frameRatio()>0&&MeasureSpec.getSize(w)<MeasureSpec.getSize(h);FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)viewfinder.getLayoutParams();lp.bottomMargin=dock?dp(76):0;lp.gravity=dock?Gravity.TOP|Gravity.CENTER_HORIZONTAL:Gravity.CENTER;
   boolean rails=MeasureSpec.getSize(w)>MeasureSpec.getSize(h)&&MeasureSpec.getSize(w)>=dp(420)&&compactLandscapeSetting();
   lp.leftMargin=rails?dp(73):0;lp.rightMargin=rails?dp(73):0;
   int width=MeasureSpec.getSize(w),height=MeasureSpec.getSize(h);
   resizePicker(zoomTray,zoomBar,width,height);resizePicker(exposureTray,exposureBar,width,height);
  }
  super.onMeasure(w,h);
 }
 @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
  super.onLayout(changed,l,t,r,b);
  if(page.equals("camera"))placePortraitFooter(r-l,b-t,getPaddingBottom());
  if(!page.equals("camera")||viewfinder==null||!centerLandscapeFrame()||r-l<=b-t||!compactLandscapeSetting())return;
  int width=r-l,w=viewfinder.getWidth(),min=getPaddingLeft()+dp(73),max=width-getPaddingRight()-dp(73)-w;
  if(max<min)return;int x=Math.max(min,Math.min(max,(width-w)/2));
  if(x!=viewfinder.getLeft())viewfinder.layout(x,viewfinder.getTop(),x+w,viewfinder.getBottom());
 }};root.setBackgroundColor(BG);updateProgress=null;updateStatus=null;root.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
  root.setOnApplyWindowInsetsListener((v,i)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);}else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
  getWindow().setStatusBarColor(0xff17314e);getWindow().setNavigationBarColor(0xff17314e);setContentView(root);root.requestApplyInsets();status=null;thumb=null;thumbnailUri=null;stamp=null;texture=null;viewfinder=null;
  if(which.equals("camera")){ cameraScreen(); if(started){openCamera();if(!scanner.active||scanner.overlay)startLocation();}}else if(which.equals("gallery"))galleryScreen();else if(which.equals("scanReview")){scanner.active=false;scanner.render();}else {scanner.active=false;settingsScreen(which);}
 }
 android.graphics.drawable.GradientDrawable shape(int color,int radius){android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
 Typeface cairoMedium,cairoBold;
 Typeface openClockFace; boolean openClockRead;
 Typeface openClockTypeface(){
  if(!openClockRead){openClockRead=true;try{openClockFace=Typeface.createFromAsset(getAssets(),"fonts/BebasNeue-Regular.ttf");}catch(RuntimeException ignored){}}
  return openClockFace;
 }
 Typeface loadArabicUiFont(int weight){try{return new Typeface.Builder(getAssets(),"fonts/Cairo.ttf").setFontVariationSettings("'wght' "+weight).build();}catch(RuntimeException ex){return null;}}
 void styleArabicUi(TextView v,boolean bold){
  if(!rtl){if(bold)v.setTypeface(null,Typeface.BOLD);return;}
  Typeface face=bold?cairoBold:cairoMedium;
  if(face==null){face=loadArabicUiFont(bold?700:500);if(face==null)face=bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT;if(bold)cairoBold=face;else cairoMedium=face;}
  v.setTypeface(face);
 }
 TextView text(String s,int size,int color){TextView v=new TextView(this);if(s.matches("(?s).*\\p{IsArabic}.*"))styleArabicUi(v,false);v.setText(s);v.setTextColor(color);v.setTextSize(size);v.setGravity((rtl?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);return v;}
 LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);l.setOrientation(1);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView action(String s,Runnable r){TextView v=text(s,14,0xff285883);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));v.setPadding(dp(10),0,dp(10),0);v.setOnClickListener(w->r.run());v.setFocusable(true);return v;}
 FrameLayout.LayoutParams frame(int w,int h,int gravity){return new FrameLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h),gravity);}
 CameraIcon cameraIcon(String symbol,String label,Runnable action){CameraIcon v=new CameraIcon(this,symbol);v.setContentDescription(label);v.setTooltipText(label);v.setBackground(shape(0xa9111820,27));v.setOnClickListener(w->action.run());return v;}
 RectF cameraStampBounds,cameraStampTextBounds,cameraStampMediaBounds,cameraTopMapBounds;
 ExperimentalWideStill.Session experimentalWide; ExperimentalWideStill.Route experimentalRoute; TextView widePreviewHint; List<ZoomStop> wideBaseStops=Collections.emptyList(); boolean wideReady; Stamp.Data widePending; int widePendingRotation; private android.hardware.display.DisplayManager wideDisplays; private int wideDisplayDegrees=-1;
 View shutterPulse; android.media.MediaActionSound shutterSound;
 View footerGlass; int previewWidth,previewHeight; CameraIcon flashControl,gearControl,flipControl; TextView exposureBadge; LinearLayout exposureControl,exposureBar,flashBar; ScrollView exposureTray; FrameLayout exposureSlot; boolean autoAskedPermissions, iconOnlyModes,landscapeHeader; TextView zoomControl,shutterView; LinearLayout zoomBar,modePill; ScrollView zoomTray; FrameLayout zoomSlot; int zoomBaseId=-1; String wideZoomLabel; volatile java.util.HashMap<Integer,Float> lensAngles; VideoRecorder recorder; boolean videoMode,recordingVideo; long recordStart; final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper()); Runnable recordTick;
 boolean preserveLandscapePhoto(){return cameraWide()&&!scanner.active&&!videoMode&&!motionMode&&num("photoAspect",0)==0;}
 static RectF containCameraFrame(float sourceWidth,float sourceHeight,float width,float height){
  float factor=Math.min(width/sourceWidth,height/sourceHeight),x=(width-sourceWidth*factor)/2f,y=(height-sourceHeight*factor)/2f;
  return new RectF(x,y,width-x,height-y);
 }
 static Matrix cameraPreviewTransform(float sourceWidth,float sourceHeight,float width,float height,boolean contain){
  Matrix m=new Matrix();
  if(contain)m.setRectToRect(new RectF(0,0,width,height),containCameraFrame(sourceWidth,sourceHeight,width,height),Matrix.ScaleToFit.FILL);
  else{float f=Math.max(width/sourceWidth,height/sourceHeight);m.setScale(f*sourceWidth/width,f*sourceHeight/height,width/2,height/2);}
  return m;
 }
 static Matrix camera2PreviewTransform(float width,float height,int sensor,int display,boolean contain){
  // A Camera2 SurfaceTexture producer already turns the sensor buffer to natural orientation.
  // Use the sensor angle for its dimensions only; rotate just for the display, once.
  boolean naturalPortrait=Math.floorMod(sensor,180)!=0;
  float sx=naturalPortrait?ExperimentalWideStill.PREVIEW.getHeight():ExperimentalWideStill.PREVIEW.getWidth();
  float sy=naturalPortrait?ExperimentalWideStill.PREVIEW.getWidth():ExperimentalWideStill.PREVIEW.getHeight();
  boolean turned=Math.floorMod(display,180)!=0;float dx=turned?sy:sx,dy=turned?sx:sy;
  float scale=contain?Math.min(width/dx,height/dy):Math.max(width/dx,height/dy);
  Matrix transform=new Matrix();transform.setScale(scale*sx/width,scale*sy/height,width/2,height/2);
  transform.postRotate(-display,width/2,height/2);return transform;
 }
 void fitPreview(){if(texture==null||previewWidth<=0||previewHeight<=0)return;float w=texture.getWidth(),h=texture.getHeight();if(w<=0||h<=0)return;boolean contain=preserveLandscapePhoto();texture.setOpaque(!contain);
  if(experimentalWide!=null&&experimentalRoute!=null)texture.setTransform(camera2PreviewTransform(w,h,experimentalRoute.orientation,displayDegrees(),contain));
  else texture.setTransform(cameraPreviewTransform(previewWidth,previewHeight,w,h,contain));
 }
 void cameraScreen(){
  root.setKeepScreenOn(true);
  iconOnlyModes=landscapeHeader=false;cameraStampBounds=cameraStampTextBounds=cameraStampMediaBounds=cameraTopMapBounds=null;root.setBackgroundColor(0xff10171e);viewfinder=new FrameLayout(this){@Override protected void onMeasure(int w,int h){double ratio=frameRatio();if(ratio>0){int pw=MeasureSpec.getSize(w),ph=MeasureSpec.getSize(h);if(pw>0&&ph>0){double target=pw>ph?1.0/ratio:ratio;int vw=pw,vh=(int)Math.round(pw/target);if(vh>ph){vh=ph;vw=(int)Math.round(ph*target);}w=MeasureSpec.makeMeasureSpec(vw,MeasureSpec.EXACTLY);h=MeasureSpec.makeMeasureSpec(vh,MeasureSpec.EXACTLY);}}super.onMeasure(w,h);}};viewfinder.setBackgroundColor(0xff10171e);root.addView(viewfinder,frame(-1,-1,Gravity.CENTER));
  texture=new TextureView(this);viewfinder.addView(texture,frame(-1,-1,Gravity.CENTER));texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){openCamera();}public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){fitPreview();}public boolean onSurfaceTextureDestroyed(SurfaceTexture t){closeCamera();return true;}public void onSurfaceTextureUpdated(SurfaceTexture t){scanner.frame();}});
  shutterPulse=new View(this);shutterPulse.setBackgroundColor(Color.WHITE);shutterPulse.setAlpha(0f);shutterPulse.setVisibility(View.GONE);shutterPulse.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);viewfinder.addView(shutterPulse,frame(-1,-1,Gravity.CENTER));
  stamp=new StampView();viewfinder.addView(stamp,frame(-1,-1,Gravity.CENTER));stamp.setOnClickListener(v->{if(camera!=null)try{camera.autoFocus((success,c)->{});}catch(RuntimeException ignored){}});
  FrameLayout.LayoutParams flash=frame(48,48,Gravity.TOP|Gravity.START);flash.topMargin=dp(12);flash.setMarginStart(dp(12));flashControl=cameraIcon("flash",t("Flash","الفلاش"),this::toggleFlashBar);root.addView(flashControl,flash);
  flashBar=row();flashBar.setBackground(shape(0xb8111820,24));flashBar.setPadding(dp(3),0,dp(3),0);flashBar.setVisibility(View.GONE);FrameLayout.LayoutParams bar=frame(-2,50,Gravity.TOP|Gravity.START);bar.topMargin=dp(66);bar.setMarginStart(dp(12));root.addView(flashBar,bar);
  zoomSlot=new FrameLayout(this);zoomSlot.setBackground(shape(0xb722303d,26));zoomSlot.setClipToOutline(true);FrameLayout.LayoutParams zoom=frame(48,-2,Gravity.CENTER_VERTICAL|Gravity.RIGHT);zoom.rightMargin=dp(12);root.addView(zoomSlot,zoom);
  zoomControl=action("1×",this::toggleZoomBar);zoomControl.setPadding(0,0,0,0);zoomControl.setTextSize(15);zoomControl.setTextDirection(View.TEXT_DIRECTION_LTR);zoomControl.setTextColor(Color.WHITE);setZoomLabel("1×");zoomSlot.addView(zoomControl,frame(48,48,Gravity.CENTER));
  zoomBar=column();zoomBar.setPadding(0,0,0,0);zoomTray=new ScrollView(this);zoomTray.setVerticalScrollBarEnabled(true);zoomTray.addView(zoomBar,new ScrollView.LayoutParams(-1,-2));zoomSlot.addView(zoomTray,frame(48,-2,Gravity.CENTER));
  widePreviewHint=text(t("Preview 1×","المعاينة \u20661×\u2069"),12,Color.WHITE);styleArabicUi(widePreviewHint,false);widePreviewHint.setGravity(Gravity.CENTER);widePreviewHint.setBackground(shape(0xee253745,16));widePreviewHint.setVisibility(View.GONE);FrameLayout.LayoutParams hint=frame(112,29,Gravity.CENTER_VERTICAL|Gravity.RIGHT);hint.rightMargin=dp(12);root.addView(widePreviewHint,hint);widePreviewHint.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob)->placeCameraControls());showZoomTray(false);
  exposureSlot=new FrameLayout(this);exposureSlot.setBackground(shape(0xb722303d,26));exposureSlot.setClipToOutline(true);
  FrameLayout.LayoutParams adjust=frame(48,-2,Gravity.CENTER_VERTICAL|Gravity.LEFT);adjust.leftMargin=dp(12);root.addView(exposureSlot,adjust);
  exposureControl=column();exposureControl.setGravity(Gravity.CENTER);exposureControl.setFocusable(true);
  exposureControl.setContentDescription(t("Photo exposure","سطوع الصورة"));exposureControl.setTooltipText(t("Photo exposure","سطوع الصورة"));exposureControl.setOnClickListener(v->toggleExposureTray());
  CameraIcon bulb=new CameraIcon(this,"bulb");bulb.setFocusable(false);bulb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);exposureControl.addView(bulb,dp(26),dp(26));
  exposureBadge=text("",11,Color.WHITE);exposureBadge.setGravity(Gravity.CENTER);exposureBadge.setTextDirection(View.TEXT_DIRECTION_LTR);exposureBadge.setVisibility(View.GONE);exposureBadge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);exposureControl.addView(exposureBadge,-1,dp(14));exposureSlot.addView(exposureControl,frame(48,48,Gravity.CENTER));
  exposureBar=column();exposureTray=new ScrollView(this);exposureTray.setVerticalScrollBarEnabled(false);exposureTray.addView(exposureBar,new ScrollView.LayoutParams(-1,-2));exposureSlot.addView(exposureTray,frame(48,-2,Gravity.CENTER));hideExposureTray();
  modePill=row();android.graphics.drawable.GradientDrawable modeFrame=shape(0xb81a2532,25);modeFrame.setStroke(dp(1),0xb3d7e2ef);modePill.setBackground(new android.graphics.drawable.InsetDrawable(modeFrame,0,dp(5),0,dp(5)));modePill.setPadding(dp(3),0,dp(3),0);FrameLayout.LayoutParams pill=frame(Math.min(284,getResources().getConfiguration().screenWidthDp-16),48,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);pill.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;pill.topMargin=dp(88);root.addView(modePill,pill);
  modePill.addView(modeButton(t("Photo","صورة"),0),new LinearLayout.LayoutParams(0,-1,1));modePill.addView(modeButton(t("Video","فيديو"),1),new LinearLayout.LayoutParams(0,-1,1));modePill.addView(modeButton(t("Motion photo","صورة متحركة"),2),new LinearLayout.LayoutParams(0,-1,1.55f));modePill.addView(modeButton(t("Scanner","الاسكانر"),3),new LinearLayout.LayoutParams(0,-1,1));
  updateModePill();
  FrameLayout.LayoutParams gear=frame(48,48,Gravity.TOP|Gravity.END);gear.topMargin=dp(12);gear.setMarginEnd(dp(12));gearControl=cameraIcon("settings",t("Settings","الإعدادات"),()->{if(!recordingVideo&&!capturing)show("settings");});root.addView(gearControl,gear);
  status=text("",12,Color.WHITE);styleArabicUi(status,false);status.setPadding(dp(10),0,dp(10),0);status.setGravity(Gravity.CENTER);status.setBackground(shape(0xa91a222b,15));FrameLayout.LayoutParams sp=frame(-2,32,Gravity.TOP|Gravity.CENTER_HORIZONTAL);sp.topMargin=dp(20);sp.leftMargin=dp(67);sp.rightMargin=dp(67);root.addView(status,sp);status.setMaxLines(2);status.setOnClickListener(v->permissions());
  // This decorative portrait backing must not intercept or move any of the three controls.
  footerGlass=new View(this);footerGlass.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);android.graphics.drawable.GradientDrawable glass=shape(0x701b2938,22);glass.setStroke(dp(1),0x5cd6e3ed);footerGlass.setBackground(glass);FrameLayout.LayoutParams gp=frame(-1,76,Gravity.BOTTOM);gp.setMargins(dp(10),0,dp(10),dp(6));root.addView(footerGlass,gp);
  FrameLayout.LayoutParams flip=frame(48,48,Gravity.BOTTOM|Gravity.RIGHT);flip.bottomMargin=dp(20);flip.rightMargin=dp(25);flipControl=cameraIcon("flip",t("Flip camera","تبديل الكاميرا"),()->{if(!recordingVideo)flip();});root.addView(flipControl,flip);
  thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);thumb.setClipToOutline(true);thumb.setBackground(shape(0xa9111820,10));thumb.setContentDescription(t("Camera photos","صور الكاميرا"));thumb.setImageBitmap(galleryGlyph());thumb.setOnClickListener(v->{if(!capturing&&!recordingVideo)show("gallery");});
  FrameLayout.LayoutParams th=frame(52,52,Gravity.BOTTOM|Gravity.LEFT);th.bottomMargin=dp(16);th.leftMargin=dp(20);root.addView(thumb,th);loadThumb();
  if(!autoAskedPermissions&&!yes("initialPermissionsRequested",false)){autoAskedPermissions=true;if(!allowed(Manifest.permission.CAMERA)||!hasLocation()||!allowed(Manifest.permission.RECORD_AUDIO))permissions();else pref.edit().putBoolean("initialPermissionsRequested",true).apply();}
  TextView shutter=action("",this::toggleRecord);shutter.setPadding(0,0,0,0);shutterView=shutter;android.graphics.drawable.GradientDrawable circle=shape(0xbfffffff,50);circle.setStroke(dp(4),0xffc7d7e4);shutter.setBackground(circle);shutter.setContentDescription(t("Take photo","التقاط صورة"));FrameLayout.LayoutParams sh=frame(62,62,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);sh.bottomMargin=dp(13);root.addView(shutter,sh);videoMode=false;motionMode=false;recordingVideo=false;pendingVideo=null;hideExposureTray();scanner.bind();updateModePill();updateShutter();
  root.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,orr,ob)->{placeCameraControls();fitPreview();});
  zoomSlot.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->placeCameraControls());
  exposureSlot.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->placeCameraControls());
  applyOrientationLayout();refresh();
 }
 void placePortraitFooter(int width,int height,int bottomInset){
  if(viewfinder==null||thumb==null||shutterView==null||flipControl==null)return;
  int top=viewfinder.getBottom(),bottom=height-bottomInset;
  int tallest=Math.max(shutterView.getHeight(),Math.max(thumb.getHeight(),flipControl.getHeight()));
  boolean hasFooter=height>width&&viewfinder.getHeight()>0&&tallest>0&&bottom-top>=tallest;
  float center=(top+bottom)*.5f;
  alignFooterControl(thumb,hasFooter,center);alignFooterControl(shutterView,hasFooter,center);alignFooterControl(flipControl,hasFooter,center);scanner.placeFooter();
  if(footerGlass!=null){
   boolean portrait=height>width;footerGlass.setVisibility(portrait?View.VISIBLE:View.INVISIBLE);
   if(portrait)footerGlass.setTranslationY(shutterView.getY()+shutterView.getHeight()*.5f-(footerGlass.getTop()+footerGlass.getBottom())*.5f);
  }
 }
 static void alignFooterControl(View control,boolean hasFooter,float center){
  control.setTranslationY(hasFooter?center-(control.getTop()+control.getBottom())*.5f:0f);
 }
 double frameRatio(){if(scanner.active||videoMode||motionMode)return 9.0/16;switch(pref.getInt("photoAspect",0)){case 0:return 9.0/16;case 1:return 3.0/4;case 2:return 1.0;default:return -1;}}
 int topOverlapDp(){int full=dp(72);if(viewfinder==null||root==null)return full;return Math.max(0,Math.min(full,full-viewfinder.getTop()));}
 int bottomOverlapDp(){int full=dp(88);if(viewfinder==null||root==null)return full;return Math.max(0,Math.min(full,full-(root.getHeight()-viewfinder.getBottom())));}
 boolean portraitIconsOnly(){return true;}
 boolean centerLandscapeFrame(){return true;}
 boolean compactLandscapeSetting(){return !scanner.active&&!videoMode&&num("template",2)==2;}
 boolean cameraWide(){return root!=null&&root.getWidth()>root.getHeight();}
 void applyOrientationLayout(){
  if(viewfinder!=null)viewfinder.requestLayout();
 }
 void configureCameraHeader(boolean wide){
  boolean icons=wide||portraitIconsOnly();
  if(modePill==null||status==null||(iconOnlyModes==icons&&landscapeHeader==wide))return;iconOnlyModes=icons;landscapeHeader=wide;
  FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)modePill.getLayoutParams();
  p.width=icons?dp(184):dp(Math.min(284,getResources().getConfiguration().screenWidthDp-16));p.height=dp(wide?44:48);
  FrameLayout.LayoutParams sp=(FrameLayout.LayoutParams)status.getLayoutParams();sp.height=wide?-2:dp(32);sp.topMargin=dp(wide?8:20);
  status.setPadding(dp(10),dp(wide?3:0),dp(10),dp(wide?3:0));status.setMinHeight(wide?dp(22):0);
  android.graphics.drawable.GradientDrawable modeFrame=shape(0xb81a2532,icons?18:25);
  if(!icons)modeFrame.setStroke(dp(1),0xb3d7e2ef);
  modePill.setBackground(new android.graphics.drawable.InsetDrawable(modeFrame,0,dp(!wide&&icons?8:5),0,dp(!wide&&icons?8:5)));
  modePill.setPadding(dp(3),0,dp(3),0);
  for(int i=0;i<modePill.getChildCount();i++)((LinearLayout.LayoutParams)modePill.getChildAt(i).getLayoutParams()).weight=icons||i!=2?1:1.55f;
  updateModePill();
 }
 int modeMinTop(){return status!=null&&status.getHeight()>0?status.getBottom()+dp(cameraWide()?2:6):root.getPaddingTop()+dp(cameraWide()?32:58);}
 int modeStripHeight(){return modePill!=null&&modePill.getHeight()>0?modePill.getHeight():dp(cameraWide()?44:48);}
 float usableCameraMidY(int height){return (root.getPaddingTop()+height-root.getPaddingBottom())*.5f;}
 int railTop(){return root.getPaddingTop()+dp(68);}
 int railBottom(){return root.getHeight()-root.getPaddingBottom()-dp(76);}
 int pickerRows(int options){return pickerRows(options,root.getWidth(),root.getHeight());}
 int pickerRows(int options,int width,int height){
  int rows=Math.min(5,options);
  if(width>height&&height>0){float mid=usableCameraMidY(height);float top=root.getPaddingTop()+dp(68),bottom=height-root.getPaddingBottom()-dp(76);
   rows=Math.min(rows,Math.max(1,(int)(2*Math.min(mid-top,bottom-mid))/dp(44)));
  }
  return rows;
 }
 int zoomPickerRows(int options,int width,int height){
  if(options>5&&height>=width){float center=height*.5f-dp(44),top=root.getPaddingTop()+dp(68),bottom=height-root.getPaddingBottom()-dp(76);
   if(2*Math.min(center-top,bottom-center)>=dp(44*6))return 6;}
  return pickerRows(options,width,height);
 }
 void resizePicker(ScrollView picker,LinearLayout items,int w,int h){
  if(picker==null||items==null||picker.getVisibility()!=View.VISIBLE||items.getChildCount()==0)return;
  picker.getLayoutParams().height=dp(44*(picker==zoomTray?zoomPickerRows(items.getChildCount(),w,h):pickerRows(items.getChildCount(),w,h)));
 }
 void placeCameraControls(){
  if(!page.equals("camera")||modePill==null||modePill.getHeight()==0||root.getHeight()<=0||shutterView==null||shutterView.getHeight()==0)return;
  boolean wide=cameraWide();float h=modePill.getHeight(),y=modeMinTop();
  // Buttons keep their fixed positions. A top map stays in the background behind them.
  for(View button:new View[]{gearControl,flashControl})if(button!=null)button.setTranslationY(0f);
  modePill.setTranslationY(y-modePill.getTop());
  float centerShift=wide&&centerLandscapeFrame()&&viewfinder!=null?(viewfinder.getLeft()+viewfinder.getRight()-modePill.getLeft()-modePill.getRight())*.5f:0f;
  modePill.setTranslationX(centerShift);status.setTranslationX(centerShift);shutterView.setTranslationX(centerShift);
  if(zoomSlot==null||exposureSlot==null)return;
  float raised=wide?usableCameraMidY(root.getHeight()):root.getHeight()*.5f-dp(44);
  float half=Math.max(Math.max(zoomSlot.getHeight(),exposureSlot.getHeight()),dp(48))*.5f;
  if(!wide&&raised-half<y+h+dp(6)&&raised+half>y-dp(6))raised=Math.min(shutterView.getTop()-half-dp(6),y+h+dp(6)+half);
  zoomSlot.setTranslationY(raised-(zoomSlot.getTop()+zoomSlot.getBottom())*.5f);
  exposureSlot.setTranslationY(raised-(exposureSlot.getTop()+exposureSlot.getBottom())*.5f);
  if(widePreviewHint!=null&&widePreviewHint.getVisibility()==View.VISIBLE){
   boolean roomBelow=viewfinder==null||viewfinder.getBottom()-raised>=dp(220);float hintY=raised+dp(roomBelow?33:-62);
   widePreviewHint.setTranslationY(hintY-widePreviewHint.getTop());
  }
  if(flashBar!=null&&flashBar.getVisibility()==View.VISIBLE){
   float clear=modePill.getY()+modePill.getHeight()+dp(4);boolean crosses=flashBar.getLeft()<modePill.getRight()+dp(4)&&flashBar.getRight()>modePill.getLeft()-dp(4);
   flashBar.setTranslationY(crosses?Math.max(0f,clear-flashBar.getTop()):0f);
  }else if(flashBar!=null)flashBar.setTranslationY(0f);
 }
 boolean allowed(String perm){return checkSelfPermission(perm)==PackageManager.PERMISSION_GRANTED;}
 void permissions(){List<String> p=new ArrayList<>();if(!allowed(Manifest.permission.CAMERA))p.add(Manifest.permission.CAMERA);if(!allowed(Manifest.permission.RECORD_AUDIO))p.add(Manifest.permission.RECORD_AUDIO);if(!p.isEmpty())requestPermissions(p.toArray(new String[0]),3);else {openCamera();startLocation();refresh();}}
 @Override public void onRequestPermissionsResult(int n,String[] p,int[] result){super.onRequestPermissionsResult(n,p,result);if(n==3){if(result.length>0)pref.edit().putBoolean("initialPermissionsRequested",true).apply();openCamera();startLocation();refresh();}}
 boolean hasLocation(){return false;}
 void closeCamera(){resetStillFeedback();closeExperimentalWide();cancelMotion();hideExposureTray();setExposureBadge(null);cameraGeneration++;if(recorder!=null){recorder.release();recorder=null;}if(camera!=null){try{camera.stopPreview();}catch(RuntimeException ignored){}camera.release();camera=null;}capturing=false;}
 void openCamera(){if(!started||!page.equals("camera")||texture==null||!texture.isAvailable()||camera!=null||experimentalWide!=null||capturing||!allowed(Manifest.permission.CAMERA))return;
  try{if(Camera.getNumberOfCameras()<1){refresh();return;}probeLensAngles();camera=Camera.open(cameraId);Camera.CameraInfo ci=new Camera.CameraInfo();Camera.getCameraInfo(cameraId,ci);
  int rot=getWindowManager().getDefaultDisplay().getRotation();int deg=rot==android.view.Surface.ROTATION_90?90:rot==android.view.Surface.ROTATION_180?180:rot==android.view.Surface.ROTATION_270?270:0;
  camera.setDisplayOrientation(ci.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?(ci.orientation+deg)%360:(ci.orientation-deg+360)%360);
   Camera.Parameters p=camera.getParameters(); Camera.Size photo=choose(p.getSupportedPictureSizes(),true), preview=choose(p.getSupportedPreviewSizes(),false);if(photo!=null)p.setPictureSize(photo.width,photo.height);if(preview!=null){p.setPreviewSize(preview.width,preview.height);boolean turned=(ci.orientation-deg+360)%180!=0;previewWidth=turned?preview.height:preview.width;previewHeight=turned?preview.width:preview.height;fitPreview();}p.setRotation(ci.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?(ci.orientation+deg)%360:(ci.orientation-deg+360)%360);
   if(p.getSupportedFocusModes()!=null&&p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
   camera.setParameters(p);camera.setPreviewTexture(texture.getSurfaceTexture());camera.startPreview();rememberLensAngle(cameraId,camera.getParameters().getHorizontalViewAngle());syncFlash();syncZoom(p);if(supportsExposure(p))renderExposure(p);
  }catch(IOException|RuntimeException e){closeCamera();}refresh();
 }
 Camera.Size choose(List<Camera.Size> sizes,boolean photo){if(sizes==null||sizes.isEmpty())return null;double ratio=pref==null?16.0/9:switchRatio();Camera.Size best=sizes.get(0);double score=Double.MAX_VALUE;for(Camera.Size s:sizes){double a=(double)s.width*s.height, target=photo?4300000:1000000;double aspectError=Math.abs((double)s.width/s.height-ratio);double k=aspectError*8+Math.abs(Math.log(a/target));if(preserveLandscapePhoto()&&aspectError>.002)k+=100+aspectError*100;if(k<score){best=s;score=k;}}return best;}
 double switchRatio(){double r=frameRatio();return r>0?1.0/r:4.0/3;}
 boolean motionMode,recordingMotion; File pendingMotion; Runnable motionTimer;
 TextView modeButton(String label,int mode){TextView v=text(label,12,Color.WHITE);v.setGravity(Gravity.CENTER);v.setPaddingRelative(dp(5),0,dp(5),0);v.setCompoundDrawablePadding(dp(3));v.setMaxLines(1);v.setOnClickListener(w->{
  if(recordingVideo||capturing||recordingMotion)return;if(mode==(scanner.active?3:motionMode?2:videoMode?1:0))return;
  if(experimentalWide!=null)restoreRegularCamera();
  videoMode=mode==1;motionMode=mode==2;if(scanner.active!=(mode==3))showZoomTray(false);scanner.enter(mode==3);if(scanner.active&&!scanner.overlay)stopLocation();else if(started)startLocation();hideExposureTray();scanner.refresh();updateModePill();updateShutter();applyOrientationLayout();fitPreview();if(videoMode)enterVideoMode();else if(recorder!=null)exitVideoMode();refresh();
 });return v;}
 void updateModePill(){if(modePill==null)return;for(int i=0;i<modePill.getChildCount();i++){
  TextView v=(TextView)modePill.getChildAt(i);boolean sel=i==(scanner.active?3:motionMode?2:videoMode?1:0);
  String label=i==0?t("Photo","صورة"):i==1?t("Video","فيديو"):i==2?t("Motion photo","صورة متحركة"):t("Scanner","الاسكانر");
  v.setText(iconOnlyModes?"":label);v.setContentDescription(iconOnlyModes?label:null);v.setTooltipText(iconOnlyModes?label:null);
  v.setTextColor(sel?0xff14202c:Color.WHITE);v.setSelected(sel);
  CameraIcon icon=new CameraIcon(this,i==0?"camera":i==1?"video":i==2?"motion":"scan");icon.tint=sel?0xff14202c:Color.WHITE;
  int n=dp(iconOnlyModes?22:15);Bitmap art=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);icon.layout(0,0,n,n);icon.draw(new Canvas(art));
  android.graphics.drawable.BitmapDrawable mark=new android.graphics.drawable.BitmapDrawable(getResources(),art);mark.setBounds(0,0,n,n);
  android.graphics.drawable.Drawable selected=sel?new android.graphics.drawable.InsetDrawable(shape(0xd1ffffff,20),dp(iconOnlyModes?2:0),dp(8),dp(iconOnlyModes?2:0),dp(8)):shape(0x00000000,20);
  if(iconOnlyModes){
   v.setCompoundDrawablesRelative(null,null,null,null);mark.setGravity(Gravity.CENTER);
   android.graphics.drawable.LayerDrawable layers=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{selected,mark});layers.setPaddingMode(android.graphics.drawable.LayerDrawable.PADDING_MODE_STACK);v.setBackground(layers);
  }else{v.setBackground(selected);v.setCompoundDrawablesRelative(mark,null,null,null);}
 }}
 void updateShutter(){if(shutterView==null)return;android.graphics.drawable.GradientDrawable circle=shape(videoMode?0xcdd43c33:recordingMotion?0xcd547fad:0xbfffffff,recordingVideo||recordingMotion?12:50);circle.setStroke(dp(4),0xffc7d7e4);shutterView.setBackground(circle);shutterView.setContentDescription(scanner.active?t("Capture page manually","التقاط الصفحة يدويًا"):videoMode?(recordingVideo?t("Stop recording","إيقاف التسجيل"):t("Record video","تسجيل فيديو")):motionMode?(recordingMotion?t("Capturing motion photo","جارٍ التقاط صورة متحركة"):t("Take motion photo","التقاط صورة متحركة")):t("Take photo","التقاط صورة"));}
 void showZoomTray(boolean visible){
  if(zoomTray==null)return;
  zoomTray.setVisibility(visible?View.VISIBLE:View.GONE);zoomBar.setVisibility(visible?View.VISIBLE:View.GONE);zoomControl.setVisibility(visible?View.GONE:View.VISIBLE);if(experimentalWide!=null||widePreviewHint!=null&&widePreviewHint.getVisibility()==View.VISIBLE)zoomExperimentalStyle(!visible&&experimentalWide!=null);
 }
 void animateTray(View slot,float from){slot.animate().cancel();slot.setScaleY(from);slot.animate().scaleY(1f).setDuration(160).start();}
 void animateZoom(float from){animateTray(zoomSlot,from);}
 void setZoomLabel(String label){zoomControl.setText(label);zoomControl.setContentDescription(t("Zoom","التقريب")+" "+label);}
 void selectZoomLabel(String label){scanner.zoomChanged();setZoomLabel(label);float expansion=Math.max(1f,Math.min(5f,zoomSlot.getHeight()/(float)dp(48)));showZoomTray(false);animateZoom(expansion);}
 static String ratioLabel(double ratio){return (Math.abs(ratio-Math.rint(ratio))<.0001?Long.toString(Math.round(ratio)):String.format(Locale.US,"%.1f",ratio))+"×";}
 void syncZoom(Camera.Parameters p){if(zoomControl==null)return;try{
  if(wideZoomLabel!=null){setZoomLabel(wideZoomLabel);return;}
  List<Integer> ratios=p.isZoomSupported()?p.getZoomRatios():null;setZoomLabel(ratios==null||ratios.isEmpty()?"1×":ratioLabel(ratios.get(Math.min(Math.max(p.getZoom(),0),ratios.size()-1))/100.0));
 }catch(RuntimeException ignored){setZoomLabel("1×");}}
 @Override public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);if(started&&page.equals("camera")&&!recordingVideo&&experimentalWide==null){if(recorder!=null)exitVideoMode();closeCamera();openCamera();}
  // Android relays out the camera UI. Keep the already-open Camera2 stream on ordinary rotation.
  if(experimentalWide!=null&&viewfinder!=null)viewfinder.requestLayout();
  if(texture!=null)texture.post(()->{fitPreview();if(videoMode&&recorder==null&&!recordingVideo)enterVideoMode();});refresh();}
 static class WideZoom {final int cameraId;final String label;WideZoom(int id,String l){cameraId=id;label=l;}}
 static WideZoom wideZoomCandidate(int id,float mainAngle,float candidateAngle){
  // The horizontal views come from Camera1 for the active picture sizes; do not invent an ultra-wide if not exposed.
  if(!(mainAngle>0&&mainAngle<180&&candidateAngle>mainAngle&&candidateAngle<180))return null;
  double ratio=Math.tan(Math.toRadians(mainAngle/2.0))/Math.tan(Math.toRadians(candidateAngle/2.0));
  return ratio<.95?new WideZoom(id,ratioLabel(ratio)):null;
 }
 Camera openZoomProbe(int id){return Camera.open(id);}
 void probeLensAngles(){if(lensAngles!=null)return;java.util.HashMap<Integer,Float> map=new java.util.HashMap<>();try{int n=Camera.getNumberOfCameras();for(int id=0;id<n;id++){if(id==cameraId)continue;Camera lens=null;try{lens=openZoomProbe(id);float angle=lens.getParameters().getHorizontalViewAngle();if(angle>0)map.put(id,angle);}catch(RuntimeException ignored){}finally{if(lens!=null)lens.release();}}}catch(RuntimeException ignored){}if(!map.isEmpty())lensAngles=map;}
 void rememberLensAngle(int id,float angle){if(!(angle>0&&angle<180))return;HashMap<Integer,Float> snapshot=lensAngles==null?new HashMap<>():new HashMap<>(lensAngles);snapshot.put(id,angle);lensAngles=snapshot;}
 String lensReport(){
  if(!allowed(Manifest.permission.CAMERA))return t("Camera permission is needed to measure the lens angles.","يلزم إذن الكاميرا لقياس زوايا العدسات.");
  if(lensAngles==null&&camera==null)probeLensAngles();List<String> rows=new ArrayList<>();int rear=0;
  try{for(int id=0;id<Camera.getNumberOfCameras();id++){Camera.CameraInfo info=new Camera.CameraInfo();Camera.getCameraInfo(id,info);boolean back=info.facing==Camera.CameraInfo.CAMERA_FACING_BACK;if(back)rear++;Float angle=lensAngles==null?null:lensAngles.get(id);rows.add(t("Camera #","الكاميرا رقم ")+id+" · "+(back?t("Rear","خلفية"):t("Front","أمامية"))+" · "+(angle==null?t("angle unavailable","الزاوية غير متاحة"):Math.round(angle)+"°"));}}catch(RuntimeException ignored){}
  if(rows.isEmpty())return t("No cameras reported","لم يتم العثور على كاميرات");
  if(rear==1)rows.add(t("Camera1 exposes one rear camera. A separate wide lens may be hidden by Android.","واجهة Camera1 تتيح كاميرا خلفية واحدة. قد لا يتيح أندرويد العدسة الواسعة للتطبيق."));
  return String.join("\n",rows);
 }
 WideZoom findWideZoom(Camera.Parameters main){
  try {Camera.CameraInfo active=new Camera.CameraInfo();Camera.getCameraInfo(cameraId,active);if(active.facing!=Camera.CameraInfo.CAMERA_FACING_BACK)return null;
   float mainAngle=main.getHorizontalViewAngle(), bestAngle=mainAngle;WideZoom best=null;java.util.Map<Integer,Float> cached=lensAngles;
   for(int id=0;id<Camera.getNumberOfCameras();id++){
    if(id==cameraId)continue;
    try{Camera.CameraInfo info=new Camera.CameraInfo();Camera.getCameraInfo(id,info);if(info.facing!=active.facing)continue;}catch(RuntimeException ignored){continue;}
    if(cached!=null){Float angle=cached.get(id);if(angle==null)continue;WideZoom found=wideZoomCandidate(id,mainAngle,angle);if(found!=null&&angle>bestAngle){bestAngle=angle;best=found;}continue;}
    Camera lens=null;try{
     lens=openZoomProbe(id);float angle=lens.getParameters().getHorizontalViewAngle();WideZoom found=wideZoomCandidate(id,mainAngle,angle);
     if(found!=null&&angle>bestAngle){bestAngle=angle;best=found;}
    }catch(RuntimeException ignored){}finally{if(lens!=null)lens.release();}
   }return best;
  }catch(RuntimeException ignored){return null;}
 }
 boolean reopenZoomLens(int id){int previous=cameraId;closeCamera();cameraId=id;openCamera();if(camera!=null)return true;cameraId=previous;openCamera();return false;}
 void selectZoomLens(int id,int base,String wide,String label){
  if(capturing||recordingVideo)return;
  if(flashBar!=null)flashBar.setVisibility(View.GONE);if(videoMode)exitVideoMode();
  List<ZoomStop> stops=wide!=null?baseZoomStops(camera):Collections.emptyList();
  if(reopenZoomLens(id)){zoomBaseId=base;wideZoomLabel=wide;wideBaseStops=stops;selectZoomLabel(label);}
  else {showZoomTray(false);toast(t("Could not switch zoom lens","تعذر تبديل عدسة التقريب"));}
  if(videoMode)enterVideoMode();
 }
 void addZoomOption(String label,boolean selected,Runnable run){
  TextView v=action(label,run);v.setMinHeight(0);v.setPadding(0,0,0,0);v.setTextSize(13);v.setTextDirection(View.TEXT_DIRECTION_LTR);v.setTextColor(selected?0xff1c2b37:Color.WHITE);v.setContentDescription(t("Zoom","التقريب")+" "+label);v.setSelected(selected);
  if(selected)v.setBackground(shape(0xd1e8f0f6,23));zoomBar.addView(v,new LinearLayout.LayoutParams(-1,dp(44)));
 }
 int displayDegrees(){int r=getWindowManager().getDefaultDisplay().getRotation();return r==android.view.Surface.ROTATION_90?90:r==android.view.Surface.ROTATION_180?180:r==android.view.Surface.ROTATION_270?270:0;}
 private final android.hardware.display.DisplayManager.DisplayListener wideDisplayListener=new android.hardware.display.DisplayManager.DisplayListener(){
  @Override public void onDisplayAdded(int id){}
  @Override public void onDisplayRemoved(int id){}
  @Override public void onDisplayChanged(int id){Display current=getWindowManager().getDefaultDisplay();if(experimentalWide==null||current.getDisplayId()!=id)return;
   int rotation=displayDegrees();if(rotation!=wideDisplayDegrees){wideDisplayDegrees=rotation;fitPreview();}
  }
 };
 void watchWideRotation(boolean active){
  android.view.WindowManager.LayoutParams window=getWindow().getAttributes();
  int animation=active?android.view.WindowManager.LayoutParams.ROTATION_ANIMATION_CROSSFADE:android.view.WindowManager.LayoutParams.ROTATION_ANIMATION_ROTATE;
  if(window.rotationAnimation!=animation){window.rotationAnimation=animation;getWindow().setAttributes(window);}
  if(active&&wideDisplays==null){wideDisplays=(android.hardware.display.DisplayManager)getSystemService(DISPLAY_SERVICE);wideDisplayDegrees=displayDegrees();if(wideDisplays!=null)wideDisplays.registerDisplayListener(wideDisplayListener,handler);}
  else if(!active&&wideDisplays!=null){wideDisplays.unregisterDisplayListener(wideDisplayListener);wideDisplays=null;wideDisplayDegrees=-1;}
 }
 android.hardware.camera2.CameraManager experimentalManager(){return (android.hardware.camera2.CameraManager)getSystemService(CAMERA_SERVICE);}
 boolean experimentalRear(){try{Camera.CameraInfo info=new Camera.CameraInfo();Camera.getCameraInfo(cameraId,info);return info.facing==Camera.CameraInfo.CAMERA_FACING_BACK;}catch(RuntimeException e){return false;}}
 ExperimentalWideStill.Route experimentalChoice(){return ExperimentalWideStill.eligibleMode(experimentalRear(),videoMode,motionMode,scanner.active)?ExperimentalWideStill.find(experimentalManager()):null;}
 void zoomExperimentalStyle(boolean enabled){
  if(zoomSlot==null)return;android.graphics.drawable.GradientDrawable bg=shape(enabled?0xff275f98:0xb722303d,26);if(enabled)bg.setStroke(dp(1),0xffa9ccef);zoomSlot.setBackground(bg);zoomSlot.setClipToOutline(true);
  if(widePreviewHint!=null)widePreviewHint.setVisibility(enabled?View.VISIBLE:View.GONE);
 }
 ExperimentalWideStill.Session openExperimentalSession(ExperimentalWideStill.Route route,ExperimentalWideStill.Listener listener){
  ExperimentalWideStill nativeCamera=new ExperimentalWideStill(route,listener);
  return new ExperimentalWideStill.Session(){public void take(int degrees){nativeCamera.take(degrees);}public void close(){nativeCamera.close();}
   {handler.post(()->{if(experimentalWide==this&&texture!=null&&texture.isAvailable())nativeCamera.start(experimentalManager(),texture.getSurfaceTexture());});}};
 }
 boolean experimentalSurfaceReady(){return texture!=null&&texture.isAvailable();}
 void startExperimentalWide(ExperimentalWideStill.Route route){
  if(route==null||capturing||experimentalWide!=null||!started||!experimentalSurfaceReady())return;
  List<ZoomStop> stops=baseZoomStops(camera);closeCamera();wideBaseStops=stops;wideZoomLabel=null;zoomBaseId=-1;experimentalRoute=route;final int ticket=cameraGeneration;
  wideReady=false;prepareShutterSound();experimentalWide=openExperimentalSession(route,new ExperimentalWideStill.Listener(){
   public void ready(){if(ticket!=cameraGeneration||experimentalWide==null)return;wideReady=true;refresh();}
   public void invalid(){if(ticket!=cameraGeneration||experimentalWide==null)return;restoreRegularCamera();toast(t("0.5× capture is unavailable. Returned to 1×; no photo was saved.","تعذر الالتقاط عند 0.5×. تمت العودة إلى 1× دون حفظ صورة."));}
   public void still(byte[] bytes){if(ticket!=cameraGeneration||experimentalWide==null||!capturing||widePending==null)return;Stamp.Data saved=widePending;int orientation=widePendingRotation;widePending=null;capturing=false;stillFeedbackConfirmed(true);recordPhotoNumber(saved.time);io.execute(()->savePhoto(bytes,saved,orientation));}
  });
  watchWideRotation(true);previewWidth=ExperimentalWideStill.PREVIEW.getHeight();previewHeight=ExperimentalWideStill.PREVIEW.getWidth();showFlashState("off",false);selectZoomLabel("0.5×");fitPreview();refresh();
 }
 void closeExperimentalWide(){if(experimentalWide==null)return;ExperimentalWideStill.Session old=experimentalWide;experimentalWide=null;experimentalRoute=null;wideReady=false;widePending=null;wideBaseStops=Collections.emptyList();old.close();watchWideRotation(false);zoomExperimentalStyle(false);if(zoomControl!=null){setZoomLabel("1×");showZoomTray(false);}}
 void restoreRegularCamera(){restoreRegularCamera(null);}
 void restoreRegularCamera(Runnable afterOpen){
  closeCamera();openCamera();if(camera!=null){if(afterOpen!=null)afterOpen.run();return;}
  if(started){int token=cameraGeneration;handler.postDelayed(()->{if(!started||token!=cameraGeneration||experimentalWide!=null||!page.equals("camera"))return;
   if(camera==null){openCamera();if(videoMode&&recorder==null)enterVideoMode();}
   if(afterOpen!=null){if(camera!=null&&!capturing&&!recordingVideo)afterOpen.run();else if(camera==null)toast(t("Could not reopen the camera","تعذرت إعادة فتح الكاميرا"));}
  },350);}
 }
 static final class ZoomStop {
  final double ratio; final int index,actual;
  ZoomStop(double ratio,int index,int actual){this.ratio=ratio;this.index=index;this.actual=actual;}
  String label(){return ratioLabel(ratio);}
 }
 List<ZoomStop> supportedZoomStops(Camera.Parameters p){
  List<Integer> ratios=p.isZoomSupported()?p.getZoomRatios():null;int top=ratios==null?-1:Math.min(p.getMaxZoom(),ratios.size()-1);
  List<ZoomStop> out=new ArrayList<>();if(top<0)return out;
  int maxRatio=ratios.get(top),previous=-1;double[] choices=scanner.active?new double[]{1,1.5,2,3,5}:new double[]{1,3,5,7,9};
  for(double stop:choices){
   if(stop*100>maxRatio*1.02)continue;
   int index=0;for(int i=1;i<=top;i++)if(Math.abs(ratios.get(i)-stop*100)<Math.abs(ratios.get(index)-stop*100))index=i;
   if(index==previous||Math.abs(ratios.get(index)-stop*100)>stop*8)continue;
   previous=index;out.add(new ZoomStop(stop,index,ratios.get(index)));
  }return out;
 }
 List<ZoomStop> baseZoomStops(Camera base){
  if(base!=null)try{List<ZoomStop> stops=supportedZoomStops(base.getParameters());if(!stops.isEmpty())return stops;}catch(RuntimeException ignored){}
  return Collections.singletonList(new ZoomStop(1,0,100));
 }
 void selectRegularZoom(Camera target,ZoomStop stop){
  if(target==null||target!=camera||capturing||recordingVideo)return;
  try{Camera.Parameters p=target.getParameters();if(p.isZoomSupported()){p.setZoom(stop.index);target.setParameters(p);}selectZoomLabel(stop.label());}
  catch(RuntimeException e){toast(t("Could not set zoom","تعذر ضبط التقريب"));}
 }
 void applyRestoredZoom(double ratio){
  // Recompute the index from the reopened lens, rather than applying the previous session's index.
  for(ZoomStop stop:baseZoomStops(camera))if(stop.ratio==ratio){selectRegularZoom(camera,stop);return;}
  if(camera!=null)try{syncZoom(camera.getParameters());showZoomTray(false);}catch(RuntimeException ignored){}
  toast(t("Could not set zoom","تعذر ضبط التقريب"));
 }
 void returnFromWide(double ratio){
  if(capturing||recordingVideo)return;
  if(experimentalWide!=null){restoreRegularCamera(()->applyRestoredZoom(ratio));return;}
  int base=zoomBaseId;if(wideZoomLabel==null||base<0)return;
  if(flashBar!=null)flashBar.setVisibility(View.GONE);if(videoMode)exitVideoMode();
  if(reopenZoomLens(base)){zoomBaseId=-1;wideZoomLabel=null;wideBaseStops=Collections.emptyList();applyRestoredZoom(ratio);}
  else {showZoomTray(false);toast(t("Could not switch zoom lens","تعذر تبديل عدسة التقريب"));}
  if(videoMode)enterVideoMode();
 }
 void toggleZoomBar(){if(capturing||recordingVideo||(camera==null&&experimentalWide==null))return;
  if(zoomTray.getVisibility()==View.VISIBLE){selectZoomLabel(zoomControl.getText().toString());return;}
  if(flashBar!=null)flashBar.setVisibility(View.GONE);hideExposureTray();
  try{zoomBar.removeAllViews();int selectedRow=0;
   if(experimentalWide!=null||wideZoomLabel!=null&&zoomBaseId>=0){
    String current=experimentalWide!=null?"0.5×":wideZoomLabel;addZoomOption(current,true,()->selectZoomLabel(current));
    for(ZoomStop stop:wideBaseStops.isEmpty()?baseZoomStops(null):wideBaseStops)addZoomOption(stop.label(),false,()->returnFromWide(stop.ratio));
   }else{
    Camera target=camera;Camera.Parameters p=target.getParameters();WideZoom wide=findWideZoom(p);int base=cameraId;
    ExperimentalWideStill.Route direct=wide==null?experimentalChoice():null;
    if(direct!=null)addZoomOption("0.5×",false,()->startExperimentalWide(direct));
    if(wide!=null)addZoomOption(wide.label,false,()->selectZoomLens(wide.cameraId,base,wide.label,wide.label));
    List<ZoomStop> stops=supportedZoomStops(p);
    if(stops.isEmpty()&&(wide!=null||direct!=null))addZoomOption("1×",true,()->selectZoomLabel("1×"));
    else if(!stops.isEmpty()){
     List<Integer> ratios=p.getZoomRatios();int current=p.getZoom(),currentRatio=ratios.get(Math.min(Math.max(current,0),Math.min(p.getMaxZoom(),ratios.size()-1)));
     int row=zoomBar.getChildCount();long bestDiff=Long.MAX_VALUE;
     for(ZoomStop stop:stops){addZoomOption(stop.label(),stop.index==current,()->selectRegularZoom(target,stop));
      long diff=Math.abs(stop.actual-currentRatio);if(diff<bestDiff){bestDiff=diff;selectedRow=row;}row++;
     }
    }
   }
   int rows=zoomBar.getChildCount();if(rows<2){toast(t("Zoom unavailable on this camera","التقريب غير متاح في هذه الكاميرا"));return;}
   int visible=zoomPickerRows(rows,root.getWidth(),root.getHeight()),height=dp(44*visible);android.view.ViewGroup.LayoutParams tray=zoomTray.getLayoutParams();tray.height=height;zoomTray.setLayoutParams(tray);scanner.zoomChanged();showZoomTray(true);animateZoom(dp(48)/(float)height);
   final int offset=dp(44*Math.max(0,selectedRow-visible/2));zoomTray.post(()->{if(zoomTray.getVisibility()==View.VISIBLE)zoomTray.scrollTo(0,offset);});
  }catch(RuntimeException e){showZoomTray(false);toast(t("Zoom unavailable","التقريب غير متاح"));}}
 void enterVideoMode(){if(camera==null)return;
  try{beginRecorder((w,h,t)->videoStamp(w,h,t));}catch(IOException|RuntimeException e){toast(t("Could not start video mode","تعذر تشغيل وضع الفيديو"));exitVideoMode();}}
 void beginRecorder(VideoRecorder.OverlaySource overlay)throws IOException{
  if(camera==null||texture==null||!texture.isAvailable()||texture.getWidth()<2||texture.getHeight()<2)throw new IOException("Camera preview unavailable");
  camera.stopPreview();camera.setPreviewTexture(null);recorder=new VideoRecorder(camera,new android.view.Surface(texture.getSurfaceTexture()),overlay);recorder.start(texture.getWidth(),texture.getHeight());camera.setPreviewTexture(recorder.cameraSurfaceTexture());camera.startPreview();
 }
 void exitVideoMode(){recordingStampLayout=null;if(recorder!=null){recorder.release();recorder=null;}recordingVideo=false;updateShutter();if(camera!=null&&texture!=null&&texture.isAvailable())try{camera.stopPreview();camera.setPreviewTexture(texture.getSurfaceTexture());camera.startPreview();}catch(IOException|RuntimeException e){closeCamera();openCamera();}}
 // Placement freezes in viewfinder coordinates at record start and scales with the exported image.
 static final class VideoStampLayout {
  final float leftFraction,widthFraction,insetTop,insetBottom,logoTop,logoBottom;
  final boolean compact;
  VideoStampLayout(float left,float width,float insetTop,float insetBottom,float logoTop,float logoBottom,boolean compact){this.logoTop=logoTop;this.logoBottom=logoBottom;this.leftFraction=left;this.widthFraction=width;this.insetTop=insetTop;this.insetBottom=insetBottom;this.compact=compact;}
  RectF apply(Stamp.Data d,int w,int h){d.insetTop=insetTop;d.insetBottom=insetBottom;d.logoTopReserve=logoTop;d.logoBottomReserve=logoBottom;d.compactLandscape=compact;return new RectF(leftFraction*w,0,(leftFraction+widthFraction)*w,h);}
 }
 volatile VideoStampLayout recordingStampLayout;
 VideoStampLayout captureVideoStampLayout(){
  int w=viewfinder.getWidth(),h=viewfinder.getHeight();if(w<=0||h<=0)throw new IllegalStateException("Video preview not laid out");
  Stamp.Data d=photoStampData(stampTime());RectF frame=previewStampLayout(d,w,h);
  return new VideoStampLayout(frame.left/w,frame.width()/w,d.insetTop,d.insetBottom,d.logoTopReserve,d.logoBottomReserve,d.compactLandscape);
 }
 Bitmap videoStamp(int w,int h,long time){return videoStamp(w,h,time,data(time));}
 Bitmap videoStamp(int w,int h,long time,Stamp.Data d){
  d.livePreview=false;d.fitToPreview=true;
  VideoStampLayout current=recordingStampLayout;
  RectF frame=current==null?new RectF(0,0,w,h):current.apply(d,w,h);
  d.mediaFrameWidth=w;Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Stamp.draw(new Canvas(b),frame,d);return b;
 }
 void toggleRecord(){if(scanner.active){scanner.capture();return;}if(motionMode){startMotion();return;}if(!videoMode){capture();return;}
  if(camera==null)return;if(recorder==null){enterVideoMode();if(recorder==null)return;}
  if(recordingVideo){stopVideo();return;}
  boolean audio=allowed(Manifest.permission.RECORD_AUDIO);if(!audio)toast(t("Recording without sound; allow the microphone for audio","التسجيل بدون صوت؛ اسمح بالميكروفون لتسجيل الصوت"));
  int hint=0; // Frame is rendered in the orientation at recording start.
  Uri out=null;ParcelFileDescriptor pfd=null;try{String id=new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.DISPLAY_NAME,"Bplus_Gps_"+id+".mp4");v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");v.put(MediaStore.Video.Media.RELATIVE_PATH,"Movies/GPS Camera Zoom Review");v.put(MediaStore.Video.Media.IS_PENDING,1);
   out=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v);if(out==null)throw new IOException("MediaStore");
   pfd=getContentResolver().openFileDescriptor(out,"rw");if(pfd==null)throw new IOException("MediaStore output unavailable");
   int ew=texture.getWidth(),eh=texture.getHeight();int longEdge=Math.max(ew,eh);if(longEdge>1280){ew=ew*1280/longEdge;eh=eh*1280/longEdge;}ew&=~1;eh&=~1;
   recordingStampLayout=captureVideoStampLayout();
   recorder.startRecording(pfd,ew,eh,audio,hint);recordingVideo=true;recordStart=System.currentTimeMillis();updateShutter();
   recordTick=new Runnable(){public void run(){if(!recordingVideo)return;long s=(System.currentTimeMillis()-recordStart)/1000;status.setText(String.format(Locale.US,"%02d:%02d",s/60,s%60));ui.postDelayed(this,500);}};ui.post(recordTick);
   pendingVideo=out;}catch(IOException|RuntimeException e){recordingStampLayout=null;if(pfd!=null)try{pfd.close();}catch(IOException ignored){}if(out!=null)try{getContentResolver().delete(out,null,null);}catch(RuntimeException ignored){}if(recorder!=null)exitVideoMode();toast(t("Could not record video","تعذر تسجيل الفيديو"));recordingVideo=false;updateShutter();}
 }
 static final int MOTION_MS=2500;
 void startMotion(){
  if(!allowed(Manifest.permission.CAMERA)){permissions();return;}if(capturing||camera==null)return;
  hideExposureTray();showZoomTray(false);flashBar.setVisibility(View.GONE);final Stamp.Data frozen=photoStampData(stampTime());final long frozenMapGeneration=mapGeneration;
  ParcelFileDescriptor out=null;try{
   pendingMotion=File.createTempFile("motion-capture-",".mp4",getCacheDir());
   beginRecorder((w,h,t)->{Bitmap overlay=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);if(!mapNetwork()||(frozen.mapMode==SatelliteReview.MODE&&mapGeneration!=frozenMapGeneration))frozen.streetReady=false;Stamp.draw(new Canvas(overlay),new RectF(0,0,w,h),frozen);return overlay;});
   int w=texture.getWidth(),h=texture.getHeight(),edge=Math.max(w,h);if(edge>1280){w=w*1280/edge;h=h*1280/edge;}
   if((w&~1)<16||(h&~1)<16)throw new IOException("No motion preview dimensions");
   if(previewWidth>0&&previewHeight>0)recorder.keepMotionFraming((float)previewWidth/previewHeight);
   out=ParcelFileDescriptor.open(pendingMotion,ParcelFileDescriptor.MODE_READ_WRITE|ParcelFileDescriptor.MODE_TRUNCATE);
   recorder.startRecording(out,w&~1,h&~1,false,0);out=null;
   capturing=recordingMotion=true;int ticket=cameraGeneration;motionTimer=()->finishMotion(ticket,frozen.time);handler.postDelayed(motionTimer,MOTION_MS);updateShutter();refresh();
  }catch(IOException|RuntimeException ex){if(out!=null)try{out.close();}catch(IOException ignored){}cancelMotion();if(recorder!=null)exitVideoMode();toast(t("Could not capture motion photo","تعذّر التقاط الصورة المتحركة"));}
 }
 void cancelMotion(){if(motionTimer!=null){handler.removeCallbacks(motionTimer);motionTimer=null;}if(pendingMotion!=null){pendingMotion.delete();pendingMotion=null;}if(recordingMotion){recordingMotion=false;capturing=false;updateShutter();}}
 void finishMotion(int ticket,long time){
  if(!recordingMotion||ticket!=cameraGeneration||pendingMotion==null)return;
  File clip=pendingMotion;pendingMotion=null;motionTimer=null;recordingMotion=capturing=false;boolean valid=recorder!=null&&recorder.stopRecording();exitVideoMode();refresh();
  if(!valid){clip.delete();toast(t("Could not capture motion photo","تعذّر التقاط الصورة المتحركة"));return;}
  recordPhotoNumber(time);io.execute(()->saveMotion(clip,time));
 }
 void saveMotion(File clip,long time){
  Bitmap cover=null;
  try(android.media.MediaMetadataRetriever decoder=new android.media.MediaMetadataRetriever()){
   decoder.setDataSource(clip.getAbsolutePath());String ms=decoder.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
   long duration=ms==null?0:Long.parseLong(ms);if(duration<1750||duration>3500)throw new IOException("Unexpected motion duration");
   cover=decoder.getFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);if(cover==null)throw new IOException("No motion cover");
   ByteArrayOutputStream jpeg=new ByteArrayOutputStream();if(!cover.compress(Bitmap.CompressFormat.JPEG,94,jpeg))throw new IOException("Could not encode motion cover");byte[] still=jpeg.toByteArray();
   String id=new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date(time));
   Uri saved=write("Bplus_Gps_"+id+MotionPhoto.SUFFIX,out->MotionPhoto.write(out,still,clip,0));pref.edit().putString("lastPhoto",saved.toString()).apply();
   runOnUiThread(()->{if(!started||isFinishing()||!page.equals("camera"))return;loadThumb();appDialog().setTitle(t("Motion photo saved","تم حفظ الصورة المتحركة")).setNegativeButton(t("Done","تم"),null).setNeutralButton(t("Play","تشغيل"),(d,w)->playMotion(saved)).setPositiveButton(t("Share","مشاركة"),(d,w)->shareMotion(saved)).show();});
  }catch(IOException|RuntimeException failure){runOnUiThread(()->{if(started)toast(t("Could not save motion photo","تعذّر حفظ الصورة المتحركة"));});}finally{if(cover!=null)cover.recycle();clip.delete();}
 }
 void shareMotion(Uri saved){Intent i=new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM,saved).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("Motion photo",saved));startActivity(Intent.createChooser(i,t("Share motion photo","مشاركة الصورة المتحركة")));}
 void playMotion(Uri item){
  final FrameLayout current=root;io.execute(()->{
   File extracted=null;
   try{ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(item,"r");if(fd==null)throw new IOException("Motion file unavailable");
    try(java.io.FileInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
     long whole=fd.getStatSize();if(whole<=0)throw new IOException("Motion size unavailable");
     long length=MotionPhoto.clipLength(new BufferedInputStream(in));extracted=File.createTempFile("motion-play-",".mp4",getCacheDir());
     try(OutputStream out=new BufferedOutputStream(new FileOutputStream(extracted))){MotionPhoto.extract(in.getChannel(),out,whole,length);}
    }
   }catch(IOException|RuntimeException ex){if(extracted!=null)extracted.delete();runOnUiThread(()->{if(started&&root==current){toast(t("Motion not available; opening the still","الحركة غير متاحة؛ سيتم فتح الصورة الثابتة"));openCameraPhoto(item);}});return;}
   File playable=extracted;runOnUiThread(()->{if(root!=current||!started||isFinishing()||isDestroyed()){playable.delete();return;}
    VideoView player=new VideoView(this);FrameLayout media=new FrameLayout(this);media.setBackgroundColor(Color.BLACK);media.addView(player,frame(-1,360,Gravity.CENTER));
    AlertDialog dialog=appDialog().setTitle(t("Motion photo","صورة متحركة")).setView(media).setNegativeButton(t("Done","تم"),null).setNeutralButton(t("Still","الصورة الثابتة"),(d,w)->openCameraPhoto(item)).setPositiveButton(t("Share","مشاركة"),(d,w)->shareMotion(item)).create();
    player.setOnPreparedListener(mp->{mp.setLooping(true);player.start();});player.setOnErrorListener((mp,what,extra)->{dialog.dismiss();toast(t("Motion could not play; opening the still","تعذّر تشغيل الحركة؛ سيتم فتح الصورة الثابتة"));openCameraPhoto(item);return true;});
    dialog.setOnDismissListener(d->{player.stopPlayback();playable.delete();});dialog.show();player.setVideoPath(playable.getAbsolutePath());
   });
  });
 }
 Uri pendingVideo;
 void stopVideo(){recordingVideo=false;updateShutter();if(recordTick!=null)ui.removeCallbacks(recordTick);boolean saved=recorder!=null&&recorder.stopRecording();recordingStampLayout=null;final Uri out=pendingVideo;pendingVideo=null;
  finishVideoSave(out,saved);
 }
 void finishVideoSave(Uri out,boolean saved){
  if(out!=null&&saved){ContentValues visible=new ContentValues();visible.put(MediaStore.Video.Media.IS_PENDING,0);try{saved=getContentResolver().update(out,visible,null,null)>0;}catch(RuntimeException e){saved=false;}}
  if(out!=null&&!saved){try{getContentResolver().delete(out,null,null);}catch(RuntimeException ignored){}if(started)toast(t("Could not save video","تعذر حفظ الفيديو"));}
  refresh();
 }
 void flip(){int n=Camera.getNumberOfCameras();if(n<2){toast(t("No second camera","لا توجد كاميرا أخرى"));return;}if(capturing||recordingVideo)return;if(flashBar!=null)flashBar.setVisibility(View.GONE);if(videoMode)exitVideoMode();closeCamera();zoomBaseId=-1;wideZoomLabel=null;wideBaseStops=Collections.emptyList();showZoomTray(false);cameraId=(cameraId+1)%n;openCamera();}
 void hideExposureTray(){if(exposureTray!=null){exposureSlot.animate().cancel();exposureSlot.setScaleY(1);exposureTray.setVisibility(View.GONE);}if(exposureControl!=null)exposureControl.setVisibility(View.VISIBLE);if(exposureSlot!=null)exposureSlot.setVisibility(videoMode?View.GONE:View.VISIBLE);}
 void setExposureBadge(String number){if(exposureBadge==null)return;boolean adjusted=number!=null;exposureBadge.setText(adjusted?number:"");exposureBadge.setVisibility(adjusted?View.VISIBLE:View.GONE);exposureControl.setContentDescription(t("Photo exposure","سطوع الصورة")+(adjusted?" "+number:""));}
 static boolean supportsExposure(Camera.Parameters p){return p!=null&&p.getMaxExposureCompensation()>p.getMinExposureCompensation()&&Float.isFinite(p.getExposureCompensationStep())&&p.getExposureCompensationStep()>0;}
 static String evLabel(int value,float step){return value==0?"0":String.format(Locale.US,"%+.2f",value*step).replaceFirst("0+$","").replaceFirst("[.]$","").replace('-', '\u2212');}
 static java.util.SortedMap<Integer,String> exposureStops(int min,int max,float step,int current){
  java.util.SortedMap<Integer,String> out=new TreeMap<>(Collections.reverseOrder());
  if(!Float.isFinite(step)||step<=0||min>=max)return out;
  for(int nominal=2;nominal>=-2;nominal--){
   int pick=Math.round(nominal/step);if(pick<min||pick>max||Math.abs(pick*step-nominal)>.35f||(pick==0&&nominal!=0))continue;
   out.put(pick,evLabel(pick,step));
  }
  if(max>0&&out.keySet().stream().noneMatch(n->n>0)){int q=Math.max(min,Math.min(max,Math.max(1,Math.round(2/step))));out.put(q,evLabel(q,step));}
  if(min<0&&out.keySet().stream().noneMatch(n->n<0)){int q=Math.min(max,Math.max(min,Math.min(-1,Math.round(-2/step))));out.put(q,evLabel(q,step));}
  if(current>=min&&current<=max)out.put(current,evLabel(current,step));
  return out;
 }
 void renderExposure(Camera.Parameters p){int value=p.getExposureCompensation();setExposureBadge(value==0?null:evLabel(value,p.getExposureCompensationStep()));}
 void toggleExposureTray(){if(experimentalWide!=null){toast(t("Exposure controls are unavailable at this zoom.","التحكم في السطوع غير متاح عند هذا التقريب."));return;}if(capturing||recordingVideo||videoMode)return;
  if(exposureTray.getVisibility()==View.VISIBLE){collapseExposure();return;}
  if(camera==null){if(!allowed(Manifest.permission.CAMERA))permissions();else toast(t("Camera unavailable","الكاميرا غير متاحة"));return;}
  try{Camera target=camera;Camera.Parameters p=target.getParameters();if(!supportsExposure(p)){toast(t("Photo brightness control is unavailable on this camera","التحكم في سطوع الصورة غير متاح في هذه الكاميرا"));return;}
   int active=p.getExposureCompensation(),selected=0,row=0;java.util.SortedMap<Integer,String> stops=exposureStops(p.getMinExposureCompensation(),p.getMaxExposureCompensation(),p.getExposureCompensationStep(),active);
   if(stops.size()<2){toast(t("Photo brightness control is unavailable on this camera","التحكم في سطوع الصورة غير متاح في هذه الكاميرا"));return;}
   showZoomTray(false);if(flashBar!=null)flashBar.setVisibility(View.GONE);renderExposure(p);exposureBar.removeAllViews();
   for(java.util.Map.Entry<Integer,String> entry:stops.entrySet()){
    int index=entry.getKey();String label=entry.getValue();boolean isSelected=index==active;if(isSelected)selected=row;row++;
    TextView item=action(label,()->applyExposurePreset(target,index));item.setMinHeight(0);item.setPadding(0,0,0,0);item.setTextSize(13);item.setTextDirection(View.TEXT_DIRECTION_LTR);item.setTextColor(isSelected?0xff1c2b37:Color.WHITE);item.setContentDescription(t("Exposure ","السطوع ")+label);item.setSelected(isSelected);
    if(isSelected)item.setBackground(shape(0xffe8f0f6,23));exposureBar.addView(item,new LinearLayout.LayoutParams(-1,dp(44)));
   }
   int visible=pickerRows(stops.size()),height=dp(44*visible);android.view.ViewGroup.LayoutParams layout=exposureTray.getLayoutParams();layout.height=height;exposureTray.setLayoutParams(layout);exposureControl.setVisibility(View.GONE);exposureTray.setVisibility(View.VISIBLE);animateTray(exposureSlot,dp(48)/(float)height);
   int offset=dp(44*Math.max(0,selected-visible/2));exposureTray.post(()->{if(exposureTray.getVisibility()==View.VISIBLE)exposureTray.scrollTo(0,offset);});
  }catch(RuntimeException ex){hideExposureTray();toast(t("Could not read exposure range","تعذر قراءة نطاق السطوع"));}
 }
 void collapseExposure(){float from=Math.max(1f,Math.min(5f,exposureSlot.getHeight()/(float)dp(48)));hideExposureTray();animateTray(exposureSlot,from);}
 void applyExposurePreset(Camera target,int value){
  if(target!=camera||capturing||recordingVideo||videoMode)return;
  try{Camera.Parameters p=target.getParameters();if(!supportsExposure(p)||value<p.getMinExposureCompensation()||value>p.getMaxExposureCompensation()){hideExposureTray();return;}
   if(p.getExposureCompensation()!=value){p.setExposureCompensation(value);target.setParameters(p);}Camera.Parameters actual=target.getParameters();renderExposure(actual);collapseExposure();
   if(actual.getExposureCompensation()!=value)toast(t("This camera did not apply that exposure","الكاميرا لم تطبق درجة السطوع المطلوبة"));
  }catch(RuntimeException ex){hideExposureTray();toast(t("Could not change photo brightness","تعذر تغيير سطوع الصورة"));}
 }
 static java.util.List<String> flashModes(java.util.List<String> supported){java.util.ArrayList<String> out=new java.util.ArrayList<>();if(supported!=null)for(String mode:new String[]{"off","on","torch","auto"})if(supported.contains(mode))out.add(mode);return out;}
 String flashLabel(String mode){switch(mode){case "on":return t("Flash on capture","فلاش عند الالتقاط");case "torch":return t("Continuous light","إضاءة مستمرة");case "auto":return t("Automatic flash","فلاش تلقائي");default:return t("Flash off","الفلاش متوقف");}}
 void showFlashState(String mode,boolean supported){if(flashControl==null)return;flashControl.flashMode=mode==null?"off":mode;flashControl.flashAvailable=supported;String label=supported?flashLabel(flashControl.flashMode):t("Flash unavailable","الفلاش غير متاح");flashControl.setContentDescription(label);flashControl.setTooltipText(label);flashControl.invalidate();}
 void syncFlash(){if(camera==null)return;try{Camera.Parameters p=camera.getParameters();showFlashState(p.getFlashMode(),flashModes(p.getSupportedFlashModes()).size()>1);}catch(RuntimeException e){showFlashState("off",false);}}
 void toggleFlashBar(){if(capturing)return;if(experimentalWide!=null){toast(t("Flash is unavailable at this zoom. Select 1× to use it.","الفلاش غير متاح عند هذا التقريب. اختر 1× لاستخدامه."));return;}if(camera==null){if(!allowed(Manifest.permission.CAMERA))permissions();else toast(t("Camera unavailable","الكاميرا غير متاحة"));return;}
  if(flashBar.getVisibility()==View.VISIBLE){flashBar.setVisibility(View.GONE);return;}
  showZoomTray(false);hideExposureTray();
  try{Camera.Parameters p=camera.getParameters();java.util.List<String> modes=flashModes(p.getSupportedFlashModes());if(modes.size()<2){showFlashState("off",false);toast(t("Flash unavailable on this camera","الفلاش غير متاح في هذه الكاميرا"));return;}
  flashBar.removeAllViews();String current=p.getFlashMode();final Camera target=camera;
  for(String mode:modes){final String chosen=mode;String symbol=mode.equals("auto")?"flashauto":mode.equals("torch")?"torch":"flash";
   CameraIcon icon=cameraIcon(symbol,flashLabel(mode),()->{flashBar.setVisibility(View.GONE);if(target!=camera||capturing)return;try{Camera.Parameters cur=target.getParameters();cur.setFlashMode(chosen);target.setParameters(cur);String actual=target.getParameters().getFlashMode();syncFlash();if(!chosen.equals(actual))toast(t("This camera did not apply the selected mode","لم تُطبِّق الكاميرا الوضع المحدد"));}catch(RuntimeException e){syncFlash();toast(t("Could not set flash","تعذر ضبط الفلاش"));}});
   icon.flashMode=mode;if(mode.equals(current)){icon.setBackground(shape(0x59ffcf83,24));icon.setTag("current");}else icon.setBackground(shape(0x00000000,24));
   flashBar.addView(icon,dp(44),dp(44));}
  flashBar.setVisibility(View.VISIBLE);}catch(RuntimeException e){toast(t("Flash unavailable","الفلاش غير متاح"));}}
 AlertDialog.Builder appDialog(){return dialogBuilder(false);}
 AlertDialog.Builder mapPickerDialog(){return dialogBuilder(true);}
 AlertDialog.Builder dialogBuilder(boolean fixedPicker){
  return new AlertDialog.Builder(this){
   @Override public AlertDialog.Builder setSingleChoiceItems(CharSequence[] items,int checked,DialogInterface.OnClickListener selected){
    ArrayAdapter<CharSequence> rows=new ArrayAdapter<CharSequence>(MainActivity.this,android.R.layout.simple_list_item_single_choice,items){
     @Override public View getView(int pos,View old,ViewGroup parent){
      CheckedTextView label=(CheckedTextView)super.getView(pos,old,parent);label.setTextColor(INK);label.setTextSize(15);label.setMinHeight(dp(49));
      label.setCheckMarkTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xff245689,0xff657c90}));styleArabicUi(label,false);return label;
     }
    };return super.setSingleChoiceItems(rows,checked,selected);
   }
   @Override public AlertDialog create(){AlertDialog dialog=super.create();
    // Configure the window while detached. The first visible frame has final size and no motion.
    dialog.create();styleAppDialog(dialog,fixedPicker);freezeCardWindow(dialog);
    return dialog;}
  };
 }
 void freezeCardWindow(AlertDialog dialog){
  Window w=dialog.getWindow();if(w==null)return;
  w.setWindowAnimations(getResources().getIdentifier("MapPickerWindowAnimation","style",getPackageName()));
  if(hasTextField(w.getDecorView()))w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
 }
 boolean hasTextField(View v){if(v instanceof EditText)return true;if(v instanceof ViewGroup){ViewGroup parent=(ViewGroup)v;for(int i=0;i<parent.getChildCount();i++)if(hasTextField(parent.getChildAt(i)))return true;}return false;}
 void prepareCustomCard(AlertDialog dialog,int maxWidth){
  dialog.create();Window w=dialog.getWindow();if(w==null)return;
  w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(Math.min(dp(maxWidth),getResources().getDisplayMetrics().widthPixels-dp(32)),-2);
  w.getDecorView().setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);freezeCardWindow(dialog);
 }
 void styleAppDialog(AlertDialog dialog,boolean fixed){
  Window w=dialog.getWindow();if(w==null)return;
  w.setBackgroundDrawable(shape(Color.WHITE,24));w.setDimAmount(.46f);
  w.setLayout(Math.min(dp(392),Math.max(dp(220),root.getWidth()>0?root.getWidth()-dp(32):getResources().getDisplayMetrics().widthPixels-dp(32))),-2);
  View decor=w.getDecorView();decor.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
  int titleId=getResources().getIdentifier("alertTitle","id","android");TextView title=titleId==0?null:dialog.findViewById(titleId);
  if(title!=null){title.setTextColor(INK);title.setTextSize(20);title.setAccessibilityHeading(true);styleArabicUi(title,true);if(fixed){title.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);title.setGravity((rtl?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);}}
  TextView message=dialog.findViewById(android.R.id.message);if(message!=null){message.setTextColor(GRAY);message.setTextSize(14);styleArabicUi(message,false);}
  for(int id:new int[]{DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_NEUTRAL,DialogInterface.BUTTON_POSITIVE}){
   Button button=dialog.getButton(id);if(button==null)continue;
   boolean primary=id==DialogInterface.BUTTON_POSITIVE;button.setAllCaps(false);styleArabicUi(button,true);button.setTextColor(primary?Color.WHITE:0xff245689);button.setMinHeight(dp(42));button.setPadding(dp(13),0,dp(13),0);
   android.graphics.drawable.GradientDrawable fill=shape(primary?0xff245689:0xffedf5ff,12);
   button.setBackground(new android.graphics.drawable.InsetDrawable(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(primary?0x38ffffff:0x30245689),fill,null),dp(3),dp(3),dp(3),dp(3)));
  }
  ListView list=dialog.getListView();if(list!=null){list.setDivider(new android.graphics.drawable.ColorDrawable(LINE));list.setDividerHeight(dp(1));list.setBackgroundColor(Color.WHITE);}
 }
 View dialogField(EditText edit){
  FrameLayout field=new FrameLayout(this);field.setPadding(dp(20),dp(5),dp(20),dp(11));edit.setTextColor(INK);edit.setHintTextColor(GRAY);edit.setTextSize(15);edit.setMinHeight(dp(48));edit.setPadding(dp(13),dp(8),dp(13),dp(8));edit.setBackground(settingsCard(false));field.addView(edit,new FrameLayout.LayoutParams(-1,-2));return field;
 }
 void editNote(){EditText e=new EditText(this);styleArabicUi(e,false);e.setHint(t("Write a note for this photo","اكتب ملاحظة لهذه الصورة"));e.setText(str("note",""));e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(96)});e.setSingleLine(true);e.setTextDirection(rtl?View.TEXT_DIRECTION_FIRST_STRONG_RTL:View.TEXT_DIRECTION_FIRST_STRONG_LTR);e.setGravity((rtl?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);mapPickerDialog().setTitle(t("Freeform note","ملاحظة حرة")).setView(dialogField(e)).setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Save","حفظ"),(d,k)->{pref.edit().putString("note",e.getText().toString().trim()).apply();refresh();}).show();}
 void editProject(){
  final boolean fromCamera=page.equals("camera");
  if(fromCamera&&(recordingVideo||recordingMotion||capturing))return;
  EditText e=new EditText(this);styleArabicUi(e,false);e.setHint(t("Project or site name","اسم المشروع أو الموقع"));e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(90)});e.setSingleLine(true);e.setTextDirection(rtl?View.TEXT_DIRECTION_FIRST_STRONG_RTL:View.TEXT_DIRECTION_FIRST_STRONG_LTR);e.setGravity((rtl?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);e.setText(str("project",""));e.setSelection(e.getText().length());
  dialogBuilder(true).setTitle(t("Change project name","تغيير اسم المشروع")).setView(dialogField(e)).setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Save","حفظ"),(d,w)->{
   pref.edit().putString("project",e.getText().toString().trim()).apply();if(fromCamera)refresh();else show("content");
  }).show();
 }
 void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 void prepareShutterSound(){if(shutterSound==null)try{shutterSound=new android.media.MediaActionSound();shutterSound.load(android.media.MediaActionSound.SHUTTER_CLICK);}catch(RuntimeException ignored){releaseShutterSound();}}
 void releaseShutterSound(){if(shutterSound!=null){try{shutterSound.release();}catch(RuntimeException ignored){}shutterSound=null;}}
 void playWideShutter(){prepareShutterSound();if(shutterSound!=null)try{shutterSound.play(android.media.MediaActionSound.SHUTTER_CLICK);}catch(RuntimeException ignored){}}
 void stillFeedbackStarted(){
  if(shutterView==null)return;shutterView.setAlpha(.64f);shutterView.setActivated(true);shutterView.setContentDescription(t("Capturing photo","جارٍ التقاط الصورة"));
 }
 void resetStillFeedback(){
  if(shutterView!=null&&shutterView.isActivated()){shutterView.setActivated(false);shutterView.setAlpha(1f);updateShutter();}
  if(shutterPulse!=null){shutterPulse.animate().cancel();shutterPulse.setAlpha(0f);shutterPulse.setVisibility(View.GONE);}
 }
 void stillFeedbackConfirmed(boolean camera2){
  resetStillFeedback();if(!started||!page.equals("camera"))return;
  // Camera1 plays the native shutter sound itself. Camera2 needs its system sound explicitly.
  if(camera2)playWideShutter();
  View pulse=shutterPulse;if(pulse!=null){pulse.setVisibility(View.VISIBLE);pulse.setAlpha(.24f);pulse.animate().alpha(0f).setDuration(165).withEndAction(()->pulse.setVisibility(View.GONE)).start();}
 }
 void capture(){if(!allowed(Manifest.permission.CAMERA)){permissions();return;}if(capturing)return;if(experimentalWide!=null){
   if(!wideReady){toast(t("Preparing 0.5× capture…","جارٍ تجهيز الالتقاط عند 0.5×…"));return;}
   showZoomTray(false);int display=displayDegrees();widePendingRotation=WidePhotoOrientation.requestDegrees(experimentalRoute.orientation,display);
   widePending=photoStampData(System.currentTimeMillis());
   boolean portrait=widePendingRotation==90||widePendingRotation==270;
   if(widePending.aspect!=1f&&(widePending.aspect<1f)!=portrait)widePending.aspect=1f/widePending.aspect;
   widePending.compactLandscape=!portrait&&compactLandscapeSetting();if(portrait)widePending.preserveFullPhoto=false;
   capturing=true;stillFeedbackStarted();experimentalWide.take(display);return;
  }if(camera==null)return;hideExposureTray();
  final Stamp.Data data=photoStampData(System.currentTimeMillis());int ticket=cameraGeneration;capturing=true;stillFeedbackStarted();
  try{takeStill(camera,(bytes,c)->{if(ticket!=cameraGeneration)return;capturing=false;
   boolean delivered=bytes!=null&&bytes.length>0;
   if(delivered){recordPhotoNumber(data.time);stillFeedbackConfirmed(false);}else resetStillFeedback();
   try{c.startPreview();}catch(RuntimeException e){closeCamera();openCamera();}
   io.execute(()->savePhoto(bytes,data));
  });}catch(RuntimeException e){capturing=false;resetStillFeedback();toast(t("Could not take photo","تعذر التقاط الصورة"));}
 }
 void takeStill(Camera c,Camera.PictureCallback callback){c.takePicture(null,null,callback);}
 void savePhoto(byte[] raw,Stamp.Data d){savePhoto(raw,d,-1);}
 void savePhoto(byte[] raw,Stamp.Data d,int wideRotation){Uri output=null;try{
  BitmapFactory.Options option=new BitmapFactory.Options();option.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,option);option.inJustDecodeBounds=false;option.inSampleSize=Math.max(option.outWidth,option.outHeight)>4200?2:1;
  int sourceExif=exifOrientation(raw);Bitmap decoded=BitmapFactory.decodeByteArray(raw,0,raw.length,option);if(decoded==null)throw new IOException("decode");
  int exif=wideRotation>=0?WidePhotoOrientation.effectiveExif(decoded.getWidth(),decoded.getHeight(),sourceExif,wideRotation):sourceExif;
  if(wideRotation>=0&&exif==0){decoded.recycle();throw new IOException("unresolved wide JPEG orientation");}
  Matrix m=new Matrix();switch(exif){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(270);m.postScale(-1,1);break;case 8:m.setRotate(270);break;default:if(wideRotation<0){if(d.aspect<=1f&&decoded.getWidth()>decoded.getHeight())m.setRotate(90);else if(d.aspect>1f&&decoded.getWidth()<decoded.getHeight())m.setRotate(90);}}
  Bitmap portrait=m.isIdentity()?decoded:Bitmap.createBitmap(decoded,0,0,decoded.getWidth(),decoded.getHeight(),m,true);if(portrait!=decoded)decoded.recycle();
  int w=portrait.getWidth(),h=portrait.getHeight(),cw=Math.max(1,Math.min(w,Math.round(h*d.aspect))),ch=Math.max(1,Math.min(h,Math.round(w/d.aspect)));
  if(d.preserveFullPhoto){cw=Math.max(w,Math.round(h*d.aspect));ch=Math.max(h,Math.round(w/d.aspect));}
  Bitmap bmp=Bitmap.createBitmap(cw,ch,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bmp);Paint filtering=new Paint(Paint.FILTER_BITMAP_FLAG);
  if(d.preserveFullPhoto){canvas.drawColor(0xff10171e);canvas.drawBitmap(portrait,null,containCameraFrame(w,h,cw,ch),filtering);}
  else canvas.drawBitmap(portrait,new Rect((w-cw)/2,(h-ch)/2,(w+cw)/2,(h+ch)/2),new Rect(0,0,cw,ch),filtering);
  portrait.recycle();Stamp.draw(canvas,new RectF(0,0,cw,ch),d);
  String id=new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date(d.time));try{output=write("Bplus_Gps_"+id+".jpg",out->{if(!bmp.compress(Bitmap.CompressFormat.JPEG,94,out))throw new IOException("compress");});}finally{bmp.recycle();}
  final Uri saved=output;pref.edit().putString("lastPhoto",saved.toString()).apply();
  boolean cleanFailed=false;if(d.clean)try{String original="Bplus_Original_"+id+".jpg";if(wideRotation>=0&&WidePhotoOrientation.validTag(sourceExif)!=exif)writeWideOriginal(original,raw,exif);else write(original,out->out.write(raw));}catch(IOException|RuntimeException e){cleanFailed=true;}final boolean partial=cleanFailed;
  runOnUiThread(()->{if(!started||isFinishing()||isDestroyed())return;if(page.equals("camera"))loadThumb();if(partial)toast(t("Could not save the optional original copy","تعذر حفظ النسخة الأصلية الاختيارية"));});
 }catch(IOException|RuntimeException e){runOnUiThread(()->{if(started)toast(t("Could not save photo","تعذر حفظ الصورة"));});}}
 void writeWideOriginal(String name,byte[] raw,int orientation)throws IOException{
  // Correct only the optional original copy's orientation tag. Its JPEG pixels are not recompressed.
  File temporary=File.createTempFile("wide-original-", ".jpg",getCacheDir());
  try{try(FileOutputStream out=new FileOutputStream(temporary)){out.write(raw);}
   android.media.ExifInterface meta=new android.media.ExifInterface(temporary.getPath());
   meta.setAttribute(android.media.ExifInterface.TAG_ORIENTATION,Integer.toString(orientation));meta.saveAttributes();
   write(name,out->{try(FileInputStream src=new FileInputStream(temporary)){byte[] chunk=new byte[16384];int n;while((n=src.read(chunk))!=-1)out.write(chunk,0,n);}});
  }finally{temporary.delete();}
 }
 interface Writer{void write(OutputStream out)throws IOException;}
 Uri write(String name,Writer writer)throws IOException{ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/GPS Camera Zoom Review");v.put(MediaStore.Images.Media.IS_PENDING,1);ContentResolver cr=getContentResolver();Uri u=cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(u==null)throw new IOException("MediaStore");boolean ok=false;try{try(OutputStream o=cr.openOutputStream(u)){if(o==null)throw new IOException("Output");writer.write(o);}ContentValues visible=new ContentValues();visible.put(MediaStore.Images.Media.IS_PENDING,0);if(cr.update(u,visible,null,null)!=1)throw new IOException("Cannot publish photo");ok=true;return u;}finally{if(!ok)cr.delete(u,null,null);}}
 static int exifOrientation(byte[] raw){try{return new android.media.ExifInterface(new ByteArrayInputStream(raw)).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,0);}catch(IOException|RuntimeException ex){return 0;}}
 Bitmap galleryGlyph(){if(galleryGlyph==null){int size=dp(48);CameraIcon icon=new CameraIcon(this,"photos");icon.layout(0,0,size,size);galleryGlyph=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);icon.draw(new Canvas(galleryGlyph));}return galleryGlyph;}
 void openCameraPhoto(Uri saved){if(saved==null)return;try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(saved,"image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(ActivityNotFoundException|SecurityException e){toast(t("Could not open photo","تعذر فتح الصورة"));}}
 final Set<Uri> motionItems=java.util.concurrent.ConcurrentHashMap.newKeySet();
 List<Uri> cameraPhotos(boolean latestOnly){
  Uri collection=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;List<Uri> photos=new ArrayList<>();
  String where="owner_package_name=? AND relative_path=? AND substr(_display_name,1,10)=? AND is_pending=0";
  try(android.database.Cursor cursor=getContentResolver().query(collection,new String[]{MediaStore.Images.Media._ID,MediaStore.Images.Media.DISPLAY_NAME},where,new String[]{getPackageName(),"Pictures/GPS Camera Zoom Review/","Bplus_Gps_"},"_display_name DESC, _id DESC")){
   while(cursor!=null&&cursor.moveToNext()){Uri found=ContentUris.withAppendedId(collection,cursor.getLong(0));if(MotionPhoto.named(cursor.getString(1)))motionItems.add(found);else motionItems.remove(found);photos.add(found);if(latestOnly)break;}
  }return photos;
 }
 Uri lastOwnedPhoto(){try{List<Uri> photos=cameraPhotos(true);return photos.isEmpty()?null:photos.get(0);}catch(RuntimeException failure){return null;}}
 void galleryScreen(){
  LinearLayout pageView=column();root.addView(pageView,new FrameLayout.LayoutParams(-1,-1));LinearLayout header=row();CameraIcon back=navChevron(true,0xff245689);back.setContentDescription(t("Back","رجوع"));back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);back.setFocusable(true);back.setOnClickListener(v->onBackPressed());header.addView(back,dp(54),dp(58));TextView heading=text(t("Camera photos","صور الكاميرا"),21,INK);styleArabicUi(heading,true);heading.setAccessibilityHeading(true);header.addView(heading,new LinearLayout.LayoutParams(0,dp(58),1));TextView pdf=action("PDF",()->{});pdf.setContentDescription(t("Create PDF report","إنشاء تقرير PDF"));pdf.setVisibility(View.GONE);header.addView(pdf,dp(60),dp(48));pageView.addView(header);
  TextView state=text(t("Loading photos…","جارٍ تحميل الصور…"),15,GRAY);state.setGravity(Gravity.CENTER);state.setPadding(dp(16),0,dp(16),0);pageView.addView(state,new LinearLayout.LayoutParams(-1,0,1));
  GridView grid=new GridView(this);grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(106));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(7));grid.setVerticalSpacing(dp(7));grid.setPadding(dp(14),dp(8),dp(14),dp(12));grid.setLayoutDirection(pageView.getLayoutDirection());grid.setVisibility(View.GONE);pageView.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
  FrameLayout current=root;io.execute(()->{List<Uri> photos=null;try{photos=cameraPhotos(false);}catch(RuntimeException ignored){}final List<Uri> rows=photos;runOnUiThread(()->{if(current!=root||isFinishing()||isDestroyed())return;
   if(rows==null||rows.isEmpty()){state.setText(rows==null?t("Could not load Camera photos","تعذر تحميل صور الكاميرا"):t("No Camera photos yet","لا توجد صور من الكاميرا بعد"));return;}
   pdf.setVisibility(View.VISIBLE);pdf.setOnClickListener(v->selectReportPhotos(grid,rows,pdf));state.setVisibility(View.GONE);grid.setVisibility(View.VISIBLE);grid.setAdapter(new BaseAdapter(){
    final android.util.LruCache<Uri,Bitmap> cached=new android.util.LruCache<>(36);
    public int getCount(){return rows.size();}public Uri getItem(int i){return rows.get(i);}public long getItemId(int i){return i;}
    public View getView(int i,View old,android.view.ViewGroup parent){FrameLayout cell=old instanceof FrameLayout?(FrameLayout)old:new FrameLayout(MainActivity.this);cell.removeAllViews();
     Uri photo=getItem(i);boolean motion=motionItems.contains(photo);cell.setAlpha(reportSelection!=null&&reportSelection.contains(photo)?.48f:1f);cell.setLayoutParams(new AbsListView.LayoutParams(-1,dp(118)));cell.setBackground(settingsCard(false));cell.setClipToOutline(true);cell.setContentDescription((motion?t("Motion photo ","صورة متحركة "):t("Camera photo ","صورة الكاميرا "))+(i+1));
     ImageView image=new ImageView(MainActivity.this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cell.addView(image,frame(-1,-1,Gravity.CENTER));cell.setTag(photo);
     if(motion){CameraIcon play=new CameraIcon(MainActivity.this,"motion");play.setFocusable(false);play.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);play.setBackground(shape(0xc0172739,18));FrameLayout.LayoutParams spot=frame(30,30,Gravity.BOTTOM|Gravity.RIGHT);spot.bottomMargin=dp(6);spot.rightMargin=dp(6);cell.addView(play,spot);}
     Bitmap previous=cached.get(photo);image.setImageBitmap(previous);if(previous==null)io.execute(()->{if(current!=root)return;Bitmap b=readThumb(photo);runOnUiThread(()->{if(b!=null&&current==root){cached.put(photo,b);if(photo.equals(cell.getTag()))image.setImageBitmap(b);}});});return cell;}

   });grid.setOnItemClickListener((parent,v,i,id)->{Uri item=rows.get(i);if(reportSelection==null){if(motionItems.contains(item))playMotion(item);else openCameraPhoto(item);return;}if(!reportSelection.remove(item)){if(reportSelection.size()>=PhotoReport.MAX_PAGES){toast(t("Choose up to 50 photos","اختر حتى ٥٠ صورة"));return;}reportSelection.add(item);}v.setAlpha(reportSelection.contains(item)?.48f:1f);pdf.setText("PDF ("+reportSelection.size()+")");});
  });});
 }
 static final int SAVE_PDF=24;
 Set<Uri> reportSelection;
 ArrayList<Uri> reportPhotos; String reportTitle="";
 void selectReportPhotos(GridView grid,List<Uri> rows,TextView pdf){
  if(reportSelection==null){reportSelection=new LinkedHashSet<>();pdf.setText("PDF (0)");toast(t("Tap the photos to include, then tap PDF again","اختر الصور ثم اضغط PDF مرة أخرى"));return;}
  if(reportSelection.isEmpty()){reportSelection=null;pdf.setText("PDF");return;}
  ArrayList<Uri> selected=new ArrayList<>();for(int i=rows.size()-1;i>=0;i--)if(reportSelection.contains(rows.get(i)))selected.add(rows.get(i));
  EditText title=new EditText(this);styleArabicUi(title,false);title.setSingleLine(true);title.setHint(t("Project name (optional)","اسم المشروع (اختياري)"));title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(90)});
  appDialog().setTitle(t("Save photo report?","حفظ تقرير الصور؟")).setView(dialogField(title))
   .setMessage(t("Only your selected stamped photos will be included. The report is created on this device.","سيضم التقرير الصور المختومة التي اخترتها فقط، وسيُنشأ على جهازك."))
   .setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Choose where to save","اختر مكان الحفظ"),(dialog,w)->{
    reportPhotos=selected;reportTitle=title.getText().toString().trim();Intent dest=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Bplus-Photo-Report.pdf");
    try{startActivityForResult(dest,SAVE_PDF);}catch(ActivityNotFoundException ex){reportPhotos=null;toast(t("No file picker available","لا يوجد منتقي ملفات"));}
   }).show();
 }
 void savePhotoReport(Uri dest,List<Uri> selected,String project){
  final boolean ar=rtl;
  io.execute(()->{
   File staging=null;boolean ok=false;
   try{
    staging=File.createTempFile("bplus-report-",".pdf",getCacheDir());
    try(OutputStream out=new FileOutputStream(staging)){PhotoReport.write(out,selected.size(),i->android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(getContentResolver(),selected.get(i)),(decoder,info,src)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight(),edge=Math.max(w,h);if(edge>1600)decoder.setTargetSize(Math.max(1,w*1600/edge),Math.max(1,h*1600/edge));decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);}),project,ar);}
    try(InputStream in=new FileInputStream(staging);OutputStream out=getContentResolver().openOutputStream(dest,"wt")){if(out==null)throw new IOException("Output unavailable");byte[] buf=new byte[32768];int n;while((n=in.read(buf))>0)out.write(buf,0,n);}
    ok=true;
   }catch(IOException|RuntimeException ignored){}finally{if(staging!=null)staging.delete();}
   final boolean done=ok;runOnUiThread(()->{if(!isDestroyed()){toast(done?t("PDF report saved","تم حفظ تقرير PDF"):t("Could not save PDF report","تعذر حفظ تقرير PDF"));if(page.equals("gallery"))show("gallery");}});
  });
 }
 void loadThumb(){
  final ImageView target=thumb;if(target==null||io.isShutdown())return;
  io.execute(()->{String stored=str("lastPhoto","");Uri item=stored.isEmpty()?null:Uri.parse(stored);Bitmap b=readThumb(item);if(b==null){item=lastOwnedPhoto();b=readThumb(item);}final Uri found=item;final Bitmap art=b;
   runOnUiThread(()->{if(thumb!=target||isDestroyed()||isFinishing())return;thumbnailUri=art==null?null:found;target.setScaleType(art==null?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);target.setImageBitmap(art==null?galleryGlyph():art);target.setVisibility(scanner.active?View.INVISIBLE:View.VISIBLE);});});
 }
 Bitmap readThumb(Uri item){if(item==null||!"content".equals(item.getScheme())||!"media".equals(item.getAuthority()))return null;
  try{return getContentResolver().loadThumbnail(item,new android.util.Size(dp(72),dp(72)),null);}catch(IOException|RuntimeException e){return null;}
 }
 void startLocation(){startHeading();if(locationStarted||lm==null||!hasLocation())return;locationStarted=true;for(String p:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER})try{lm.requestLocationUpdates(p,4000,5f,listener,Looper.getMainLooper());Location l=lm.getLastKnownLocation(p);if(l!=null)onLocation(l);}catch(IllegalArgumentException|SecurityException ignored){} }
 void stopLocation(){stopHeading();if(locationStarted&&lm!=null)lm.removeUpdates(listener);locationStarted=false;}
 boolean fresh(Location l){if(l==null||l.isFromMockProvider())return false;long age=android.os.SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos();return age>=0&&age<=120_000_000_000L&&Double.isFinite(l.getLatitude())&&Double.isFinite(l.getLongitude())&&Math.abs(l.getLatitude())<=90&&Math.abs(l.getLongitude())<=180;}
 void onLocation(Location l){if(!fresh(l))return;if(fresh(last)&&l.getElapsedRealtimeNanos()<last.getElapsedRealtimeNanos())return;if(fresh(last)&&last.hasAccuracy()&&l.hasAccuracy()&&l.getAccuracy()>last.getAccuracy()*4&&l.getElapsedRealtimeNanos()-last.getElapsedRealtimeNanos()<30_000_000_000L)return;last=new Location(l);requestExtras();refresh();}
 final OnlineMap onlineRenderer=new OnlineMap();
 SatelliteReview satelliteReview;boolean satelliteReviewChecked;
 EarthView earthView;int mapImagerySource;
 static boolean annualSatellite(int mode){return mode==1||mode==SatelliteReview.MODE;}
 static boolean localSatellite(int mode,double lat,double lon){return mode==SatelliteReview.MODE||mode==1&&EarthView.jeddah(lat,lon);}
 static String localSatelliteKey(int mode,double lat,double lon,int zoom){return mode+":"+SatelliteReview.requestedKey(lat,lon,MapTile.presetCropSide(SatelliteReview.MODE,zoom));}
 static final class LoadedMap {final Bitmap pixels;final int source;LoadedMap(Bitmap pixels,int source){this.pixels=pixels;this.source=source;}}
 InputStream satelliteReviewAsset(String name)throws IOException{return getAssets().open(name);}
 SatelliteReview satelliteReview()throws IOException{
  if(!satelliteReviewChecked){satelliteReviewChecked=true;satelliteReview=new SatelliteReview(this::satelliteReviewAsset);}
  return satelliteReview;
 }
 void maybeOfferDefaultStreetMap(boolean networkReady){
  if(!networkReady||!hasLocation()||!yes("map",true)||pref.contains("mapMode")||mapConsent(0)||yes("defaultStreetMapAsked",false)||capturing||recordingVideo||recordingMotion||scanner.active||updateNotice!=null&&updateNotice.isShowing()||isFinishing()||isDestroyed())return;
  // Default selection does not imply consent to third-party requests around the user’s location.
  pref.edit().putBoolean("defaultStreetMapAsked",true).apply();
  appDialog().setTitle(t("Enable the default street map?","تفعيل خريطة الشوارع الافتراضية؟"))
   .setMessage(t("OpenFreeMap receives tile requests around your location. You can take photos without a map.","يتلقى OpenFreeMap طلبات مربعات حول موقعك. يمكنك التقاط الصور دون خريطة."))
   .setNegativeButton(t("Not now","ليس الآن"),null).setPositiveButton(t("Enable","تفعيل"),(dialog,button)->{
    if(!yes("map",true)||pref.contains("mapMode"))return;pref.edit().putBoolean(mapConsentKey(0),true).apply();clearMap();requestExtras();refresh();
   }).show();
 }
 // Zoom review builds never send or fetch map or address data.
 void requestExtras(){}
 LoadedMap loadMapWithSource(int mode,double lat,double lon,int zoom,int side,java.util.function.BooleanSupplier current)throws IOException{
  if(localSatellite(mode,lat,lon)&&current.getAsBoolean()){
   int baseSide=MapTile.presetCropSide(SatelliteReview.MODE,zoom);
   if(EarthView.jeddah(lat,lon)){
    if(earthView==null)earthView=new EarthView(this::satelliteReviewAsset);
    try{Bitmap precise=earthView.load(lat,lon,baseSide,current);if(precise!=null)return new LoadedMap(precise,EarthView.EARTH);}catch(IOException|RuntimeException ignored){}
   }
   if(!current.getAsBoolean())return null;
   try{Bitmap fallback=satelliteReview().load(lat,lon,baseSide,current);if(fallback!=null)return new LoadedMap(fallback,EarthView.SENTINEL);}catch(IOException|RuntimeException ignored){}
   if(mode==SatelliteReview.MODE)return null;
  }
  if(!current.getAsBoolean())return null;Bitmap legacy=loadOnlineMap(mode,lat,lon,zoom,side,current);return legacy==null?null:new LoadedMap(legacy,0);
 }
 Bitmap loadOnlineMap(int mode,double lat,double lon,int zoom,int side,java.util.function.BooleanSupplier current)throws IOException{
  if(!current.getAsBoolean())return null;
  if(mode==SatelliteReview.MODE){SatelliteReview local=satelliteReview();return local==null?null:local.load(lat,lon,side,current);}
  if(mode==0||mode==OnlineMap.RELIEF)return onlineRenderer.compose(mode,lat,lon,zoom,null,current);
  if(mode==2){Bitmap base=loadExistingMapAtPreset(lat,lon,1,zoom,side);try{return onlineRenderer.compose(mode,lat,lon,zoom,base,current);}finally{if(base!=null)base.recycle();}}
  return loadExistingMapAtPreset(lat,lon,mode,zoom,side);
 }
 String stampCoordinates(double lat,double lon,int format,boolean open){return open&&format==0?String.format(Locale.US,"%.6f, %.6f",lat,lon):Geo.coordinates(lat,lon,format);}
 volatile float headingDeg=Float.NaN; android.hardware.SensorManager sensors; android.hardware.SensorEventListener orientationListener;
 static String compassLabel(float deg){String[] names={"N","NE","E","SE","S","SW","W","NW"};int i=((int)Math.round(deg/45.0))%8;return names[i]+" "+Math.round(deg)+"\u00b0";}
 String photoDay(long time){return new java.text.SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date(time));}
 // Reserve after the camera returns JPEG bytes; the background save must not reserve again.
 void recordPhotoNumber(long time){pref.edit().putString("photoCountDay",photoDay(time)).putInt("photoCount",nextPhotoNo(time)).apply();}
 int nextPhotoNo(){return nextPhotoNo(stampTime());}
 int nextPhotoNo(long time){return photoDay(time).equals(str("photoCountDay",""))?pref.getInt("photoCount",0)+1:1;}
 void startHeading(){if(!page.equals("camera")||!yes("showCompass",true))return;if(sensors==null)sensors=(android.hardware.SensorManager)getSystemService(SENSOR_SERVICE);if(sensors==null||orientationListener!=null)return;android.hardware.Sensor sensor=sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ROTATION_VECTOR);if(sensor==null)return;orientationListener=new android.hardware.SensorEventListener(){public void onSensorChanged(android.hardware.SensorEvent e){try{float[] r=new float[9],remapped=new float[9],o=new float[3];android.hardware.SensorManager.getRotationMatrixFromVector(r,e.values);android.hardware.SensorManager.remapCoordinateSystem(r,android.hardware.SensorManager.AXIS_X,android.hardware.SensorManager.AXIS_Z,remapped);android.hardware.SensorManager.getOrientation(remapped,o);int rot=getWindowManager().getDefaultDisplay().getRotation();float deg=(float)Math.toDegrees(o[0]);if(rot==Surface.ROTATION_90)deg+=90;else if(rot==Surface.ROTATION_270)deg-=90;float next=(deg+360)%360;if(Math.round(next)!=Math.round(headingDeg)){headingDeg=next;if(stamp!=null)stamp.postInvalidateOnAnimation();}}catch(RuntimeException ignored){}}public void onAccuracyChanged(android.hardware.Sensor sn,int a){}};sensors.registerListener(orientationListener,sensor,android.hardware.SensorManager.SENSOR_DELAY_NORMAL);}
 void stopHeading(){headingDeg=Float.NaN;if(sensors!=null&&orientationListener!=null){sensors.unregisterListener(orientationListener);orientationListener=null;}}
 @Override public boolean onKeyDown(int code,KeyEvent event){if(page.equals("camera")&&!videoMode&&(code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN)){if(event.getRepeatCount()==0)toggleRecord();return true;}return super.onKeyDown(code,event);}
 int addressStyle(){return num("addressFormat",num("template",2)==2?4:0);}
 Stamp.Data data(long time){Stamp.Data d=new Stamp.Data();d.locale=locale;d.ar=rtl;d.dateFormat=num("dateFormat",0);d.timeFormat=num("timeFormat",0);d.time=time;d.date=yes("date",true);d.showAddress=yes("addr",true);d.showCoords=yes("coords",true);d.showNote=yes("noteEnabled",true);d.showMap=onlineMapEnabled();d.simple=num("template",2)==0;d.open=num("template",2)==2;d.openClock=d.open&&d.date?openClockTypeface():null;d.openAccent=accent("openAccent");d.detailedAccent=accent("detailedAccent");d.top=false;d.splitMedia=true;d.mapAtTop=num("cardpos",0)>0;d.mapCorner=occupiedMapCorner();d.square=num("edge",0)==1;d.asymmetric=num("edge",0)==2;d.opacity=num("opacity",64);d.font=num("fontsize",35);d.mapSize=num("size",67);d.corner=num("corner",Stamp.CORNER_AUTO);d.note=str("note","");d.clean=yes("clean",false);d.logo=yes("logo",false)?selectedLogo():null;d.logoOpacity=num("logoOpacity",100);d.logoSize=num("logoSize",100);d.brand=yes("brand",false)?brand:null;d.qr=yes("qr",false)&&fresh(last)?String.format(Locale.US,"https://maps.google.com/?q=%.5f,%.5f",last.getLatitude(),last.getLongitude()):null;d.mapMode=mapMode();d.streetReady=mapUsable(d.mapMode);d.tile=d.streetReady?map:null;d.imagerySource=d.streetReady?mapImagerySource:0;d.qrPercent=num("qrSize",Stamp.MIN_QR_PERCENT);
  d.tz=yes("showTimeZone",false);d.zone=TimeZone.getDefault();
  String proj=str("project","");if(yes("showProject",true)&&!proj.isEmpty())d.project=t("Project: ","المشروع: ")+proj;
  if(yes("showAltitude",true)&&fresh(last)&&last.hasAltitude())d.altitude=t("Altitude: ","الارتفاع: ")+String.format(Locale.US,"%.0f m",last.getAltitude());
  if(yes("showCompass",true)&&!Float.isNaN(headingDeg))d.compass=t("Facing: ","الاتجاه: ")+compassLabel(headingDeg);
  if(yes("showCounts",true)&&!videoMode)d.count=t("No. ","رقم ")+nextPhotoNo(time);
  if(fresh(last)){int format=num("format",0);d.coords=stampCoordinates(last.getLatitude(),last.getLongitude(),format,d.open);d.address=yes("onlineAddress",false)?(streetAddress==null?(addressStyle()==4?address:null):streetAddress.label(addressStyle())):null;}return d;}
 void refresh(){if(stamp!=null)stamp.invalidate();if(status==null)return;if(scanner.active&&allowed(Manifest.permission.CAMERA)){status.setText(scanner.overlay?t("App stamp on","ختم التطبيق شغال"):t("App stamp off","ختم التطبيق متوقف"));return;}if(!allowed(Manifest.permission.CAMERA))status.setText(t("Tap to allow camera and location","اضغط للسماح بالكاميرا والموقع"));else if(recordingMotion)status.setText(t("Capturing motion…","جارٍ التقاط الحركة…"));else if(camera==null&&experimentalWide==null)status.setText(t("Camera unavailable","الكاميرا غير متاحة"));else if(!hasLocation())status.setText(t("Zoom review · location off","مراجعة التقريب · الموقع معطل"));else if(!fresh(last))status.setText(t("Waiting for GPS. You can still take a photo.","بانتظار الموقع. يمكنك التقاط صورة."));else {boolean weak=!allowed(Manifest.permission.ACCESS_FINE_LOCATION)||!last.hasAccuracy()||last.getAccuracy()>50;String s=(weak?t("Approximate location","موقع تقريبي"):t("Location ready","الموقع متاح"))+(last.hasAccuracy()?String.format(Locale.US," · ±%.0f m",last.getAccuracy()):"");if(onlineMapEnabled()&&!mapUsable(mapMode()))s+=" · "+(mapMode()==OnlineMap.RELIEF&&!OnlineMap.reliefRegion(last.getLatitude(),last.getLongitude())?t("Outside Roads + Terrain coverage","خارج نطاق الطرق والتضاريس"):t("Map unavailable","الخريطة غير متاحة"));if(yes("addr",true)&&yes("onlineAddress",false)&&address==null&&streetAddress==null)s+=addressPending?t(" · Looking up address"," · جارٍ البحث عن العنوان"):t(" · Address unavailable"," · العنوان غير متاح");status.setText(s);} }
 void showMapCredits(){
  int mode=mapMode();
  LinearLayout sources=column();sources.setPadding(dp(16),dp(2),dp(16),dp(2));
  TextView body=text(annualSatellite(mode)?EarthView.CREDIT+"\n\n"+SatelliteReview.CREDIT+(mode==1?"\n\n"+MapTile.credit(mode):""):MapTile.credit(mode),12,GRAY);body.setPadding(0,dp(6),0,dp(10));sources.addView(body);
  String[][] rows=annualSatellite(mode)?(mode==1?new String[][]{{"Satellogic EarthView",EarthView.SOURCE},{"CC BY 4.0",EarthView.LICENSE},{"Copernicus Sentinel-2",SatelliteReview.SOURCE},{"EOxCloudless","https://cloudless.eox.at/documentation/faq"}}:new String[][]{{"Satellogic EarthView",EarthView.SOURCE},{"CC BY 4.0",EarthView.LICENSE},{"Copernicus Sentinel-2",SatelliteReview.SOURCE},{t("Quarterly mosaic source","مصدر الصور الفصلية"),SatelliteReview.MOSAICS}}):mode==3?new String[][]{{"OpenTopoMap","https://opentopomap.org/about"}}:mode==0?new String[][]{{"OpenFreeMap",OnlineMap.ROADS_URL},{"OpenStreetMap","https://www.openstreetmap.org/copyright"}}:new String[][]{{"OpenFreeMap",OnlineMap.ROADS_URL},{"OpenStreetMap","https://www.openstreetmap.org/copyright"},{mode==2?"EOxCloudless":"Terrain Tiles",mode==2?"https://cloudless.eox.at/documentation/faq":OnlineMap.DEM_URL}};
  for(String[] r:rows){
   View divider=new View(this);divider.setBackgroundColor(LINE);sources.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
   LinearLayout item=row();item.addView(text(r[0],14,BLUE),new LinearLayout.LayoutParams(0,-2,1));
   CameraIcon chevron=navChevron(false,BLUE);item.addView(chevron,dp(38),dp(46));
   sources.addView(item);item.setOnClickListener(w->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(r[1])));}catch(ActivityNotFoundException ex){toast(t("No app can open this link","لا يوجد تطبيق لفتح هذا الرابط"));}});
  }
  ScrollView scroll=new ScrollView(this);scroll.addView(sources);appDialog().setTitle(t("Map credits","مصادر الخريطة")).setView(scroll).setPositiveButton(t("Done","تم"),null).show();
 }
 long stampTime(){return System.currentTimeMillis();}
 boolean mainStillMode(){return !scanner.active&&!videoMode&&!motionMode;}
 static boolean mainExtraStampKey(String key){return key.equals("showAltitude")||key.equals("showCompass")||key.equals("showCounts")||key.equals("showTimeZone");}
 boolean mainStampExtra(String key){return yes("mainStill_"+key,false);}
 Stamp.Data photoStampData(long time){
  Stamp.Data d=data(time);
  if(mainStillMode()){
   // The supplied main-Photo defaults keep time/date, address, coordinates, project and note.
   // Explicit later switches may add other rows; saved settings for other modes are retained.
   if(!mainStampExtra("showAltitude"))d.altitude=null;
   if(!mainStampExtra("showCompass"))d.compass=null;
   if(!mainStampExtra("showCounts"))d.count=null;
   if(!mainStampExtra("showTimeZone"))d.tz=false;
  }
  if(viewfinder!=null&&viewfinder.getWidth()>0&&viewfinder.getHeight()>0){
   d.aspect=viewfinder.getWidth()/(float)viewfinder.getHeight();
   d.compactLandscape=compactLandscapeSetting()&&d.aspect>1f;d.preserveFullPhoto=preserveLandscapePhoto();
   if(!d.open){d.insetTop=topOverlapDp()*320f/viewfinder.getWidth();d.insetBottom=bottomOverlapDp()*320f/viewfinder.getWidth();}
  }
  return d;
 }
 void reserveStampPreviewSpace(Stamp.Data d,float s){
  if(shutterView==null||shutterView.getHeight()==0)return;
  d.insetBottom=Math.max(d.insetBottom,Math.max(0,viewfinder.getBottom()-shutterView.getTop()+dp(4))/s);
  if(!cameraWide()){
   int lowerEdge=modeMinTop()+modeStripHeight()+dp(9);
   if(flashBar!=null&&flashBar.getVisibility()==View.VISIBLE)lowerEdge=Math.max(lowerEdge,modeMinTop()+modeStripHeight()+dp(4)+flashBar.getHeight()+dp(7));
   float min=(lowerEdge-viewfinder.getTop())/s-12;
   d.insetTop=Math.max(d.insetTop,Math.max(0,min));
  }else if(d.top){
   d.insetTop=Math.max(d.insetTop,Math.max(0,modeMinTop()+dp(44+8)-viewfinder.getTop())/s);
   d.insetBottom+=dp(57)/s;
  }else d.insetTop=Math.max(d.insetTop,Math.max(0,(modeMinTop()+dp(57)-viewfinder.getTop())/s-12));
 }
 RectF previewStampLayout(Stamp.Data d,int w,int h){
  float left=0,right=w;
  if(!d.compactLandscape&&cameraWide()){
   left=Math.max(left,root.getPaddingLeft()+dp(73)-viewfinder.getLeft());
   right=Math.min(right,root.getWidth()-root.getPaddingRight()-dp(73)-viewfinder.getLeft());
   if(right-left<dp(124)){left=0;right=w;}
  }
  float scale=(right-left)/320f;
  if(videoMode&&w>h){scale=Math.min(scale,h/360f);if(d.ar)left=right-320*scale;d.insetTop=dp(72)/scale;d.insetBottom=dp(16)/scale;}
  if(!d.compactLandscape)reserveStampPreviewSpace(d,scale);
  return new RectF(left,0,left+320*scale,h);
 }
 Stamp.Data previewStampData(long time){
  // Only the live preview gets guidance. Capture and export use photoStampData directly.
  Stamp.Data d=photoStampData(time);d.livePreview=true;
  if(mainStillMode()&&!d.compactLandscape){
   if(yes("showProject",true)&&d.project==null)d.project=t("Project: Tap here to edit","المشروع: اضغط هنا لتعديل اسم المشروع");
   if(d.showNote&&(d.note==null||d.note.isEmpty()))d.note=t("Note: Tap here to edit","الملاحظة: اضغط هنا لتعديل الملاحظة");
  }else if(!d.compactLandscape&&d.showNote&&(d.note==null||d.note.isEmpty()))d.note=t("+ Add note","+ أضف ملاحظة");
  return d;
 }
 static final int EDIT_NOTE_ACTION=0x01020072,EDIT_PROJECT_ACTION=0x01020073;
 class StampView extends View {RectF noteBounds,projectBounds; int stampTarget; StampView(){super(MainActivity.this);setContentDescription(t("Focus camera","تركيز الكاميرا"));}protected void onDraw(Canvas c){super.onDraw(c);if(getWidth()>0&&getHeight()>0){
  Stamp.Data d=previewStampData(stampTime());
  VideoStampLayout current=videoMode?recordingStampLayout:null;
  RectF frame=current==null?previewStampLayout(d,getWidth(),getHeight()):current.apply(d,getWidth(),getHeight());
  float left=frame.left,s=frame.width()/320f;
  d.mediaFrameWidth=getWidth();Stamp.draw(c,frame,d);
  cameraStampBounds=stampInRoot(d.stampBounds,left,s);
  cameraStampTextBounds=stampInRoot(d.landscapeTextBounds,left,s);
  cameraStampMediaBounds=stampInRoot(d.landscapeMediaBounds,left,s);cameraTopMapBounds=d.mapAtTop?stampInRoot(d.mapBox,left,s):null;
  placeCameraControls();noteBounds=viewHit(d.noteRect,left,s);projectBounds=viewHit(d.projectRect,left,s);}}
  RectF stampInRoot(RectF bounds,float left,float scale){if(bounds==null)return null;float x=viewfinder.getLeft()+left,y=viewfinder.getTop();return new RectF(x+bounds.left*scale,y+bounds.top*scale,x+bounds.right*scale,y+bounds.bottom*scale);}
  RectF viewHit(RectF r,float left,float scale){return r==null?null:new RectF(left+r.left*scale,r.top*scale,left+r.right*scale,r.bottom*scale);}
  boolean canRenameProject(){return projectBounds!=null&&!recordingVideo&&!recordingMotion&&!capturing;}
  @Override public boolean onTouchEvent(MotionEvent e){
   float x=e.getX(),y=e.getY();int action=e.getActionMasked();
   if(action==MotionEvent.ACTION_DOWN)stampTarget=canRenameProject()&&projectBounds.contains(x,y)?EDIT_PROJECT_ACTION:noteBounds!=null&&noteBounds.contains(x,y)?EDIT_NOTE_ACTION:0;
   if(stampTarget==0)return super.onTouchEvent(e);
   if(action==MotionEvent.ACTION_UP){int target=stampTarget;stampTarget=0;if(target==EDIT_PROJECT_ACTION&&canRenameProject()&&projectBounds.contains(x,y))editProject();else if(target==EDIT_NOTE_ACTION&&noteBounds!=null&&noteBounds.contains(x,y))editNote();}
   else if(action==MotionEvent.ACTION_CANCEL)stampTarget=0;return true;
  }
  @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(info);if(noteBounds!=null)info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(EDIT_NOTE_ACTION,t("Edit note","تعديل الملاحظة")));if(canRenameProject())info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(EDIT_PROJECT_ACTION,t("Change project name","تغيير اسم المشروع")));}
  @Override public boolean performAccessibilityAction(int action,Bundle args){if(action==EDIT_NOTE_ACTION&&noteBounds!=null){editNote();return true;}if(action==EDIT_PROJECT_ACTION&&canRenameProject()){editProject();return true;}return super.performAccessibilityAction(action,args);}
 }
 static final int STAMP_SAMPLE_BG=0xffa4c1d8;
 final class StampSample extends View{
  StampSample(Context c){super(c);setContentDescription(t("Stamp preview","معاينة الختم"));}
  @Override protected void onDraw(Canvas c){
   c.drawColor(STAMP_SAMPLE_BG);Stamp.Data d=data(1797151320000L);d.logo=null;d.note=t("Example site note","ملاحظة تجريبية");d.address=t("Example site","موقع تجريبي");d.coords=stampCoordinates(24.1234,46.1234,num("format",0),d.open);d.streetReady=false;Stamp.draw(c,new RectF(0,0,getWidth(),getHeight()),d);
  }
 }
 static final int[] STAMP_ACCENTS={Stamp.BLUE,0xfff3f6fa,0xff1e2832,0xffefb357,0xff62c3aa,0xffe76c73};
 int paletteIndex(String key,int[] colors){return Math.max(0,Math.min(colors.length-1,num(key,0)));}
 int paletteColor(String key,int[] colors){return colors[paletteIndex(key,colors)];}
 int accent(String key){return paletteColor(key,STAMP_ACCENTS);}
 void stampAccentSetting(LinearLayout content,boolean open){
  String[] names={t("Blue (default)","أزرق (افتراضي)"),t("White","أبيض"),t("Charcoal","فحمي"),t("Amber","ذهبي"),t("Mint","نعناعي"),t("Coral","مرجاني")};
  stampColorSetting(content,open?"openAccent":"detailedAccent",open?t("Clock divider color","لون الخط بجانب الساعة"):t("Card side line color","لون الخط الجانبي للبطاقة"),STAMP_ACCENTS,names);
 }
 void stampColorSetting(LinearLayout content,String key,String title,int[] colors,String[] names){
  LinearLayout card=card(content);section(card,title);LinearLayout swatches=row();int cur=paletteIndex(key,colors);
  for(int j=0;j<names.length;j++){final int k=j;TextView chip=action(j==cur?"✓":"",()->{put(key,k);show("template");});chip.setContentDescription(names[j]);chip.setTooltipText(names[j]);chip.setSelected(j==cur);boolean light=Color.luminance(colors[j])>.44f;chip.setTextColor(light?INK:Color.WHITE);android.graphics.drawable.GradientDrawable fill=shape(colors[j],16);fill.setStroke(dp(j==cur?2:1),light?0xff9bacc0:0x6617293a);chip.setBackground(fill);LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(44),1);cell.setMargins(dp(2),dp(3),dp(2),dp(5));swatches.addView(chip,cell);}
  card.addView(swatches);hint(card,names[cur]);if(key.equals("detailedAccent"))hint(card,t("The card background follows the side line color.","تتبع خلفية البطاقة لون الخط الجانبي."));
 }
 void mapZoomSettings(LinearLayout content){
  line(content);TextView label=rowLabel(t("Map zoom","تكبير الخريطة"));styleArabicUi(label,true);content.addView(label);
  boolean enabled=onlineMapEnabled();int initial=mapZoomPreset();int[] values={1,0};String[] levels={t("Default","افتراضي"),t("Wider","أوسع")};LinearLayout segments=row();segments.setPadding(dp(11),0,dp(11),0);content.addView(segments);
  for(int i=0;i<levels.length;i++){
   final int index=values[i];boolean chosen=index==initial;TextView button=action(levels[i],()->{if(index!=initial){put("mapZoom",index);clearMap();show("maps");}});styleArabicUi(button,true);button.setTextColor(chosen?Color.WHITE:0xff245689);button.setSelected(chosen);button.setEnabled(enabled);button.setAlpha(enabled?1:.55f);button.setBackground(chosen?shape(0xff245689,12):settingsCard(false));LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,dp(48),1);slot.setMarginStart(dp(2));slot.setMarginEnd(dp(2));segments.addView(button,slot);
  }
  hint(content,t("Changes the area shown around your location, without changing the map size on the photo.","يغيّر نطاق المنطقة المعروضة حول موقعك دون تغيير حجم الخريطة في الصورة."));
  if(!enabled||mapMode()==SatelliteReview.MODE)return;
  FrameLayout examples=new FrameLayout(this);content.addView(examples,new LinearLayout.LayoutParams(-1,dp(139)));
  View example=new View(this){@Override protected void onDraw(Canvas c){
   Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);c.drawColor(0xffe6eadf);c.save();float width=getWidth(),height=getHeight();c.translate(width/2,height/2);float z=(initial==0?.73f:1f)*width/220f;c.scale(z,z);
   p.setColor(0xffb4d4af);c.drawRoundRect(-146,-60,-39,29,8,8,p);c.drawRoundRect(58,20,145,73,6,6,p);
   p.setColor(0xffc9d7d8);for(int i=-2;i<=2;i++)for(int j=-1;j<=1;j++){if((i<-1&&j<=0)||(i>0&&j>=0))continue;c.drawRoundRect(i*45-10,j*33-8,i*45+14,j*33+8,3,3,p);}
   p.setColor(0xfffdfcf9);p.setStrokeWidth(7);for(int y=-110;y<=110;y+=31)c.drawLine(-200,y+36,200,y-29,p);for(int x=-135;x<=135;x+=42)c.drawLine(x-50,-130,x+52,130,p);
   p.setColor(0xfff0c77d);p.setStrokeWidth(9);c.drawLine(-140,71,160,-4,p);c.restore();
   p.setColor(0xffbb3841);float x=width/2,y=height/2;Path pin=new Path();pin.moveTo(x-dp(8),y-dp(6));pin.lineTo(x,y+dp(7));pin.lineTo(x+dp(8),y-dp(6));pin.close();c.drawPath(pin,p);c.drawCircle(x,y-dp(6),dp(8),p);p.setColor(Color.WHITE);c.drawCircle(x,y-dp(6),dp(3),p);
  }};example.setBackground(shape(0xffe6eadf,10));example.setClipToOutline(true);example.setContentDescription(t("Illustrated example, not your location","مثال توضيحي لا يعرض موقعك"));examples.addView(example,frame(139,139,Gravity.CENTER));
  TextView demo=text(t("Illustrated example","مثال توضيحي"),12,GRAY);demo.setGravity(Gravity.CENTER);demo.setPadding(0,0,0,dp(7));content.addView(demo,-1,dp(28));
 }
 void stampPositionSettings(LinearLayout content,String page){
  boolean linked=page.equals("template");section(content,t("Data card","بطاقة البيانات"));LinearLayout settings=card(content);
  if(num("template",2)!=2){slider(settings,t("Card opacity","عتامة البطاقة"),"opacity",64);String[] edges={t("Rounded","مستديرة"),t("Square","مربّعة"),t("Two rounded corners","زاويتان مستديرتان")};choices(settings,t("Card corners","حواف البطاقة"),"",edges,num("edge",0),i->{put("edge",i);show(page);});}
  else if(!linked)hint(settings,t("The open stamp has no card background. Opacity and corners apply to the other templates.","الختم المفتوح بلا خلفية للبطاقة. تنطبق العتامة والحواف على القوالب الأخرى."));
 }
 void downloadProgressCard(LinearLayout content){
  LinearLayout panel=card(content);panel.setPadding(dp(16),dp(16),dp(16),dp(12));
  LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);CameraIcon mark=new CameraIcon(this,"updates");mark.tint=0xff245689;mark.setBackground(shape(0xffebf3fe,12));mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);top.addView(mark,dp(40),dp(40));
  String title=downloadState==0?t("Downloading update","جارٍ تنزيل التحديث"):downloadState==1?t("Verifying update","جارٍ التحقق من التحديث"):downloadState==3?t("Waiting for Android","بانتظار أندرويد"):downloadState==4?t("Update could not be downloaded or verified","تعذر تنزيل التحديث أو التحقق منه"):t("Update ready to install","التحديث جاهز للتثبيت");
  LinearLayout titleStack=column();TextView head=text(title,16,downloadState==4?0xff9d3335:INK);styleArabicUi(head,true);head.setAccessibilityHeading(true);titleStack.addView(head);
  if(!downloadTag.isEmpty()){TextView ver=text(downloadTag,12,0xff245689);ver.setTextDirection(View.TEXT_DIRECTION_LTR);ver.setContentDescription(t("Version ","الإصدار ")+downloadTag);titleStack.addView(ver);}
  LinearLayout.LayoutParams ti=new LinearLayout.LayoutParams(0,-2,1);ti.setMarginStart(dp(11));top.addView(titleStack,ti);
  if(downloadState==0){updateStatus=text(String.format(locale,"%d%%",downloadPct),22,0xff245689);updateStatus.setTypeface(Typeface.DEFAULT,Typeface.BOLD);updateStatus.setTextDirection(View.TEXT_DIRECTION_LTR);top.addView(updateStatus,-2,-2);}panel.addView(top,-1,-2);
  if(downloadState==0||downloadState==1){
   ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(downloadPct);bar.setIndeterminate(downloadState==1);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff245689));bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(0xff245689));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffdfebf8));if(downloadState==0)updateProgress=bar;
   LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(11));bp.topMargin=dp(14);panel.addView(bar,bp);
  }
  if(downloadState!=4){String message=downloadState==0?t("Android opens the installation prompt after the download is verified.","يفتح أندرويد نافذة التثبيت بعد التحقق من التنزيل."):downloadState==1?t("Checking the downloaded file before opening Android.","جارٍ فحص الملف المُنزّل قبل فتح أندرويد."):downloadState==3?t("Confirm or cancel in Android's installation window.","أكّد أو ألغِ من نافذة التثبيت في أندرويد."):t("Android still asks for your confirmation.","أندرويد هيطلب تأكيدك قبل التثبيت.");TextView detail=text(message,13,GRAY);styleArabicUi(detail,false);LinearLayout.LayoutParams dpn=new LinearLayout.LayoutParams(-1,-2);dpn.topMargin=dp(12);panel.addView(detail,dpn);}
  LinearLayout controls=row();controls.setGravity(Gravity.END);LinearLayout.LayoutParams rowSpace=new LinearLayout.LayoutParams(-1,-2);rowSpace.topMargin=dp(9);if(downloadState!=3)panel.addView(controls,rowSpace);
  if(downloadState==0||downloadState==1)updateProgressAction(controls,t("Cancel download","إلغاء التنزيل"),false,this::clearUpdate);
  if(downloadState==2){updateProgressAction(controls,t("Discard","حذف الملف"),false,this::clearUpdate);updateProgressAction(controls,t("Install update","تثبيت التحديث"),true,this::installUpdate);}
  if(downloadState==4){updateProgressAction(controls,t("Dismiss","إغلاق"),false,this::clearUpdate);updateProgressAction(controls,t("Retry download","إعادة التنزيل"),true,()->beginUpdate(downloading));}
 }
 void updateProgressAction(LinearLayout row,String label,boolean primary,Runnable onClick){TextView button=action(label,onClick);styleArabicUi(button,true);button.setTextSize(13);button.setTextColor(primary?Color.WHITE:0xff245689);button.setBackground(primary?shape(0xff245689,13):settingsCard(false));LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(-2,dp(48));slot.setMarginStart(dp(6));row.addView(button,slot);}
 void settingsScreen(String which){LinearLayout all=column();root.addView(all,new FrameLayout.LayoutParams(-1,-1));LinearLayout head=row();head.setBackgroundColor(BG);CameraIcon back=navChevron(true,0xff245689);back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);back.setFocusable(true);back.setContentDescription(t("Back","رجوع"));back.setOnClickListener(w->onBackPressed());head.addView(back,dp(54),dp(58));TextView title=text(which.equals("content")?t("Stamp content","محتوى الختم"):which.equals("appearance")?t("Data card","بطاقة البيانات"):which.equals("logos")?t("Photo logos","شعارات الصورة"):which.equals("logoTouchup")?t("Logo cleanup","تنظيف الشعار"):which.equals("maps")?t("Online map","الخريطة عبر الإنترنت"):which.equals("advanced")?t("Advanced","متقدم"):which.equals("template")?t("Stamp template","قالب الختم"):which.equals("updates")?t("App updates","تحديثات التطبيق"):which.equals("about")?t("About","حول"):t("Settings","الإعدادات"),21,INK);styleArabicUi(title,true);title.setPaddingRelative(dp(2),0,dp(12),0);head.addView(title,new LinearLayout.LayoutParams(0,dp(58),1));all.addView(head);
  ScrollView scroll=new ScrollView(this);all.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));LinearLayout content=column();content.setPadding(dp(14),dp(4),dp(14),dp(24));scroll.addView(content);
  if(which.equals("settings")){
   section(content,t("Photo stamp","ختم الصورة"));LinearLayout card=card(content);
   navIcon(card,"layers",t("Stamp template","قالب الختم"),()->show("template"));navIcon(card,"note",t("Stamp content","محتوى الختم"),()->show("content"));navIcon(card,"camera",t("Photo logos","شعارات الصورة"),()->show("logos"));
   section(content,t("Application","التطبيق"));card=card(content);languageRow(card);navIcon(card,"settings",t("Advanced","متقدم"),()->show("advanced"));navIcon(card,"info",t("About","حول"),()->show("about"));
  }else if(which.equals("updates")){
   section(content,t("Update settings","إعدادات التحديث"));LinearLayout updates=card(content);
   toggle(updates,t("Check automatically","البحث تلقائيًا عن التحديثات"),"autoCheckUpdates",true);
   toggle(updates,t("Include test builds","تضمين النسخ التجريبية"),"testUpdates",false);
   TextView hint=text(t("Stable releases only unless test builds are enabled. Android asks before installing an update.","الإصدارات المستقرة فقط ما لم تفعّل النسخ التجريبية. يطلب أندرويد تأكيدك قبل تثبيت التحديث."),13,GRAY);hint.setPadding(dp(12),dp(8),dp(12),dp(12));updates.addView(hint,new LinearLayout.LayoutParams(-1,-2));
   nav(updates,t("Check for updates now","البحث عن تحديث الآن"),()->checkUpdates(true));
   if(downloadState>=0)downloadProgressCard(content);
  }else if(which.equals("advanced")){
   section(content,t("Saving","الحفظ"));toggle(card(content),t("Keep an unstamped original","الاحتفاظ بالصورة الأصلية"),"clean",false);hint(content,t("Saves a separate Original file. The camera thumbnail opens the stamped copy.","يحفظ ملفًا أصليًا منفصلًا دون ختم. تفتح الصورة المصغّرة في الكاميرا النسخة المختومة."));
   section(content,t("Stamp details","تفاصيل الختم"));slider(card(content),t("Font size","حجم الخط"),"fontsize",35);
   section(content,t("Coordinate format","صيغة الإحداثيات"));String[] names={t("Decimal degrees","درجات عشرية"),t("Degrees and decimal minutes","درجات ودقائق عشرية"),t("Degrees, minutes and seconds","درجات ودقائق وثوانٍ")};radioCards(content,names,new String[]{stampCoordinates(24.1234,46.1234,0,num("template",2)==2),Geo.coordinates(24.1234,46.1234,1),Geo.coordinates(24.1234,46.1234,2)},"format",0,which);
   section(content,t("Photo shape","شكل الصورة"));LinearLayout shape=card(content);String[] aspects={t("16:9 wide","16:9 عريضة"),t("4:3","4:3"),t("1:1 square","1:1 مربعة"),t("Full screen","ملء الشاشة")};
   navIcon(shape,"photos",t("Photo size","حجم الصورة")+"\n"+aspects[Math.max(0,Math.min(3,pref.getInt("photoAspect",0)))],()->appDialog().setTitle(t("Photo size","حجم الصورة")).setSingleChoiceItems(aspects,pref.getInt("photoAspect",0),(dlg,pick)->{dlg.dismiss();put("photoAspect",pick);show("advanced");}).setNegativeButton(t("Cancel","إلغاء"),null).show());
   section(content,t("Camera lenses","عدسات الكاميرا"));hint(content,lensReport());
   section(content,t("Camera2 diagnostics","فحص عدسات Camera2"));hint(content,Camera2Info.report((android.hardware.camera2.CameraManager)getSystemService(CAMERA_SERVICE),rtl));
   section(content,t("Address lookup","البحث عن العنوان"));toggle(card(content),t("Look up the address online","البحث عن العنوان عبر الإنترنت"),"onlineAddress",false);hint(content,t("Address lookup sends your location to your Android address provider. If no street name is available in the selected language, only coordinates are shown.","يُرسل البحث عن العنوان موقعك إلى مزوّد العناوين في أندرويد. إذا لم يتوفر اسم الشارع باللغة المختارة، تظهر الإحداثيات فقط."));
  }else if(which.equals("content")) {
   LinearLayout card=card(content);toggle(card,t("Date and time","التاريخ والوقت"),"date",true);toggle(card,t("Address","العنوان"),"addr",true);toggle(card,t("Coordinates","الإحداثيات"),"coords",true);toggle(card,t("Freeform note","ملاحظة حرة"),"noteEnabled",true);stampEditorRow(card,t("Note","الملاحظة"),"",t("Tap here to edit the note","اضغط هنا لتعديل الملاحظة"),this::editNote);
   toggle(card,t("Show project name","إظهار اسم المشروع"),"showProject",true);stampEditorRow(card,t("Project name","اسم المشروع"),str("project",""),t("Tap here to edit the project name","اضغط هنا لتعديل اسم المشروع"),this::editProject);
   section(content,t("Address format","صيغة العنوان"));LinearLayout addr=card(content);String[] af={t("Street name","اسم الشارع"),t("Neighborhood and street","الحي واسم الشارع"),t("Road code and street","رمز الطريق واسم الشارع"),t("City, neighborhood and street","المدينة والحي واسم الشارع"),t("Full address","العنوان الكامل")};choices(addr,t("Address format","صيغة العنوان"),"",af,addressStyle(),j->{put("addressFormat",j);show("content");});
   hint(addr,t("Address format changes how an address is written. Online address lookup is needed to get one; coordinates can still be stamped without it.","صيغة العنوان تحدد طريقة كتابته. للحصول على عنوان يلزم البحث عبر الإنترنت؛ يمكن ختم الإحداثيات بدونه."));
   if(!yes("onlineAddress",false)){navIcon(addr,"map",t("Enable street lookup","تفعيل البحث عن اسم الشارع"),()->appDialog().setTitle(t("Enable street lookup?","تفعيل البحث عن اسم الشارع؟")).setMessage(t("Your location is sent to your Android address provider. If no street is found, only coordinates are shown.","يُرسل موقعك إلى مزوّد العناوين في أندرويد. عند تعذّر معرفة الشارع، تظهر الإحداثيات فقط.")).setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Enable","تفعيل"),(d,w)->{put("onlineAddress",true);show("content");}).show());}
   section(content,t("Stamp fields","خانات الختم"));LinearLayout extra=card(content);toggle(extra,t("Altitude","الارتفاع"),"showAltitude",true);toggle(extra,t("Compass direction","اتجاه البوصلة"),"showCompass",true);toggle(extra,t("Photo counter","عداد الصور"),"showCounts",true);toggle(extra,t("Time zone name","اسم المنطقة الزمنية"),"showTimeZone",false);
   section(content,t("Date and time formats","صيغة التاريخ والوقت"));LinearLayout date=card(content);String[] df={t("Written date","تاريخ مكتوب"),"DD/MM/YYYY","YYYY-MM-DD","MM/DD/YYYY"};String[] tf={t("24-hour","٢٤ ساعة"),t("12-hour","١٢ ساعة"),t("24-hour with seconds","٢٤ ساعة مع الثواني")};choices(date,t("Date format","صيغة التاريخ"),"",df,num("dateFormat",0),j->{put("dateFormat",j);show("content");});choices(date,t("Time format","صيغة الوقت"),"",tf,num("timeFormat",0),j->{put("timeFormat",j);show("content");});section(content,t("QR code","رمز QR"));LinearLayout qrc=card(content);toggle(qrc,t("Location QR code","رمز QR للموقع"),"qr",false);qrSizeSettings(qrc);hint(content,t("Adds a QR code to the stamp that opens the photo's location in a maps app when scanned. Taking the photo works without internet.","يضيف رمز QR على الصورة، ومسحه يفتح موقعها في تطبيق الخرائط. لا يحتاج التقاط الصورة إلى إنترنت."));
  }else if(which.equals("template")){
   String[] names={t("Compact","بسيط"),t("Detailed","تفصيلي"),t("Open stamp","ختم مفتوح")};radioCards(content,names,new String[]{t("A compact dark stamp","ختم داكن ومختصر"),t("Address, coordinates and map with a note","العنوان والإحداثيات والخريطة مع ملاحظة"),t("Large time and date directly on the photo","وقت كبير وتاريخ على الصورة دون بطاقة")},"template",2,which);
   stampPositionSettings(content,"template");if(num("template",2)!=0)stampAccentSetting(content,num("template",2)==2);
   StampSample sample=new StampSample(this);content.addView(sample,new LinearLayout.LayoutParams(-1,dp(240)));
  }else if(which.equals("logoTouchup")){
   logoTouchupScreen(content);
  }else if(which.equals("logos")){
   section(content,t("App photo watermark","شعار التطبيق على الصورة"));toggle(card(content),t("Show app watermark","إظهار شعار التطبيق"),"brand",false);
   section(content,t("Custom photo logo","الشعار الخاص على الصورة"));LinearLayout card=card(content);toggle(card,t("Show custom logo","إظهار الشعار الخاص"),"logo",false);nav(card,t("Import logo image","استيراد صورة الشعار"),this::pickLogo);customOpacity(card);customSize(card);toggle(card,t("Remove solid background","تفريغ الخلفية الموحدة"),"logoCutout",false);hint(card,t("Works on solid-color backgrounds. The imported original is kept.","يعمل مع الخلفيات بلون موحّد. تُحفظ صورة الشعار الأصلية."));
   String[] corners={t("Top left","أعلى اليسار"),t("Top right","أعلى اليمين"),t("Bottom left","أسفل اليسار"),t("Bottom right","أسفل اليمين"),t("Automatic (default)","تلقائي (افتراضي)")};customLogoPositionRow(card,corners);if(custom!=null){logoPreview=new ImageView(this);logoPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);logoPreview.setBackgroundColor(0xffdfe7ef);card.addView(logoPreview,-1,dp(74));updateLogoPreview();nav(card,t("Touch up logo background","تنظيف خلفية الشعار"),this::openLogoTouchup);}
   hint(content,t("The map’s corner is unavailable. A saved corner returns when that space is free. A bottom logo clears the data stamp.","مكان الخريطة غير متاح للشعار. يرجع موضعك المحفوظ لما الركن يفضى. الشعار السفلي يبقى فوق ختم البيانات."));
  }else if(which.equals("appearance")){
   stampPositionSettings(content,"appearance");
  }else if(which.equals("maps")){
   section(content,t("Online mini-map","الخريطة المصغرة عبر الإنترنت"));LinearLayout card=card(content);
   String[] modes={t("Streets","شوارع"),t("Satellite","أقمار صناعية"),t("Hybrid","مختلطة"),t("Terrain","تضاريس"),t("Roads + Terrain","طرق وتضاريس"),t("Satellite 2022 / 2026 (test)","أقمار ٢٠٢٢ / ٢٠٢٦ (تجربة)")};
   boolean selected=yes("map",true);
   String current=onlineMapEnabled()?modes[mapMode()]:selected?modes[mapMode()]+" · "+t("Permission needed","تحتاج إذنًا"):t("Off","متوقفة");
   navIcon(card,"map",t("Map type","نوع الخريطة")+"\n"+current,()->mapPickerDialog().setTitle(t("Map type","نوع الخريطة")).setSingleChoiceItems(new String[]{t("Off","متوقفة"),modes[0],modes[1],modes[2],modes[3],modes[4],modes[5]},selected?mapMode()+1:0,(dlg,pick)->{
    dlg.dismiss();if(pick==0){put("map",false);clearMap();show("maps");return;}int mode=pick-1;
    if(mapConsent(mode)){setOnlineMode(mode);return;}
    if(mode==SatelliteReview.MODE){appDialog().setTitle(t("Try Satellite 2022 / 2026?","تجربة أقمار ٢٠٢٢ / ٢٠٢٦؟"))
     .setMessage(t("In Jeddah, 1 m imagery from 2022 is used when it covers the entire inset. Otherwise the app uses 10 m imagery from 2026 where available. Other test areas are Riyadh, Dammam and Aswan. No map requests are sent. If neither source covers the full inset, the photo or video saves without it.","تُعرض في جدة صور عام ٢٠٢٢ بدقة متر واحد إذا غطّت الخريطة المصغّرة كاملة. وإلا فتُعرض صور عام ٢٠٢٦ بدقة ١٠ أمتار حيث تتوفر. وتشمل التجربة أيضًا مناطق من الرياض والدمام وأسوان. لا يُرسل هذا الخيار طلبات خرائط. إذا لم يغطِّ أي مصدر الخريطة كاملة، تُحفظ الصورة أو الفيديو دون خريطة."))
     .setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Enable test","تفعيل التجربة"),(d,w)->{put(SatelliteReview.CONSENT,true);setOnlineMode(mode);}).show();return;}
    String message=mode==0?t("OpenFreeMap receives tile requests around your location.","يتلقى OpenFreeMap طلبات مربعات حول موقعك."):mode==2?t("EOX and OpenFreeMap receive tile requests around your location. The satellite layer is from 2016, not live.","يتلقى EOX وOpenFreeMap طلبات مربعات حول موقعك. صورة القمر الصناعي من ٢٠١٦ وليست حية."):mode==OnlineMap.RELIEF?t("OpenFreeMap and AWS Terrain Tiles receive tile requests around your location, not the photo or exact GPS coordinates.","يتلقى OpenFreeMap وAWS Terrain Tiles طلبات مربعات حول موقعك، دون الصورة أو إحداثيات GPS الدقيقة."):mode==3?t("OpenTopoMap receives map tile requests covering your location. The map material is CC BY-SA.","يتلقى OpenTopoMap طلبات مربعات تغطي موقعك. مواد الخريطة بترخيص CC BY-SA."):t("In Jeddah, complete 2022 or 2026 imagery is used first. Otherwise EOX receives map tile requests around your location and shows 2016 imagery. None of these images is live.","تُستخدم في جدة أولًا صور عام ٢٠٢٢ أو ٢٠٢٦ عند توفر تغطية كاملة. وإلا يتلقى EOX طلبات خرائط حول موقعك ويعرض صور عام ٢٠١٦. ولا تُعرض الصور مباشرة.");
    appDialog().setTitle(t("Enable online map?","تفعيل الخريطة عبر الإنترنت؟")).setMessage(message).setNegativeButton(t("Cancel","إلغاء"),null).setPositiveButton(t("Enable","تفعيل"),(d,w)->{put(mapConsentKey(mode),true);setOnlineMode(mode);}).show();
   }).setNegativeButton(t("Cancel","إلغاء"),null).show());
   if(mapMode()==SatelliteReview.MODE&&onlineMapEnabled())hint(content,t("Jeddah: 2022 at 1 m where the whole inset is covered, otherwise 2026 at 10 m where available. The Riyadh, Dammam and Aswan test areas use 2026 imagery.","جدة: صور عام ٢٠٢٢ بدقة متر واحد عند اكتمال التغطية، وإلا فصور عام ٢٠٢٦ بدقة ١٠ أمتار حيث تتوفر. تستخدم مناطق التجربة في الرياض والدمام وأسوان صور عام ٢٠٢٦."));
   String[] positions={t("Bottom right",num("template",2)!=0?"أسفل اليسار":"أسفل اليمين"),t("Top right","أعلى اليمين"),t("Top left","أعلى اليسار")};int position=Math.max(0,Math.min(positions.length-1,num("cardpos",0)));String positionTitle=t("Map position","موضع الخريطة");nav(card,positionTitle+"\n"+positions[position],()->mapPickerDialog().setTitle(positionTitle).setSingleChoiceItems(positions,position,(dialog,pick)->{dialog.dismiss();put("cardpos",pick);show("maps");}).setNegativeButton(t("Cancel","إلغاء"),null).show());
   slider(card,t("Map size","حجم الخريطة"),"size",67);mapZoomSettings(card);navIcon(card,"map",t("Map credits","مصادر الخريطة"),this::showMapCredits);
   if(selected&&!onlineMapEnabled())hint(content,t("Enable the selected map to show it on your photos.","فعّل الخريطة المحددة لعرضها على صورك."));
   hint(content,t("All map types need internet. If unavailable, photos and video still save without a map. Roads + Terrain covers the Saudi Arabia and Egypt region in this release and is a relief map, not a satellite image.","تتطلب جميع أنواع الخرائط اتصالًا بالإنترنت. عند تعذّر عرض الخريطة، تُحفظ الصور ومقاطع الفيديو دونها. يغطي خيار الطرق والتضاريس السعودية ومصر في هذا الإصدار، ويعرض الارتفاعات لا صور الأقمار الصناعية."));
   if(mapMode()==1&&onlineMapEnabled())hint(content,t("In Jeddah, Satellite prefers 2022 (1 m) over 2026 (10 m) when the full inset is covered. Otherwise it shows 2016 EOxCloudless where available. Imagery is not live.","يعرض خيار الأقمار الصناعية في جدة صور عام ٢٠٢٢ بدقة متر واحد قبل صور عام ٢٠٢٦ بدقة ١٠ أمتار، شرط اكتمال التغطية. وإلا فيعرض صور EOxCloudless لعام ٢٠١٦ حيث تتوفر. الصور ليست مباشرة."));
  }else{
   section(content,t("GPS Camera Zoom Review","مراجعة تقريب كاميرا GPS"));
   hint(content,t("Review build. Online maps, location access and automatic updates are disabled.","نسخة للمراجعة. الخرائط عبر الإنترنت والوصول إلى الموقع والتحديثات التلقائية معطلة."));
  }
 }
 int occupiedMapCorner(){
  if(!onlineMapEnabled()||num("template",2)==0)return -1;
  return num("cardpos",0)==2?0:num("cardpos",0)==1?1:rtl&&num("template",2)!=0?2:3;
 }
 void customLogoPositionRow(LinearLayout card,String[] names){
  int selected=num("corner",Stamp.CORNER_AUTO),blocked=occupiedMapCorner();
  if(selected<0||selected>Stamp.CORNER_AUTO)selected=Stamp.CORNER_AUTO;
  int active=selected==blocked?selected^1:selected;
  String label=t("Logo position","موضع الشعار");line(card);LinearLayout item=row();TextView title=rowLabel(label);item.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView value=text(names[active],13,0xff5b6b7c);value.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);item.addView(value,new LinearLayout.LayoutParams(-2,dp(48)));item.addView(navChevron(false,BLUE),dp(35),dp(48));
  card.addView(item);item.setFocusable(true);item.setOnClickListener(v->{
   ArrayAdapter<String> choices=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_single_choice,names){
    @Override public boolean areAllItemsEnabled(){return blocked<0;}
    @Override public boolean isEnabled(int position){return position!=blocked;}
    @Override public View getView(int position,View old,ViewGroup parent){
     CheckedTextView row=(CheckedTextView)super.getView(position,old,parent);row.setEnabled(isEnabled(position));styleArabicUi(row,false);row.setMinHeight(dp(49));row.setTextColor(isEnabled(position)?INK:GRAY);
     row.setCheckMarkTintList(android.content.res.ColorStateList.valueOf(isEnabled(position)?0xff245689:LINE));
     row.setText(isEnabled(position)?names[position]:names[position]+" · "+t("Occupied by map","مكان الخريطة"));return row;
    }
   };
   appDialog().setTitle(label).setSingleChoiceItems(choices,active,(dialog,pick)->{if(!choices.isEnabled(pick))return;dialog.dismiss();put("corner",pick);show("logos");}).setNegativeButton(t("Cancel","إلغاء"),null).show();
  });
 }
 int mapMode(){int m=num("mapMode",0);return m==SatelliteReview.MODE&&mapConsent(m)?m:Math.max(0,Math.min(OnlineMap.RELIEF,m));}
 boolean streetConsent(){return yes("streetConsent",false)||num("style",0)==1;}
 boolean onlineMapEnabled(){return false;}
 static String mapConsentKey(int mode){return mode==SatelliteReview.MODE?SatelliteReview.CONSENT:mode==0?"openFreeMapStreetConsent":mode==2?"openFreeMapHybridConsent":mode==OnlineMap.RELIEF?"roadReliefConsent":mode==3?"terrainConsent":"imageryConsent";}
 boolean mapConsent(int mode){return yes(mapConsentKey(mode),false);}
 void watchMapNetwork(){}
 void unwatchMapNetwork(){}
 boolean mapNetwork(){return false;}
 boolean mapUsable(int mode){
  return onlineMapEnabled()&&map!=null&&fresh(last)&&mapKey.startsWith(mode+":")&&mapNetwork()&&
   (!(localSatellite(mode,last.getLatitude(),last.getLongitude())||annualSatellite(mode)&&mapImagerySource!=0)||mapKey.equals(localSatelliteKey(mode,last.getLatitude(),last.getLongitude(),mapZoomPreset())));
 }
 Bitmap loadExistingMap(double lat,double lon,int mode)throws IOException{return MapTile.load(getCacheDir(),lat,lon,mode);}
 Bitmap loadExistingMapAtPreset(double lat,double lon,int mode,int preset,int side)throws IOException{
  return MapTile.detailedMode(mode)?MapTile.loadDetailedPreset(getCacheDir(),lat,lon,mode,preset):loadExistingMapAtZoom(lat,lon,mode,side);
 }
 Bitmap loadExistingMapAtZoom(double lat,double lon,int mode,int side)throws IOException{return side==192?loadExistingMap(lat,lon,mode):MapTile.load(getCacheDir(),lat,lon,mode,side);}
 void clearMap(){++mapGeneration;map=null;mapImagerySource=0;mapAttemptOnline=false;mapKey="";tileAttempt=0;}
 void setOnlineMode(int mode){put("mapMode",mode);put("map",true);clearMap();show("maps");}
 // Canvas paths keep their physical direction; the RTL row already mirrors placement.
 CameraIcon navChevron(boolean back,int tint){CameraIcon icon=new CameraIcon(this,(back==rtl)?"chevron-right":"chevron-left");icon.tint=tint;icon.setFocusable(false);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return icon;}
 void navIcon(LinearLayout c,String symbol,String label,Runnable r){line(c);LinearLayout item=row();CameraIcon icon=new CameraIcon(this,symbol);icon.tint=0xff286dab;icon.setFocusable(false);item.addView(icon,dp(45),dp(49));TextView title=rowLabel(label);title.setPadding(0,dp(9),0,dp(9));item.addView(title,new LinearLayout.LayoutParams(0,-2,1));CameraIcon chevron=navChevron(false,BLUE);item.addView(chevron,dp(35),dp(49));c.addView(item);item.setOnClickListener(w->r.run());item.setFocusable(true);}
 void stampEditorRow(LinearLayout card,String title,String value,String hint,Runnable edit){
  line(card);LinearLayout item=row();item.setGravity(Gravity.CENTER_VERTICAL);item.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x26245689),null,new android.graphics.drawable.ColorDrawable(Color.WHITE)));
  CameraIcon icon=new CameraIcon(this,"note");icon.tint=0xff286dab;icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(icon,dp(45),dp(49));
  LinearLayout labels=column();labels.setPaddingRelative(0,dp(10),dp(6),dp(10));
  TextView heading=text(title,14,INK);styleArabicUi(heading,true);labels.addView(heading);
  if(!value.isEmpty()){TextView saved=text(value,13,GRAY);styleArabicUi(saved,false);labels.addView(saved);}
  TextView instruction=text(hint,13,0xff245689);styleArabicUi(instruction,false);labels.addView(instruction);
  item.addView(labels,new LinearLayout.LayoutParams(0,-2,1));item.addView(navChevron(false,BLUE),dp(35),dp(49));
  item.setContentDescription(title+(value.isEmpty()?"":", "+value)+", "+hint);labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  item.setFocusable(true);item.setOnClickListener(v->edit.run());card.addView(item,new LinearLayout.LayoutParams(-1,-2));
 }
 int selectedLanguage(){String code=str("lang","");return code.equals("ar")?1:code.equals("en")?2:0;}
 String[] languageNames(){return new String[]{t("Device language","لغة الجهاز"),"العربية","English"};}
 void languageRow(LinearLayout card){
  LinearLayout item=row();CameraIcon icon=new CameraIcon(this,"language");icon.tint=0xff286dab;icon.setFocusable(false);icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(icon,dp(45),dp(49));
  TextView title=text(t("Language","اللغة"),14,INK);title.setMinHeight(dp(49));title.setPaddingRelative(0,dp(8),dp(8),dp(8));item.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView value=text(languageNames()[selectedLanguage()],13,0xff385b7e);value.setPaddingRelative(dp(7),dp(3),dp(7),dp(3));value.setBackground(shape(0xffedf5ff,8));value.setGravity(Gravity.CENTER);value.setMaxWidth(dp(125));item.addView(value,new LinearLayout.LayoutParams(-2,-2));
  item.addView(navChevron(false,BLUE),dp(35),dp(49));card.addView(item);item.setFocusable(true);item.setOnClickListener(v->showLanguageChooser());
 }
 void showLanguageChooser(){
  LinearLayout panel=column();panel.setPadding(dp(20),dp(17),dp(20),dp(8));panel.setBackground(settingsCard(false));
  TextView title=text(t("App language","لغة التطبيق"),19,INK);styleArabicUi(title,true);title.setPadding(dp(4),0,dp(4),dp(9));panel.addView(title);title.setAccessibilityHeading(true);
  ScrollView scroll=new ScrollView(this);LinearLayout items=column();scroll.addView(items);panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
  AlertDialog dialog=new AlertDialog.Builder(this).setView(panel).create();
  String[] names=languageNames(),codes={"","ar","en"};int selected=selectedLanguage();
  for(int i=0;i<names.length;i++){final int index=i;RadioButton option=new RadioButton(this);styleArabicUi(option,false);option.setLayoutDirection(items.getLayoutDirection());option.setTextDirection(rtl?View.TEXT_DIRECTION_RTL:View.TEXT_DIRECTION_LTR);option.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);option.setText(names[i]);option.setMinHeight(dp(48));option.setTextSize(15);option.setTextColor(INK);option.setCompoundDrawablePadding(dp(8));option.setPaddingRelative(dp(3),dp(5),dp(5),dp(5));option.setButtonTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{BLUE,0xff566b80}));option.setChecked(i==selected);if(i==selected){option.setBackground(shape(0xffedf5ff,8));option.setTypeface(null,1);}items.addView(option,new LinearLayout.LayoutParams(-1,-2));if(i<names.length-1)line(items);
   option.setOnClickListener(v->{dialog.dismiss();if(index==selected)return;pref.edit().putString("lang",codes[index]).apply();setLocale();show("settings");});
  }
  LinearLayout actions=row();actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);TextView cancel=action(t("Cancel","إلغاء"),dialog::dismiss);actions.addView(cancel);panel.addView(actions,new LinearLayout.LayoutParams(-1,-2));prepareCustomCard(dialog,360);dialog.show();
 }
 void link(LinearLayout group,String label,String uri){nav(group,label,()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(uri)));}catch(ActivityNotFoundException ex){toast(t("No app can open this link","لا يوجد تطبيق لفتح هذا الرابط"));}});}
 void section(LinearLayout l,String title){TextView v=text(title,14,0xff2d5f94);v.setPadding(dp(8),dp(10),dp(8),dp(6));styleArabicUi(v,true);l.addView(v);}
 void hint(LinearLayout l,String title){TextView v=text(title,12,GRAY);v.setPadding(dp(12),dp(8),dp(12),dp(8));l.addView(v);}
 LinearLayout card(LinearLayout ground){LinearLayout n=column();n.setBackground(settingsCard(false));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(10);ground.addView(n,p);return n;}
 android.graphics.drawable.GradientDrawable settingsCard(boolean active){android.graphics.drawable.GradientDrawable d=shape(active?0xffedf5ff:Color.WHITE,17);d.setStroke(dp(active?2:1),active?BLUE:LINE);return d;}
 void line(LinearLayout parent){if(parent.getChildCount()==0)return;View v=new View(this);v.setBackgroundColor(LINE);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(dp(12),0,dp(12),0);parent.addView(v,p);}
 TextView rowLabel(String text){TextView v=text(text,14,INK);v.setMinHeight(dp(49));v.setPadding(dp(12),dp(9),dp(12),dp(9));return v;}
 void nav(LinearLayout c,String label,Runnable r){line(c);LinearLayout item=row();TextView v=rowLabel(label);item.addView(v,new LinearLayout.LayoutParams(0,-2,1));CameraIcon a=navChevron(false,BLUE);item.addView(a,dp(38),dp(48));c.addView(item);item.setOnClickListener(w->r.run());item.setFocusable(true);}
 void toggle(LinearLayout c,String label,String key,boolean def){line(c);Switch sw=new Switch(this);styleArabicUi(sw,false);sw.setText(label);sw.setTextColor(INK);sw.setTextSize(14);sw.setPadding(dp(12),0,dp(12),0);sw.setMinHeight(dp(49));sw.setLayoutDirection(rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);sw.setThumbTintList(new android.content.res.ColorStateList(new int[][] {new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xff3678ba,0xff6c7a86}));sw.setTrackTintList(new android.content.res.ColorStateList(new int[][] {new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0xffb5d4f3,0xffdce3ea}));sw.setChecked(mainExtraStampKey(key)?mainStampExtra(key):yes(key,def));sw.setOnCheckedChangeListener((v,b)->{if(mainExtraStampKey(key))pref.edit().putBoolean("mainStill_"+key,b).apply();put(key,b);if(key.equals("logoCutout")){if(b)queueCutout();updateLogoPreview();}});c.addView(sw,new LinearLayout.LayoutParams(-1,-2));}
 void slider(LinearLayout c,String label,String key,int def){line(c);LinearLayout item=row();item.addView(rowLabel(label),new LinearLayout.LayoutParams(0,-2,1));SeekBar b=new SeekBar(this);b.setContentDescription(label);b.setMax(100);b.setProgress(num(key,def));b.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));b.setThumbTintList(android.content.res.ColorStateList.valueOf(BLUE));TextView percent=text("",12,INK);if(key.equals("opacity")){percent.setGravity(Gravity.CENTER);percent.setText(String.format(locale,"%d%%",b.getProgress()));}b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar a){}public void onStopTrackingTouch(SeekBar a){} public void onProgressChanged(SeekBar a,int v,boolean user){if(key.equals("opacity"))percent.setText(String.format(locale,"%d%%",v));if(user)put(key,v);}});item.addView(b,dp(key.equals("opacity")?100:128),dp(49));if(key.equals("opacity"))item.addView(percent,dp(40),dp(48));c.addView(item);}
 interface Select{void set(int pick);}
 void navChoice(LinearLayout c,String label,String[] names,int selected,Select r){int safe=Math.max(0,Math.min(selected,names.length-1));line(c);LinearLayout item=row();TextView title=rowLabel(label);item.addView(title,new LinearLayout.LayoutParams(0,-2,1));TextView val=text(names[safe],13,0xff5b6b7c);val.setGravity(Gravity.CENTER);val.setPadding(dp(4),0,dp(2),0);item.addView(val,-2,dp(49));CameraIcon a=navChevron(false,BLUE);item.addView(a,dp(38),dp(48));c.addView(item);item.setOnClickListener(w->appDialog().setTitle(label).setSingleChoiceItems(names,safe,(dialog,idx)->{dialog.dismiss();r.set(idx);}).setNegativeButton(t("Cancel","إلغاء"),null).show());item.setFocusable(true);}
 void choices(LinearLayout c,String label,String ignored,String[] names,int selected,Select r){int safe=Math.max(0,Math.min(selected,names.length-1));nav(c,label+"\n"+names[safe],()->appDialog().setTitle(label).setSingleChoiceItems(names,safe,(dialog,idx)->{dialog.dismiss();r.set(idx);}).setNegativeButton(t("Cancel","إلغاء"),null).show());}
 void radioCards(LinearLayout c,String[] names,String[] subtitles,String key,int def,String page){for(int i=0;i<names.length;i++){final int pick=i;LinearLayout box=card(c);box.setBackground(settingsCard(num(key,def)==i));TextView title=rowLabel((num(key,def)==i?"●  ":"○  ")+names[i]);styleArabicUi(title,true);box.addView(title);hint(box,subtitles[i]);if(key.equals("format")){View sub=box.getChildAt(1);sub.setTextDirection(View.TEXT_DIRECTION_LTR);}box.setFocusable(true);box.setOnClickListener(v->{put(key,pick);show(page);});}}
 Bitmap selectedLogo(){return yes("logoCutout",false)&&cutoutSource==custom&&cutout!=null?cutout:custom;}
 void updateLogoPreview(){if(logoPreview!=null){logoPreview.setImageBitmap(selectedLogo());logoPreview.setImageAlpha(Math.round(num("logoOpacity",100)*2.55f));}}
 void queueCutout(){Bitmap source=custom;if(source==null||source==cutoutSource)return;io.execute(()->{Bitmap saved=LogoTouchup.load(getFilesDir(),source);Bitmap result=saved!=null?saved:LogoCutout.remove(source);runOnUiThread(()->{if(isDestroyed()||custom!=source)return;cutoutSource=source;cutout=result;updateLogoPreview();refresh();if(result==source&&started&&page.equals("logos")&&yes("logoCutout",false))toast(t("No solid background detected","لم يتم العثور على خلفية موحّدة"));});});}
 void customSize(LinearLayout c){line(c);LinearLayout item=row();String label=t("Logo size","حجم الشعار");TextView title=rowLabel(label);item.addView(title,new LinearLayout.LayoutParams(0,-2,1));SeekBar slider=new SeekBar(this);slider.setContentDescription(label);slider.setMax(100);slider.setProgress(num("logoSize",100)-50);slider.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));slider.setThumbTintList(android.content.res.ColorStateList.valueOf(BLUE));TextView value=text(String.format(locale,"%d%%",slider.getProgress()+50),13,INK);value.setGravity(Gravity.CENTER);slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar a){}public void onStopTrackingTouch(SeekBar a){}public void onProgressChanged(SeekBar a,int v,boolean user){value.setText(String.format(locale,"%d%%",v+50));if(user)put("logoSize",v+50);}});item.addView(slider,dp(105),dp(49));item.addView(value,dp(43),dp(42));c.addView(item);}
 void openLogoTouchup(){
  Bitmap original=custom;if(original==null)return;
  io.execute(()->{Bitmap edited=LogoTouchup.load(getFilesDir(),original);LogoTouchup session=new LogoTouchup(original,edited==null?LogoCutout.remove(original):edited);
   runOnUiThread(()->{if(isDestroyed()||original!=custom||!page.equals("logos"))return;if(session.background==0){toast(t("No solid background detected","لم يتم العثور على خلفية موحّدة"));return;}logoTouchup=session;show("logoTouchup");});});
 }
 void logoTouchupScreen(LinearLayout content){
  LogoTouchup edit=logoTouchup;if(edit==null){nav(content,t("Return to photo logos","العودة إلى شعارات الصورة"),()->show("logos"));return;}
  hint(content,t("Tap the backgrounds you want to remove. Pinch to zoom in to see details.","اضغط على بقايا الخلفية التي تريد إزالتها. كبّر الشعار لرؤية التفاصيل."));
  LinearLayout panel=card(content);panel.setPadding(dp(12),dp(12),dp(12),dp(12));TextView status=text(t("Nothing removed yet","لم يُزل أي جزء بعد"),14,INK);styleArabicUi(status,true);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  TextView undo=action(t("Undo","تراجع"),()->{});styleArabicUi(undo,true);undo.setBackground(shape(0xffeaf2fd,13));undo.setEnabled(false);undo.setAlpha(.5f);
  Runnable sync=()->{status.setText(edit.removed==0?t("Nothing removed yet","لم يُزل أي جزء بعد"):String.format(locale,t("Areas removed: %d","الأجزاء التي أُزيلت: %d"),edit.removed));boolean enabled=!edit.history.isEmpty()&&!savingLogoTouchup;undo.setEnabled(enabled);undo.setAlpha(enabled?1:.5f);};
  LogoTouchup.Board board=new LogoTouchup.Board(this,edit,sync);board.setBackground(shape(0xfff6f8fd,12));board.setClipToOutline(true);board.setContentDescription(t("Logo preview","معاينة الشعار"));panel.addView(board,-1,dp(238));
  LinearLayout controls=row();controls.addView(status,new LinearLayout.LayoutParams(0,dp(49),1));controls.addView(undo,dp(82),dp(46));panel.addView(controls);sync.run();undo.setOnClickListener(v->{if(edit.undo()){board.invalidate();sync.run();}});
  hint(content,t("Your original logo is kept.","صورة الشعار الأصلية محفوظة."));
  TextView done=action(t("Done","تم"),()->{});styleArabicUi(done,true);done.setTextColor(Color.WHITE);done.setBackground(shape(0xff245689,14));content.addView(done,-1,dp(48));
  done.setOnClickListener(v->{if(savingLogoTouchup)return;savingLogoTouchup=true;done.setEnabled(false);board.setEnabled(false);sync.run();Bitmap result=edit.current;
   io.execute(()->{boolean saved;try{LogoTouchup.save(getFilesDir(),edit.source,result);saved=true;}catch(IOException|RuntimeException ex){saved=false;}boolean ok=saved;
    runOnUiThread(()->{savingLogoTouchup=false;if(isDestroyed()||logoTouchup!=edit||custom!=edit.source)return;if(!ok){toast(t("Could not save logo cleanup","تعذر حفظ تنظيف الشعار"));done.setEnabled(true);board.setEnabled(true);sync.run();return;}
     cutoutSource=edit.source;cutout=result;put("logoCutout",true);logoTouchup=null;show("logos");});});});
 }
 void qrSizeSettings(LinearLayout c){
  line(c);LinearLayout item=row();String label=t("QR size","حجم رمز QR");item.addView(rowLabel(label),new LinearLayout.LayoutParams(0,-2,1));
  SeekBar choice=new SeekBar(this);choice.setContentDescription(label);choice.setMax(100-Stamp.MIN_QR_PERCENT);choice.setProgress(num("qrSize",Stamp.MIN_QR_PERCENT)-Stamp.MIN_QR_PERCENT);choice.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));choice.setThumbTintList(android.content.res.ColorStateList.valueOf(BLUE));
  TextView value=text(String.format(locale,"%d%%",choice.getProgress()+Stamp.MIN_QR_PERCENT),13,INK);value.setGravity(Gravity.CENTER);value.setTextDirection(View.TEXT_DIRECTION_LTR);
  choice.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar view){}public void onStopTrackingTouch(SeekBar view){}public void onProgressChanged(SeekBar view,int v,boolean user){value.setText(String.format(locale,"%d%%",v+Stamp.MIN_QR_PERCENT));if(user)put("qrSize",v+Stamp.MIN_QR_PERCENT);}});
  item.addView(choice,dp(108),dp(49));item.addView(value,dp(48),dp(49));c.addView(item);
 }
 void customOpacity(LinearLayout c){line(c);LinearLayout item=row();String label=t("Logo opacity","عتامة الشعار");TextView title=rowLabel(label);item.addView(title,new LinearLayout.LayoutParams(0,-2,1));SeekBar slider=new SeekBar(this);slider.setContentDescription(label);slider.setMax(100);slider.setProgress(num("logoOpacity",100));slider.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));slider.setThumbTintList(android.content.res.ColorStateList.valueOf(BLUE));TextView value=text(String.format(locale,"%d%%",slider.getProgress()),13,INK);value.setGravity(Gravity.CENTER);slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar a){}public void onStopTrackingTouch(SeekBar a){}public void onProgressChanged(SeekBar a,int v,boolean user){value.setText(String.format(locale,"%d%%",v));if(user){put("logoOpacity",v);updateLogoPreview();}}});item.addView(slider,dp(105),dp(49));item.addView(value,dp(43),dp(42));c.addView(item);}
 static boolean nativePhotoPicker(int sdk,int rVersion){return sdk>=33||(sdk>=30&&rVersion>=2);}
 static Intent logoPhotoIntent(boolean systemPicker){return systemPicker?new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"):new Intent(Intent.ACTION_PICK).setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image/*");}
 void pickLogo(){
  int sdk=Build.VERSION.SDK_INT;int extensions=sdk>=30&&sdk<33?android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R):0;
  if(nativePhotoPicker(sdk,extensions))try{startActivityForResult(logoPhotoIntent(true),14);return;}catch(ActivityNotFoundException|SecurityException ignored){}
  try{startActivityForResult(logoPhotoIntent(false),14);}catch(ActivityNotFoundException|SecurityException e){toast(t("No photo picker available","منتقي الصور غير متاح"));}
 }
 @Override protected void onActivityResult(int r,int s,Intent d){super.onActivityResult(r,s,d);if(r==ScannerMode.SAVE){scanner.result(s,d);return;}if(r==ALLOW_INSTALL_SOURCE){int expected=permissionReturnGeneration;permissionReturnGeneration=-1;
  if(expected==updateGeneration&&downloadState==2&&updateFile!=null&&page.equals("updates")&&updateAllowed(downloading))try{if(getPackageManager().canRequestPackageInstalls()){autoInstallPending=true;maybeContinueVerifiedUpdate();}}catch(SecurityException ignored){}
  return;
 }if(r==SAVE_PDF){ArrayList<Uri> selected=reportPhotos;reportPhotos=null;if(s==RESULT_OK&&d!=null&&d.getData()!=null&&selected!=null)savePhotoReport(d.getData(),selected,reportTitle);return;}if(r!=14||s!=RESULT_OK||d==null||d.getData()==null)return;Uri uri=d.getData();io.execute(()->{File temp=new File(getFilesDir(),"new-logo.png"),file=new File(getFilesDir(),"logo.png");try{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Invalid image");o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1024)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap got;try(InputStream in=getContentResolver().openInputStream(uri)){got=BitmapFactory.decodeStream(in,null,o);}if(got==null)throw new IOException("Invalid image");try(FileOutputStream out=new FileOutputStream(temp)){if(!got.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Write logo");}if(!temp.renameTo(file))throw new IOException("Replace logo");File[] oldTouchups=getFilesDir().listFiles((dir,name)->name.startsWith("logo-touchup-"));if(oldTouchups!=null)for(File old:oldTouchups)old.delete();pref.edit().putBoolean("logo",true).apply();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;custom=got;cutout=null;cutoutSource=null;if(yes("logoCutout",false))queueCutout();if(page.equals("logos"))show("logos");});}catch(IOException|RuntimeException e){temp.delete();runOnUiThread(()->{if(started)toast(t("Could not import image","تعذر استيراد الصورة"));});}});}
}
