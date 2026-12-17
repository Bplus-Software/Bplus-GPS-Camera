package com.bplus.gpscamera;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.SystemClock;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Owns documents, never touches the photo gallery or camera overlay preferences. */
final class ScannerMode {
 static final int SAVE=58, MAX_PAGES=24, PREVIEW_EDGE=192, PDF_EDGE=2400;
 final MainActivity a;
 final ArrayList<Page> pages=new ArrayList<>();final DocumentEdges.Stable stable=new DocumentEdges.Stable();
 boolean active,automatic=true,overlay,processing,saving,resume,exporting,detecting,queuedManual,badgeTinted;
 int index,generation,unsettledFrames;long lastFrame,zoomSettlingUntil,steadySince;float[] previousGuide;
 TextView badge,reviewButton,autoButton;Guide guide; PageCheck confirmation; File pending;EditText filename;
 static final float[] WHOLE={0,0,1,0,1,1,0,1};
 static final class Page {final File source;final int exif;final boolean wide;final Stamp.Data stamp;float[] corners;Page(File f,int e,boolean w,Stamp.Data d,float[] p){source=f;exif=e;wide=w;stamp=d;corners=p;}}
 static final class Plan {final File f;final int exif;final boolean wide;final Stamp.Data stamp;final float[] q;Plan(Page p){f=p.source;exif=p.exif;wide=p.wide;stamp=p.stamp;q=p.corners==null?null:p.corners.clone();}}
 static final class Request {final ArrayList<Plan> pages=new ArrayList<>();final boolean overlay;Request(List<Page> p,boolean o){for(Page page:p)pages.add(new Plan(page));overlay=o;}}
 ScannerMode(MainActivity a){this.a=a;}
 void bind(){
  guide=new Guide(a);guide.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);a.viewfinder.addView(guide,a.frame(-1,-1,Gravity.CENTER));guide.setVisibility(View.GONE);
  confirmation=new PageCheck(a);confirmation.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);confirmation.setVisibility(View.GONE);
  a.root.addView(confirmation,a.frame(80,80,Gravity.CENTER));
  badge=label("Find all four corners","وجّه الكاميرا لأربع زوايا الورقة");badge.setTextColor(Color.WHITE);badge.setBackground(a.shape(0xdb233642,20));FrameLayout.LayoutParams hint=a.frame(-2,34,Gravity.CENTER_HORIZONTAL|Gravity.TOP);hint.topMargin=a.dp(141);a.root.addView(badge,hint);
  reviewButton=a.action("",this::review);a.styleArabicUi(reviewButton,true);reviewButton.setTextColor(Color.WHITE);reviewButton.setBackground(a.shape(0xff354c62,16));FrameLayout.LayoutParams rb=a.frame(94,48,Gravity.BOTTOM|Gravity.LEFT);rb.setMargins(a.dp(18),0,0,a.dp(20));a.root.addView(reviewButton,rb);
  autoButton=a.action("",()->{automatic=!automatic;steadySince=0;stable.reset();unsettledFrames=0;refresh();});a.styleArabicUi(autoButton,true);autoButton.setTextColor(Color.WHITE);autoButton.setBackground(a.shape(0xff354c62,16));FrameLayout.LayoutParams ab=a.frame(94,48,Gravity.BOTTOM|Gravity.RIGHT);ab.setMargins(0,0,a.dp(18),a.dp(20));a.root.addView(autoButton,ab);
  active=resume;resume=false;refresh();
 }
 void placeFooter(){
  if(reviewButton==null||autoButton==null||a.shutterView==null)return;
  float center=a.shutterView.getY()+a.shutterView.getHeight()*.5f;
  for(View v:new View[]{reviewButton,autoButton})if(v.getHeight()>0)v.setTranslationY(center-(v.getTop()+v.getBottom())*.5f);
 }
 void zoomChanged(){if(!active)return;lastFrame=0;steadySince=0;zoomSettlingUntil=SystemClock.uptimeMillis()+425;stable.reset();unsettledFrames=0;previousGuide=null;if(guide!=null){guide.corners=null;guide.invalidate();}}
 void enter(boolean scan){active=scan;generation++;queuedManual=false;steadySince=0;previousGuide=null;dismissConfirmation();stable.reset();unsettledFrames=0;if(guide!=null){guide.corners=null;guide.invalidate();}refresh();}
 void refresh(){
  if(guide==null||!a.page.equals("camera"))return;
  int state=active?View.VISIBLE:View.GONE;guide.setVisibility(state);badge.setVisibility(state);reviewButton.setVisibility(state);autoButton.setVisibility(state);
  if(a.stamp!=null)a.stamp.setVisibility(active?View.INVISIBLE:View.VISIBLE);
  if(a.thumb!=null)a.thumb.setVisibility(active?View.INVISIBLE:View.VISIBLE);
  if(a.flipControl!=null)a.flipControl.setVisibility(active?View.INVISIBLE:View.VISIBLE);
  if(a.zoomSlot!=null)a.zoomSlot.setVisibility(View.VISIBLE);
  if(a.exposureSlot!=null)a.exposureSlot.setVisibility(active?View.INVISIBLE:a.videoMode?View.GONE:View.VISIBLE);
  if(!active)return;
  placeFooter();
  restoreBadgeTint();badge.setText(automatic?a.t("Find all four corners","وجّه الكاميرا لأربع زوايا الورقة"):a.t("Manual capture","التقاط يدوي"));
  reviewButton.setText(a.t("Pages: ","الصفحات: ")+pages.size());reviewButton.setEnabled(!pages.isEmpty()&&!processing);
  autoButton.setText(automatic?a.t("Auto: On","تلقائي: مفعّل"):a.t("Auto: Off","تلقائي: متوقف"));
  autoButton.setContentDescription(automatic?a.t("Turn off auto capture","إيقاف الالتقاط التلقائي"):a.t("Turn on auto capture","تشغيل الالتقاط التلقائي"));
 }
 void frame(){
  if(!active||!a.started||a.camera==null||a.capturing||!a.page.equals("camera")||processing||detecting||a.texture==null||guide==null||SystemClock.uptimeMillis()-lastFrame<145)return;
  if((a.zoomTray!=null&&a.zoomTray.getVisibility()==View.VISIBLE)||SystemClock.uptimeMillis()<zoomSettlingUntil)return;
  int w=a.texture.getWidth(),h=a.texture.getHeight();if(w<16||h<16)return;
  lastFrame=SystemClock.uptimeMillis();float s=(PREVIEW_EDGE*2)/(float)Math.max(w,h);Bitmap frame=a.texture.getBitmap(Math.max(16,Math.round(w*s)),Math.max(16,Math.round(h*s)));if(frame==null)return;
  int token=generation;long startedAt=lastFrame;detecting=true;a.io.execute(()->{float[] hit=null,pattern=null,alt=null,altPattern=null;FoldedPaper.Result folded=null;try{DocumentEdges.CaptureEdges sampled=DocumentEdges.preview(frame);float[][] candidates=sampled.normal;folded=sampled.fold;if(candidates!=null){hit=candidates[0];if(candidates.length>1){alt=candidates[1];altPattern=DocumentEdges.pagePattern(frame,alt);}}else if(folded!=null)hit=folded.frame;if(hit!=null)pattern=DocumentEdges.pagePattern(frame,hit);}catch(RuntimeException ignored){}finally{frame.recycle();}
   final float[] result=hit,signature=pattern,alternative=alt,alternativeSignature=altPattern;final FoldedPaper.Result fold=folded;a.runOnUiThread(()->{detecting=false;if(token!=generation||!active||!a.started||!a.page.equals("camera"))return;if(startedAt<zoomSettlingUntil){if(queuedManual){queuedManual=false;capture();}return;}boolean aligned=result!=null&&DocumentEdges.distance(previousGuide,result)<.046f;unsettledFrames=aligned?0:Math.min(10,unsettledFrames+1);previousGuide=result;
    if(result==null)steadySince=0;else if(steadySince==0)steadySince=startedAt;
    guide.corners=aligned&&(fold==null||fold.crop)&&(confirmation==null||confirmation.getVisibility()!=View.VISIBLE||confirmation.cropChecked)?result:null;
    guide.spans=guide.corners!=null&&fold!=null?fold.spans:null;guide.invalidate();
    if(confirmation==null||confirmation.getVisibility()!=View.VISIBLE){restoreBadgeTint();badge.setText(automatic?(aligned?(startedAt-steadySince>=2400?a.t("Use the shutter if needed","استخدم زر الالتقاط عند الحاجة"):a.t("Hold steady","ثبّت الهاتف لحظة")):unsettledFrames>=10?a.t("Flatten the page or use the shutter","افرد الورقة أو استخدم زر الالتقاط"):a.t("Find all four corners","وجّه الكاميرا لأربع زوايا الورقة")):a.t("Manual capture","التقاط يدوي"));}
    if(queuedManual){queuedManual=false;capture();}else if(automatic&&pages.size()<MAX_PAGES){int mode=fold==null?0:fold.crop?1:2;float[] settled=stable.add(result,signature,alternative,alternativeSignature,mode);if(settled!=null){guide.corners=mode==2?null:settled;guide.invalidate();capture(settled,mode);}}});});
 }
 void capture(){capture(null,0);}
 void capture(float[] previewCorners,int mode){
  if(!active||!a.page.equals("camera")||a.capturing||processing||saving)return;
  if(detecting){queuedManual=true;return;}
  if(!a.allowed(Manifest.permission.CAMERA)){a.permissions();return;}if(a.camera==null)return;
  if(pages.size()>=MAX_PAGES){a.toast(a.t("Export these pages before adding more","صدّر الصفحات الحالية قبل إضافة المزيد"));return;}
  final int token=++generation,ticket=a.cameraGeneration;final float previewAspect=a.texture==null?0:a.texture.getWidth()/(float)Math.max(1,a.texture.getHeight());final boolean wide=a.cameraWide();final Stamp.Data opt=a.data(System.currentTimeMillis()); a.capturing=true;
  try{a.takeStill(a.camera,(bytes,c)->{
   if(ticket!=a.cameraGeneration||token!=generation)return;a.capturing=false;try{c.startPreview();}catch(RuntimeException e){a.closeCamera();a.openCamera();}
   if(bytes==null||bytes.length<128){a.toast(a.t("Could not scan page","تعذر مسح الصفحة"));return;}processing=true;
   a.io.execute(()->{
    File f=null;Page page=null;try{File dir=new File(a.getCacheDir(),"scan-source");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Scan cache");f=File.createTempFile("page-",".jpg",dir);try(OutputStream out=new FileOutputStream(f)){out.write(bytes);}
     int exif=MainActivity.exifOrientation(bytes);Bitmap small=decode(f,exif,wide,PREVIEW_EDGE*2);float[] found;try{found=mode==2?null:mode==1?DocumentEdges.verifyFoldedStill(small,previewCorners,previewAspect):DocumentEdges.verifyStill(small,previewCorners,previewAspect);}finally{small.recycle();}page=new Page(f,exif,wide,opt,found);
    }catch(IOException|RuntimeException e){if(f!=null)f.delete();}
    Page captured=page;a.runOnUiThread(()->{processing=false;if(captured==null){a.toast(a.t("Could not scan page","تعذر مسح الصفحة"));return;}if(a.isDestroyed()){captured.source.delete();return;}pageCommitted(captured,mode);});
   });
  });}catch(RuntimeException e){a.capturing=false;a.toast(a.t("Could not scan page","تعذر مسح الصفحة"));}
 }
 void pageCommitted(Page page){pageCommitted(page,0);}
 void pageCommitted(Page page,int mode){
  steadySince=0;pages.add(page);index=pages.size()-1;refresh();
  if(!active||!a.page.equals("camera")||confirmation==null)return;
  PageCheck view=confirmation;view.animate().cancel();view.cropChecked=page.corners!=null;if(!view.cropChecked&&guide!=null){guide.corners=null;guide.invalidate();}view.setVisibility(View.VISIBLE);view.setAlpha(1);view.invalidate();view.setScaleX(.66f);view.setScaleY(.66f);
  String message=page.corners==null?(mode==0?a.t("Page added. Check crop.","تمت إضافة الصفحة. راجع القصّ."):a.t("Full image kept. Review the crop.","حُفظت الصورة كاملة. راجع القصّ")):mode==1?a.t("Page located using visible edges","حُدّدت الورقة من الحواف الظاهرة"):a.t("Page added","تمت إضافة صفحة");if(mode!=0){badge.setBackground(a.shape(page.corners==null?0xf275521e:0xf2237658,20));badgeTinted=true;}badge.setText(message);view.announceForAccessibility(message);
  view.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(160).withEndAction(()->view.animate().alpha(0).setStartDelay(360).setDuration(180).withEndAction(()->view.setVisibility(View.GONE)).start()).start();
 }
 void restoreBadgeTint(){if(badgeTinted){badge.setBackground(a.shape(0xdb233642,20));badgeTinted=false;}}
 void dismissConfirmation(){if(confirmation!=null){confirmation.animate().cancel();confirmation.setVisibility(View.GONE);}}
 static final class PageCheck extends View{
  boolean cropChecked=true;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);PageCheck(Context c){super(c);}
  @Override protected void onDraw(Canvas c){float size=Math.min(getWidth(),getHeight());c.save();c.translate(getWidth()/2f,getHeight()/2f);p.setColor(cropChecked?0xf1237658:0xf17b551e);p.setStyle(Paint.Style.FILL);c.drawCircle(0,0,size*.46f,p);
   p.setColor(0xffeffff6);p.setStrokeWidth(size*.066f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);Path k=new Path();if(cropChecked){k.moveTo(-size*.21f,0);k.lineTo(-size*.06f,size*.14f);k.lineTo(size*.23f,-size*.16f);}else{k.moveTo(-size*.21f,-size*.06f);k.lineTo(-size*.21f,-size*.21f);k.lineTo(-size*.06f,-size*.21f);k.moveTo(size*.21f,size*.06f);k.lineTo(size*.21f,size*.21f);k.lineTo(size*.06f,size*.21f);k.moveTo(-size*.21f,size*.21f);k.lineTo(size*.21f,-size*.21f);}c.drawPath(k,p);c.restore();}
 }
 void review(){if(!pages.isEmpty()&&!processing&&!a.capturing){exporting=false;a.show("scanReview");}}
 void camera(){resume=true;a.show("camera");}
 void back(){if(saving)return;if(exporting){exporting=false;a.show("scanReview");}else camera();}
 void render(){
  if(pages.isEmpty()){camera();return;}
  LinearLayout col=a.column();ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.addView(col,new ScrollView.LayoutParams(-1,-2));a.root.addView(scroll,a.frame(-1,-1,Gravity.FILL));col.setPadding(a.dp(16),a.dp(9),a.dp(16),a.dp(16));
  LinearLayout head=a.row();head.addView(control(a.t("Back","رجوع"),false,this::back),a.dp(66),a.dp(48));TextView title=label(exporting?"Export PDF":"Review scan",exporting?"تصدير PDF":"مراجعة المسح");title.setTextSize(23);a.styleArabicUi(title,true);head.addView(title,new LinearLayout.LayoutParams(0,a.dp(48),1));col.addView(head);
  if(exporting){
   col.setFocusableInTouchMode(true);col.requestFocus();
   filename=new EditText(a);filename.setSingleLine(true);filename.setSelectAllOnFocus(true);filename.setText(defaultPdfBase());filename.setHint(a.t("File name","اسم الملف"));filename.setContentDescription(a.t("PDF file name","اسم ملف PDF"));filename.setTextColor(a.INK);filename.setHintTextColor(a.GRAY);filename.setTextSize(16);filename.setPadding(a.dp(12),0,a.dp(12),0);filename.setBackground(a.shape(Color.WHITE,16));filename.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});col.addView(filename,new LinearLayout.LayoutParams(-1,a.dp(50)));
   a.hint(col,pages.size()+a.t(" pages in one PDF"," صفحة في ملف واحد"));
   HorizontalScrollView gallery=new HorizontalScrollView(a);LinearLayout thumbs=a.row();gallery.addView(thumbs,new FrameLayout.LayoutParams(-2,-2));col.addView(gallery,new LinearLayout.LayoutParams(-1,a.dp(166)));
   for(int i=0;i<pages.size();i++){final int ix=i;nextThumbnail(thumbs,i,()->{index=ix;exporting=false;a.show("scanReview");});}
   a.hint(col,overlay?a.t("App stamp: on","ختم التطبيق: شغال"):a.t("App stamp: off. Nothing added to the pages.","ختم التطبيق متوقف. مفيش إضافات على الورق."));
   add(col,control(a.t("Save PDF on device","حفظ PDF على الجهاز"),true,this::choose));add(col,control(a.t("Share PDF","مشاركة PDF"),false,()->save(new Request(pages,overlay),null)));add(col,control(a.t("Start a new scan","مسح مستند جديد"),false,this::newScan));return;
  }
  col.setPadding(a.dp(16),a.dp(9),a.dp(16),a.dp(48));
  Page page=pages.get(index);if(page.corners==null)a.hint(col,a.t("Full image kept. Review or adjust the crop.","تم حفظ الصورة كاملة. راجع القصّ أو اضبطه."));ImageView preview=new ImageView(a);preview.setScaleType(ImageView.ScaleType.FIT_CENTER);preview.setBackground(a.shape(0xffe4ecf3,18));preview.setContentDescription(a.t("Scanned document preview","معاينة المستند الممسوح"));col.addView(preview,new LinearLayout.LayoutParams(-1,a.dp(350)));
  Plan plan=new Plan(page);boolean stamped=overlay;a.io.execute(()->{try{Bitmap image=picture(plan,720,stamped);a.runOnUiThread(()->{if(a.page.equals("scanReview")&&preview.isAttachedToWindow())preview.setImageBitmap(image);else image.recycle();});}catch(IOException|RuntimeException ignored){}});
  LinearLayout row=a.row();a.hint(col,a.t("Page ","صفحة ")+(index+1)+a.t(" of "," من ")+pages.size());
  slot(row,a.t("Previous","السابق"),()->shift(-1),index>0);slot(row,a.t("Next","التالي"),()->shift(1),index+1<pages.size());slot(row,a.t("Crop edges","قص الحواف"),()->edit(page),true);col.addView(row,pagesRowParams());
  LinearLayout order=a.row();slot(order,a.t("Move earlier","قدّم الصفحة"),()->move(-1),index>0);slot(order,a.t("Move later","أخّر الصفحة"),()->move(1),index+1<pages.size());slot(order,a.t("Remove page","احذف الصفحة"),this::remove,true);col.addView(order,pagesRowParams());
  Switch stamp=new Switch(a);stamp.setText(a.t("App stamp and logo","ختم التطبيق واللوجو"));stamp.setContentDescription(stamp.getText());stamp.setChecked(overlay);a.styleArabicUi(stamp,true);stamp.setTextColor(a.INK);stamp.setPadding(a.dp(12),0,a.dp(12),0);stamp.setBackground(a.shape(Color.WHITE,15));stamp.setOnCheckedChangeListener((v,b)->{overlay=b;a.show("scanReview");});LinearLayout.LayoutParams stampParams=new LinearLayout.LayoutParams(-1,a.dp(54));stampParams.topMargin=a.dp(14);col.addView(stamp,stampParams);
  a.hint(col,a.t("Off by default: no location, map, time or app logo. Printed marks stay.","مقفول افتراضياً: من غير موقع أو خريطة أو وقت أو لوجو التطبيق. اللي مطبوع في الورقة بيفضل."));
  add(col,control(a.t("Add page","إضافة صفحة"),false,this::camera));add(col,control(a.t("Continue to PDF","متابعة للتصدير"),true,()->{exporting=true;a.show("scanReview");}));
 }
 LinearLayout.LayoutParams pagesRowParams(){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=a.dp(6);return lp;}
 void nextThumbnail(LinearLayout thumbs,int i,Runnable action){
  LinearLayout tile=a.column();tile.setBackground(a.shape(0xffe5edf6,16));tile.setPadding(a.dp(7),a.dp(7),a.dp(7),0);tile.setFocusable(true);tile.setOnClickListener(v->action.run());
  ImageView thumb=new ImageView(a);thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);tile.addView(thumb,-1,a.dp(119));tile.addView(label("Page "+(i+1),"صفحة "+(i+1)),-1,a.dp(31));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(a.dp(104),a.dp(161));lp.setMargins(a.dp(5),0,a.dp(5),0);thumbs.addView(tile,lp);
  Plan plan=new Plan(pages.get(i));boolean stamp=overlay;a.io.execute(()->{try{Bitmap b=picture(plan,180,stamp);a.runOnUiThread(()->{if(thumb.isAttachedToWindow())thumb.setImageBitmap(b);else b.recycle();});}catch(IOException|RuntimeException ignored){}});
 }
 void newScan(){if(saving||pending!=null)return;a.appDialog().setTitle(a.t("Start a new scan?","تبدأ مسح جديد؟")).setMessage(a.t("This clears the current draft pages. Any saved PDF stays.","ده هيمسح الصفحات اللي لسه في المسودة. أي PDF محفوظ هيفضل موجود.")).setNegativeButton(a.t("Cancel","إلغاء"),null).setPositiveButton(a.t("New scan","مسح جديد"),(d,k)->{ArrayList<Page> old=new ArrayList<>(pages);pages.clear();a.io.execute(()->{for(Page page:old)page.source.delete();});overlay=false;automatic=true;index=0;stable.reset();camera();}).show();}
 void shift(int n){index+=n;a.show("scanReview");}
 void move(int n){Collections.swap(pages,index,index+n);shift(n);}
 void remove(){
  if(index<0||index>=pages.size()||saving)return;
  Page selected=pages.get(index);
  android.app.Dialog dialog=new android.app.Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout card=removeCard(dialog::dismiss,()->{dialog.dismiss();removePage(selected);});dialog.setContentView(card);
  Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setDimAmount(.56f);}
  dialog.show();if(w!=null){int screen=a.root.getWidth();w.setLayout(Math.min(a.dp(360),Math.max(a.dp(220),screen-a.dp(40))),WindowManager.LayoutParams.WRAP_CONTENT);w.setGravity(Gravity.CENTER);}
 }
 LinearLayout removeCard(Runnable cancel,Runnable confirm){
  LinearLayout card=a.column();card.setLayoutDirection(a.rtl?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);card.setPadding(a.dp(18),a.dp(18),a.dp(18),a.dp(18));card.setBackground(a.shape(Color.WHITE,20));
  TextView title=label("Remove this page?","هل تريد حذف هذه الصفحة؟");title.setTextSize(20);card.addView(title,new LinearLayout.LayoutParams(-1,-2));
  TextView desc=label("Only this page will be removed from the draft.","ستُحذف هذه الصفحة فقط من المسودة.");desc.setTextSize(14);desc.setTextColor(a.GRAY);desc.setPadding(0,a.dp(7),0,a.dp(17));card.addView(desc,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout buttons=a.row();buttons.setGravity(Gravity.CENTER);
  TextView no=control(a.t("Cancel","إلغاء"),false,cancel),yes=control(a.t("Remove","حذف"),false,confirm);
  yes.setBackground(a.shape(0xffa52d36,14));yes.setTextColor(Color.WHITE);no.setBackground(a.shape(0xffeef2f6,14));
  for(TextView v:new TextView[]{no,yes}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,a.dp(48),1);lp.setMarginStart(a.dp(4));lp.setMarginEnd(a.dp(4));buttons.addView(v,lp);}
  card.addView(buttons,new LinearLayout.LayoutParams(-1,-2));return card;
 }
 void removePage(Page p){if(!pages.remove(p))return;a.io.execute(()->p.source.delete());index=Math.max(0,Math.min(index,pages.size()-1));if(pages.isEmpty()){overlay=false;camera();}else a.show("scanReview");}

 void edit(Page page){
  a.io.execute(()->{try{Bitmap photo=decode(page.source,page.exif,page.wide,920);a.runOnUiThread(()->{
   if(!a.page.equals("scanReview")||a.isDestroyed()){photo.recycle();return;}CropView crop=new CropView(a,photo,page.corners==null?WHOLE:page.corners);
   FrameLayout wrap=new FrameLayout(a);wrap.addView(crop,new FrameLayout.LayoutParams(-1,a.dp(410)));
   android.app.AlertDialog dlg=a.appDialog().setTitle(a.t("Adjust four corners","ظبط الأربع زوايا")).setView(wrap).setNegativeButton(a.t("Cancel","إلغاء"),null).setNeutralButton(a.t("Full page","الصورة كاملة"),(d,w)->{page.corners=null;a.show("scanReview");}).setPositiveButton(a.t("Apply crop","قص"),(d,w)->{if(DocumentEdges.valid(crop.corners))page.corners=crop.corners.clone();a.show("scanReview");}).create();dlg.setOnDismissListener(d->photo.recycle());dlg.show();
  });}catch(IOException|RuntimeException e){a.runOnUiThread(()->a.toast(a.t("Could not open page","تعذر فتح الصفحة")));}});
 }
 File makePdf(Request request)throws IOException{
  File dir=new File(a.getCacheDir(),"scan-pdf");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Scan output cache");File pdf=new File(dir,UUID.randomUUID()+".pdf");boolean ok=false;
  try(OutputStream out=new FileOutputStream(pdf)){pdf(out,request);ok=true;}finally{if(!ok)pdf.delete();}return pdf;
 }
 void choose(){
  if(saving||pending!=null||pages.isEmpty())return;Request request=new Request(pages,overlay);String name=selectedPdfName();saving=true;
  a.io.execute(()->{File made=null;try{made=makePdf(request);}catch(IOException|RuntimeException ignored){}final File staged=made;a.runOnUiThread(()->{
   saving=false;if(a.isDestroyed()){if(staged!=null)staged.delete();return;}if(staged==null){a.toast(a.t("Could not export PDF","تعذر تصدير PDF"));return;}pending=staged;
   try{a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name),SAVE);}catch(ActivityNotFoundException|SecurityException e){pending=null;staged.delete();a.toast(a.t("No file picker available","لا يوجد منتقي ملفات"));}
  });});
 }
 void state(Bundle b){if(pending!=null)b.putString("scanner.pending",pending.getName());}
 void restore(Bundle b){if(b==null)return;String name=b.getString("scanner.pending","");if(name.matches("[a-f0-9-]{36}\\.pdf")){File f=new File(new File(a.getCacheDir(),"scan-pdf"),name);if(f.isFile())pending=f;}}
 void result(int result,Intent data){
  File f=pending;pending=null;if(f==null)return;Uri dest=result==Activity.RESULT_OK&&data!=null?data.getData():null;if(dest==null){f.delete();return;}saving=true;
  a.io.execute(()->{boolean ok=false;try(InputStream in=new FileInputStream(f);OutputStream out=a.getContentResolver().openOutputStream(dest,"wt")){if(out==null)throw new IOException("Output not available");byte[] bytes=new byte[32768];for(int n;(n=in.read(bytes))>0;)out.write(bytes,0,n);ok=true;}catch(IOException|RuntimeException ignored){}finally{f.delete();}
   final boolean success=ok;a.runOnUiThread(()->{saving=false;if(!a.isDestroyed())a.toast(success?a.t("PDF saved","تم حفظ PDF"):a.t("Could not save PDF","تعذر حفظ PDF"));});
  });
 }
 String defaultPdfBase(){
  long first=Long.MAX_VALUE;for(Page page:pages)if(page.stamp!=null&&page.stamp.time>0)first=Math.min(first,page.stamp.time);
  return first==Long.MAX_VALUE?"B+_Scan":"B+_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date(first));
 }
 String selectedPdfName(){String value=filename==null?"":filename.getText().toString().trim().replaceAll("[\\p{Cc}/\\\\]","_");if(value.isEmpty())value=defaultPdfBase();return value.toLowerCase(Locale.ROOT).endsWith(".pdf")?value:value+".pdf";}
 void save(Request request,Uri ignored){
  if(saving||request.pages.isEmpty())return;String name=selectedPdfName();saving=true;a.io.execute(()->{
   File made=null;try{made=makePdf(request);}catch(IOException|RuntimeException ignoredFailure){}final File exported=made;
   a.runOnUiThread(()->{saving=false;if(a.isDestroyed()){if(exported!=null)exported.delete();return;}if(exported==null){a.toast(a.t("Could not export PDF","تعذر تصدير PDF"));return;}
    Uri u=Uri.parse("content://"+a.getPackageName()+".scanpdf/"+exported.getName()).buildUpon().appendQueryParameter("name",name).build();Intent share=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);share.setClipData(ClipData.newRawUri(name,u));
    try{a.startActivity(Intent.createChooser(share,a.t("Share PDF","مشاركة PDF")));}catch(ActivityNotFoundException|SecurityException e){exported.delete();a.toast(a.t("No PDF sharing app available","لا يوجد تطبيق لمشاركة PDF"));}
   });
  });
 }
 static Bitmap decode(File file,int exif,boolean wide,int max)throws IOException{
  BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),o);int edge=Math.max(o.outWidth,o.outHeight);if(edge<=0)throw new IOException("Invalid page");o.inSampleSize=1;while(edge/o.inSampleSize>max*1.6)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap raw=BitmapFactory.decodeFile(file.getPath(),o);if(raw==null)throw new IOException("Invalid page");
  Matrix m=new Matrix();switch(exif){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(270);m.postScale(-1,1);break;case 8:m.setRotate(270);break;default:if(wide!=(raw.getWidth()>raw.getHeight()))m.setRotate(90);}
  if(m.isIdentity())return raw;Bitmap rotated=Bitmap.createBitmap(raw,0,0,raw.getWidth(),raw.getHeight(),m,true);raw.recycle();return rotated;
 }
 static Bitmap picture(Plan p,int edge,boolean stamp)throws IOException{
  Bitmap full=decode(p.f,p.exif,p.wide,edge);Bitmap cropped=DocumentEdges.crop(full,p.q,edge);if(cropped!=full)full.recycle();
  if(stamp&&p.stamp!=null){Bitmap target=cropped.isMutable()?cropped:cropped.copy(Bitmap.Config.ARGB_8888,true);if(target!=cropped)cropped.recycle();Stamp.draw(new Canvas(target),new RectF(0,0,target.getWidth(),target.getHeight()),p.stamp);return target;}
  return cropped;
 }
 static final class PdfWriter {
  final OutputStream out;long count;final long[] offsets;
  PdfWriter(OutputStream out,int objects){this.out=out;offsets=new long[objects+1];}
  void text(String t)throws IOException{bytes(t.getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
  void bytes(byte[] b)throws IOException{out.write(b);count+=b.length;}
  void obj(int id,String body)throws IOException{offsets[id]=count;text(id+" 0 obj\n"+body+"\nendobj\n");}
  void stream(int id,String spec,byte[] data)throws IOException{offsets[id]=count;text(id+" 0 obj\n<< "+spec+" /Length "+data.length+" >>\nstream\n");bytes(data);text("\nendstream\nendobj\n");}
  void finish()throws IOException{long index=count;text("xref\n0 "+offsets.length+"\n0000000000 65535 f \n");for(int i=1;i<offsets.length;i++)text(String.format(Locale.US,"%010d 00000 n \n",offsets[i]));text("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+index+"\n%%EOF\n");}
 }
 static void pdf(OutputStream out,Request request)throws IOException{
  int n=request.pages.size();if(n<1||n>MAX_PAGES)throw new IOException("Invalid page count");
  PdfWriter w=new PdfWriter(out,2+3*n);w.text("%PDF-1.4\n");w.bytes(new byte[]{37,(byte)226,(byte)227,(byte)207,(byte)211,10});w.obj(1,"<< /Type /Catalog /Pages 2 0 R >>");
  StringBuilder index=new StringBuilder();for(int i=0;i<n;i++)index.append(3+i*3).append(" 0 R ");w.obj(2,"<< /Type /Pages /Count "+n+" /Kids ["+index+"] >>");
  for(int i=0;i<n;i++){
   Bitmap b=picture(request.pages.get(i),PDF_EDGE,request.overlay);
   try{int id=3+i*3,bw=b.getWidth(),bh=b.getHeight(),pw=bw>=bh?842:Math.max(1,Math.round(842f*bw/bh)),ph=bh>=bw?842:Math.max(1,Math.round(842f*bh/bw));
    w.obj(id,"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "+pw+" "+ph+"] /Resources << /XObject << /Im0 "+(id+2)+" 0 R >> >> /Contents "+(id+1)+" 0 R >>");
    RectF fit=MainActivity.containCameraFrame(bw,bh,pw,ph);String commands=String.format(Locale.US,"q %.2f 0 0 %.2f %.2f %.2f cm /Im0 Do Q\n",fit.width(),fit.height(),fit.left,ph-fit.bottom);
    w.stream(id+1,"",commands.getBytes(java.nio.charset.StandardCharsets.US_ASCII));ByteArrayOutputStream jpg=new ByteArrayOutputStream();if(!b.compress(Bitmap.CompressFormat.JPEG,95,jpg))throw new IOException("Page encode failed");
    w.stream(id+2,"/Type /XObject /Subtype /Image /Width "+bw+" /Height "+bh+" /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode",jpg.toByteArray());
   }finally{b.recycle();}
  }
  w.finish();
 }
 void cleanup(){for(Page p:pages)p.source.delete();pages.clear();for(String n:new String[]{"scan-source","scan-pdf"}){File[] old=new File(a.getCacheDir(),n).listFiles();if(old!=null)for(File f:old)if(System.currentTimeMillis()-f.lastModified()>172800000)f.delete();}}
 TextView label(String en,String ar){TextView v=a.text(a.t(en,ar),15,a.INK);v.setGravity(Gravity.CENTER);v.setPadding(a.dp(8),0,a.dp(8),0);a.styleArabicUi(v,false);return v;}
 TextView control(String name,boolean filled,Runnable run){TextView v=a.action(name,run);a.styleArabicUi(v,true);v.setAllCaps(false);v.setTextColor(filled?Color.WHITE:0xff245689);v.setBackground(a.shape(filled?0xff245689:0xffe7f1fc,15));return v;}
 void add(LinearLayout parent,TextView v){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,a.dp(52));lp.topMargin=a.dp(8);parent.addView(v,lp);}
 void slot(LinearLayout parent,String title,Runnable r,boolean active){TextView v=control(title,false,r);v.setEnabled(active);v.setAlpha(active?1:.46f);v.setTextSize(12);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,a.dp(49),1);p.setMargins(a.dp(2),a.dp(5),a.dp(2),0);parent.addView(v,p);}
 static class Guide extends View {float[] corners,spans;Paint p=new Paint(3);Guide(Context c){super(c);}
  void outline(Canvas c,RectF r){if(corners==null)return;
   if(spans!=null){p.setColor(0xff79e7d0);p.setStrokeWidth(3);p.setStyle(Paint.Style.STROKE);
    for(int i=0;i<4;i++){int j=(i+1)%4;float x=r.left+corners[2*i]*r.width(),y=r.top+corners[2*i+1]*r.height(),dx=r.left+corners[2*j]*r.width()-x,dy=r.top+corners[2*j+1]*r.height()-y;
     float lo=spans[2*i],hi=spans[2*i+1];p.setPathEffect(new DashPathEffect(new float[]{6,6},0));c.drawLine(x,y,x+lo*dx,y+lo*dy,p);c.drawLine(x+hi*dx,y+hi*dy,x+dx,y+dy,p);p.setPathEffect(null);c.drawLine(x+lo*dx,y+lo*dy,x+hi*dx,y+hi*dy,p);}
    return;}
   Path line=new Path();for(int i=0;i<8;i+=2){float x=r.left+corners[i]*r.width(),y=r.top+corners[i+1]*r.height();if(i==0)line.moveTo(x,y);else line.lineTo(x,y);}line.close();p.setColor(0xff79e7d0);p.setStrokeWidth(3);p.setStyle(Paint.Style.STROKE);c.drawPath(line,p);p.setStyle(Paint.Style.FILL);for(int i=0;i<8;i+=2)c.drawCircle(r.left+corners[i]*r.width(),r.top+corners[i+1]*r.height(),7,p);}
  @Override protected void onDraw(Canvas c){outline(c,new RectF(0,0,getWidth(),getHeight()));}}
 static final class CropView extends Guide {
  final Bitmap photo;RectF box;int drag=-1;CropView(MainActivity a,Bitmap b,float[] initial){super(a);photo=b;corners=initial.clone();setContentDescription(a.t("Drag the four page corners","اسحب زوايا الصفحة الأربع"));}
  @Override protected void onDraw(Canvas c){box=MainActivity.containCameraFrame(photo.getWidth(),photo.getHeight(),getWidth(),getHeight());c.drawBitmap(photo,null,box,p);outline(c,box);}
  @Override public boolean onTouchEvent(MotionEvent e){if(box==null)return false;float x=Math.max(0,Math.min(1,(e.getX()-box.left)/box.width())),y=Math.max(0,Math.min(1,(e.getY()-box.top)/box.height()));
   if(e.getActionMasked()==MotionEvent.ACTION_DOWN){float best=Float.MAX_VALUE;for(int i=0;i<8;i+=2){float dist=(float)Math.hypot((x-corners[i])*box.width(),(y-corners[i+1])*box.height());if(dist<best){best=dist;drag=i;}}getParent().requestDisallowInterceptTouchEvent(true);return true;}
   if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&drag>=0){float[] q=corners.clone();q[drag]=x;q[drag+1]=y;if(DocumentEdges.valid(q)){corners=q;invalidate();}return true;}
   if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){drag=-1;getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;}return drag>=0;
  }
  @Override public boolean performClick(){super.performClick();return true;}
 }
}
