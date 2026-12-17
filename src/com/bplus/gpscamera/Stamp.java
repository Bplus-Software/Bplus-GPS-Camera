package com.bplus.gpscamera;
import android.graphics.*;
import java.text.*;
import java.util.*;
final class Stamp {
  static final int BLUE=0xff4c88c8, MIN_QR_PERCENT=55;
  static final int BRAND_ALPHA=64; // 25% opaque in both preview and export, independently of the custom logo and data card.
  static class Data {
    Locale locale; boolean ar, date, showAddress, showCoords, showNote, showMap, top, square, simple, clean, open, asymmetric;
    int opacity, font, mapSize, corner, mapMode, dateFormat,timeFormat, logoOpacity=100, logoSize=100,openAccent=BLUE,detailedAccent=BLUE; long time; float aspect=.75f,insetTop,insetBottom;
    String project, altitude, compass, count; boolean tz; TimeZone zone;
    int qrPercent,imagerySource; String address,coords,note,qr; Bitmap tile,logo,brand; boolean streetReady; RectF noteRect, projectRect, mapInfoRect, stampBounds, mapBox, qrBox; boolean splitMedia,mapAtTop;int mapCorner=-1;float mediaFrameWidth,mediaRight,mediaLeft,mediaInsetBottom;boolean livePreview,fitToPreview,compactLandscape,preserveFullPhoto; RectF landscapeTextBounds,landscapeMediaBounds; float logoTopReserve,logoBottomReserve; RectF customLogoBox,brandLogoBox; Typeface openClock;
  }
  // Paired with the visible side accent, while keeping the background dark for white text.
  static int matchingDetailedBackground(int accent){
    switch(accent){
      case 0xfff3f6fa:return 0xff333b46; // white on slate
      case 0xff1e2832:return 0xff3c4954; // charcoal line, lighter charcoal card
      case 0xffefb357:return 0xff4c3420; // amber
      case 0xff62c3aa:return 0xff173e34; // mint
      case 0xffe76c73:return 0xff4b2730; // coral
      default:return 0xff132337; // original blue
    }
  }
  static void draw(Canvas c,RectF area,Data d) {
    d.customLogoBox=d.brandLogoBox=null;d.noteRect=d.projectRect=null;d.mapBox=null;d.qrBox=null;d.mapInfoRect=null;d.stampBounds=null;d.landscapeTextBounds=null;d.landscapeMediaBounds=null;
    c.save();c.clipRect(d.splitMedia&&d.mediaFrameWidth>0?new RectF(0,area.top,d.mediaFrameWidth,area.bottom):area);c.translate(area.left,area.top);float scale=area.width()/320;c.scale(scale,scale);
    d.mediaRight=d.splitMedia&&d.mediaFrameWidth>0?(d.mediaFrameWidth-area.left)/scale:320;d.mediaLeft=d.splitMedia&&d.mediaFrameWidth>0?-area.left/scale:0;
    float h=area.height()/scale;
    d.mediaInsetBottom=(d.mediaFrameWidth>area.height()||area.width()>area.height())?0:d.insetBottom;
    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    boolean map=d.showMap&&!d.simple&&d.streetReady&&d.tile!=null&&d.coords!=null;
    if(!d.simple&&!d.open){drawDetailed(c,d,p,h,map);c.restore();return;}
    if(d.open||map&&d.mapMode==2){drawAlternate(c,d,p,h,map);c.restore();return;}
    ArrayList<String> lines=new ArrayList<>();
    if(d.date)lines.add(formatDate(d));
    if(d.showAddress&&d.address!=null&&!d.address.isEmpty())lines.add(d.address);
    if(d.showCoords)lines.add(d.coords==null?(d.ar?"الموقع غير متاح":"Location unavailable"):d.coords);
    int projectIndex=hasProject(d)?lines.size():-1;lines.addAll(extraLines(d));
    int noteIndex=-1;if(d.showNote&&d.note!=null&&!d.note.isEmpty()){noteIndex=lines.size();lines.add(d.note);}
    if(lines.isEmpty()&&!map&&d.qr==null){drawMarks(c,d,p,h,0,0);c.restore();return;}
    float mapPx=56+d.mapSize*.44f;
    float size=9+d.font*.075f,line=size+5;
    boolean hasQr=d.qr!=null;
    boolean stack=map&&hasQr&&d.qrPercent>0;float qrPx=d.qrPercent>0?qrWidth(mapPx,d.qrPercent):map?48:mapPx,qrX=-1;
    float tw=map?278-mapPx:274;
    float px=d.ar?298:22;
    if(hasQr){
      qrX=map?(d.ar?298-qrPx:22):(d.ar?22:298-qrPx);
      if(stack)qrX=qrLeft(d.ar?22+mapPx:298,qrPx);
      else if(map){tw=260-mapPx-qrPx;px=d.ar?298-qrPx-8:30+qrPx;}
      else{tw=268-qrPx;px=d.ar?298:22;}
    }
    if(d.splitMedia&&(hasQr||map)){tw=268-Math.max(map?mapPx:0,hasQr?qrPx:0);px=d.ar?22+tw:22;}
    ArrayList<String> display=new ArrayList<>();
    p.setTextSize(size);for(String l:lines){if(p.measureText(l)>tw){int n=p.breakText(l,true,tw-10,null);if(n<l.length()&&n>0&&Character.isHighSurrogate(l.charAt(n-1)))n--;l=l.substring(0,Math.max(0,n))+"…";}display.add(l);}
    float hh=Math.max( (d.date?38:13)+display.size()*line+9,Math.max(map?mapPx+(stack?qrPx+5:0)+(d.mapMode==2?43:16):0,hasQr?qrPx+16:0));
    if(d.splitMedia)hh=(d.date?38:13)+display.size()*line+9;
    float minY=12+d.insetTop,maxY=h-12-d.insetBottom,fit=d.livePreview||d.fitToPreview||stack?fitStamp(minY,maxY,hh):1;
    float y=d.top?minY:Math.max(minY,maxY-hh*fit);
    if(!d.splitMedia)drawMarks(c,d,p,h,y,hh*fit);
    c.save();if(fit<1)c.scale(fit,fit,160,y);
    RectF rect=new RectF(10,y,310,y+hh);d.stampBounds=new RectF(rect);
    int alpha=Math.round(Math.max(0,Math.min(100,d.opacity))*2.55f);
    p.setColor((alpha<<24)|0x132337);if(d.asymmetric){Path outline=new Path();outline.addRoundRect(rect,new float[]{25,25,3,3,25,25,3,3},Path.Direction.CW);c.drawPath(outline,p);}else c.drawRoundRect(rect,d.square?0:9,d.square?0:9,p);
    if(!d.simple&&!d.asymmetric){p.setColor(BLUE);p.setAlpha(alpha);c.drawRect(d.ar?306:10,y,d.ar?310:14,y+hh,p);}
    int fg=Color.WHITE;p.setShadowLayer(1.4f,0,1f,Color.BLACK);
    if(d.date){p.setColor(fg);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(21); p.setTextAlign(d.ar?Paint.Align.RIGHT:Paint.Align.LEFT);c.drawText(formatTime(d),px,y+24,p);}
    float yy=y+(d.date?36:17);
    for(int index=0;index<display.size();index++){String l=display.get(index); android.text.TextPaint tp=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);tp.setColor(fg);tp.setShadowLayer(1.4f,0,1f,Color.BLACK);tp.setTextSize(size);tp.setTypeface(Typeface.create("sans-serif",0));
      android.text.StaticLayout lay=android.text.StaticLayout.Builder.obtain(l,0,l.length(),tp,(int)tw).setMaxLines(1).setEllipsize(android.text.TextUtils.TruncateAt.END).setIncludePad(false).setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL).setTextDirection(android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
      boolean rtl=android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(l,0,l.length());
      float left=d.ar?px-tw:px;
      if(d.ar&&!rtl)left=px-lay.getLineWidth(0);else if(!d.ar&&rtl)left=px-(tw-lay.getLineWidth(0));
      c.save();c.translate(left,yy-size);lay.draw(c);c.restore();
      if((index==noteIndex||index==projectIndex)&&lay.getLineCount()>0){RectF hit=textHit(lay,left,yy-size);if(index==projectIndex)d.projectRect=hit;else d.noteRect=hit;}
      yy+=line+(d.date&&index==0?4:0);
    }
    p.clearShadowLayer();
    if(map&&!d.splitMedia){
      float x=d.ar?22:298-mapPx, my=y+8+(stack&&!d.top?qrPx+5:0); RectF dest=new RectF(x,my,x+mapPx,my+mapPx);
      paintMap(c,p,d,dest);
    }
    if(hasQr&&!d.splitMedia){
      float qy=stack?y+8+(d.top?mapPx+5:0):y+(hh-qrPx)/2;
      stampQr(c,p,d,new RectF(qrX,qy,qrX+qrPx,qy+qrPx));
    }
    c.restore();scaleStampRects(d,fit,y);if(d.splitMedia){drawPinnedMedia(c,d,p,h,map,mapPx,hasQr,qrPx,false);drawMarks(c,d,p,h,y,hh*fit);}c.restore();
  }
  static void drawPinnedMedia(Canvas c,Data d,Paint p,float h,boolean map,float mapWidth,boolean qr,float qrWidth,boolean satellite){
    float maxStack=Math.max(32,h-24-d.mediaInsetBottom);float total=(map?mapWidth:0)+(qr?qrWidth+5:0);
    float scale=total>0?Math.min(1,maxStack/total):1;mapWidth*=scale;qrWidth*=scale;
    float inset=mediaEdgeInset(d),right=(d.mediaRight>0?d.mediaRight:320)-inset,bottom=h-12-d.mediaInsetBottom;
    boolean leftSide=d.open&&d.ar;
    if(map){float y=d.mapAtTop?inset:bottom-mapWidth;float x=d.mapCorner==0||leftSide&&!d.mapAtTop?d.mediaLeft+inset:right-mapWidth;RectF box=new RectF(x,y,x+mapWidth,y+mapWidth);paintMap(c,p,d,box);if(satellite)drawSatelliteEdgeCredit(c,p,box);}
    if(qr){float bottomQr=bottom-(map&&!d.mapAtTop?mapWidth+5:0);float qx=leftSide?d.mediaLeft+inset:right-qrWidth;stampQr(c,p,d,new RectF(qx,bottomQr-qrWidth,qx+qrWidth,bottomQr));}
  }
  static float mediaEdgeInset(Data d){return d.open?(d.compactLandscape?4.5f:9f):10f;}
  static float qrWidth(float mapWidth,int percent){return mapWidth*(Math.max(MIN_QR_PERCENT,Math.min(100,percent))*.01f);}
  static float qrLeft(float mapRight,float qrWidth){return mapRight-qrWidth;}
  static void paintQr(Canvas c,Paint p,String url,RectF dest){
      boolean[][] qm=QrCode.modules(url);int qn=qm.length;
      int qcell=6,qs=(qn+10)*qcell;
      Bitmap qb=Bitmap.createBitmap(qs,qs,Bitmap.Config.ARGB_8888);
      qb.eraseColor(Color.WHITE);
      Canvas qc=new Canvas(qb);Paint qp=new Paint();qp.setColor(0xff132337);
      for(int r=0;r<qn;r++)for(int col=0;col<qn;col++)if(qm[r][col])qc.drawRect((col+5)*qcell,(r+5)*qcell,(col+6)*qcell,(r+6)*qcell,qp);
      boolean filter=p.isFilterBitmap();
      p.setFilterBitmap(false);
      p.setColor(Color.WHITE);c.drawRoundRect(new RectF(dest.left,dest.top,dest.right,dest.bottom),2,2,p);
      c.drawBitmap(qb,null,new RectF(dest.left,dest.top,dest.right,dest.bottom),p);
      p.setFilterBitmap(filter);
  }
  static void stampQr(Canvas c,Paint p,Data d,RectF dest){d.qrBox=new RectF(dest);paintQr(c,p,d.qr,dest);}
  static final String STREETS_STAMP_CREDIT="OpenFreeMap · © OpenMapTiles · Data from OpenStreetMap";
  static void paintMap(Canvas c,Paint p,Data d,RectF dest){
    d.mapBox=new RectF(dest);
    c.save();c.clipRect(dest);float side=Math.max(dest.width(),dest.height()),cx=dest.centerX(),cy=dest.centerY();
    boolean filter=p.isFilterBitmap();p.clearShadowLayer();p.setAlpha(255);p.setFilterBitmap(true);
    c.drawBitmap(d.tile,null,new RectF(cx-side/2,cy-side/2,cx+side/2,cy+side/2),p);p.setFilterBitmap(filter);
    p.setStyle(Paint.Style.FILL);p.setColor(0xffcb3e3b);c.drawCircle(cx,cy-3,5,p);Path pin=new Path();pin.moveTo(cx-4,cy);pin.lineTo(cx+4,cy);pin.lineTo(cx,cy+6);pin.close();c.drawPath(pin,p);p.setColor(Color.WHITE);c.drawCircle(cx,cy-3,1.7f,p);
    if(d.open&&d.mapMode==1&&d.imagerySource==0){c.restore();return;}
    String material=d.imagerySource==EarthView.EARTH?EarthView.CREDIT:d.imagerySource==EarthView.SENTINEL?SatelliteReview.CREDIT:MapTile.credit(d.mapMode);
    boolean streets=d.mapMode==0&&d.imagerySource==0;
    String[] rows=(streets?STREETS_STAMP_CREDIT:material).split("\n");
    if(streets||d.mapMode==SatelliteReview.MODE||d.imagerySource!=0){
      // Small translucent credit with an outline for light sand and dark water. No panel.
      Paint credit=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
      boolean oneLineSentinel=rows.length==1;
      credit.setTypeface(Typeface.create("sans-serif-condensed",streets||oneLineSentinel?Typeface.NORMAL:Typeface.BOLD));
      credit.setTextSize(streets?4.0f:oneLineSentinel?4.5f:5.4f);
      credit.setStrokeWidth(streets?.40f:oneLineSentinel?.66f:1.05f);credit.setStrokeJoin(Paint.Join.ROUND);
      float left=dest.left+3,bottom=dest.bottom-3;
      for(int i=0;i<rows.length;i++){
        credit.setTextScaleX(1);credit.setTextScaleX(Math.min(1,(dest.width()-6)/credit.measureText(rows[i])));
        float y=bottom-(rows.length-1-i)*6.35f;
        credit.setStyle(Paint.Style.STROKE);credit.setColor(streets?0x96172331:0xae172331);c.drawText(rows[i],left,y,credit);
        credit.setStyle(Paint.Style.FILL);credit.setColor(streets?0xb0FFFFFF:0xbaFFFFFF);c.drawText(rows[i],left,y,credit);
      }
      c.restore();return;
    }
    float font=5.7f,step=6.6f;
    p.setTypeface(Typeface.create("sans-serif-condensed",Typeface.NORMAL));p.setTextSize(font);p.setTextAlign(Paint.Align.LEFT);
    float top=dest.bottom-rows.length*step-3;
    p.setColor(0xee182431);c.drawRect(dest.left,top,dest.right,dest.bottom,p);p.setColor(Color.WHITE);
    for(int i=0;i<rows.length;i++){p.setTextScaleX(Math.min(1,(dest.width()-5)/p.measureText(rows[i])));c.drawText(rows[i],dest.left+2.5f,top+font+1+i*step,p);}p.setTextScaleX(1);c.restore();
  }
  private static final float DETAIL_INSET=12, DETAIL_GAP=6;
  private static void drawDetailed(Canvas c,Data d,Paint p,float h,boolean map){
    boolean qr=d.qr!=null, pinnedTop=map&&d.mapAtTop&&d.splitMedia;
    float mapSide=56+d.mapSize*(d.mapMode==2?.24f:.44f);
    float qrSide=qr?(d.qrPercent>0?qrWidth(mapSide,d.qrPercent):map?48:mapSide):0;
    boolean mapLeft=pinnedTop?d.mapCorner==0:d.ar||d.mapCorner==0||d.mapCorner==2;
    float left=10,right=310,innerL=left+DETAIL_INSET,innerR=right-DETAIL_INSET;
    float mx=mapLeft?innerL:innerR-mapSide;
    float textL=innerL+(map&&!pinnedTop&&mapLeft?mapSide+DETAIL_INSET:0);
    float textR=innerR-(map&&!pinnedTop&&!mapLeft?mapSide+DETAIL_INSET:0);
    int textW=Math.max(1,(int)(textR-textL));
    android.text.TextPaint tp=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
    tp.setColor(Color.WHITE);tp.setTextSize(9+d.font*.075f);tp.setShadowLayer(1,0,1,Color.BLACK);
    ArrayList<String> rows=new ArrayList<>();
    int addr=d.showAddress&&d.address!=null&&!d.address.isEmpty()?rows.size():-1;if(addr>=0)rows.add(d.address);
    if(d.showCoords)rows.add(d.coords==null?(d.ar?"الموقع غير متاح":"Location unavailable"):d.coords);
    int project=hasProject(d)?rows.size():-1;rows.addAll(extraLines(d));
    int note=d.showNote&&d.note!=null&&!d.note.isEmpty()?rows.size():-1;
    if(note>=0)rows.add(d.note);
    if(!d.date&&rows.isEmpty()&&!map&&!qr){drawMarks(c,d,p,h,0,0);return;}
    float heading=d.date?(rows.isEmpty()?42:50):0;
    ArrayList<android.text.StaticLayout> layouts=new ArrayList<>();float rowsHeight=0;
    for(int ri=0;ri<rows.size();ri++){String row=rows.get(ri);android.text.StaticLayout l=ri==addr||ri==project?fitStampRow(row,tp,textW,d.ar):detailedRow(row,tp,textW);layouts.add(l);rowsHeight+=l.getHeight()+4;}
    float hh=Math.max(Math.max(2*DETAIL_INSET+heading+rowsHeight-(layouts.isEmpty()?0:4),map&&!pinnedTop?mapSide+2*DETAIL_INSET:0),qr?24:0);
    float minY=12+d.insetTop,maxY=h-12-d.insetBottom;
    // Reserve the QR above the panel. When a top map is explicitly chosen, keep that slot
    // and reserve enough room below it that the QR can never cover either the map or card.
    float pinnedWidth=pinnedTop?Math.min(mapSide,Math.max(1,(h-24)*.46f)):0;
    float pinnedInset=mediaEdgeInset(d);
    if(pinnedTop)minY=Math.max(minY,pinnedInset+pinnedWidth+DETAIL_GAP);
    float extra=qr?qrSide+DETAIL_GAP:0;
    float fit=fitStamp(minY,maxY,hh+extra);
    float y=d.top?minY+extra*fit:Math.max(minY+extra*fit,maxY-hh*fit);
    c.save();if(fit<1)c.scale(fit,fit,160,y);
    RectF card=new RectF(left,y,right,y+hh);d.stampBounds=new RectF(card);
    int alpha=Math.round(Math.max(0,Math.min(100,d.opacity))*2.55f);
    Path outline=detailedOutline(card,d);
    p.setColor(alpha<<24|(matchingDetailedBackground(d.detailedAccent)&0xffffff));c.drawPath(outline,p);
    drawDetailedAccent(c,p,card,d,alpha,map&&!pinnedTop?!mapLeft:!d.ar);
    float at=y+DETAIL_INSET;
    if(d.date){
      p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(21);p.setTextAlign(d.ar?Paint.Align.RIGHT:Paint.Align.LEFT);p.setShadowLayer(1.4f,0,1f,Color.BLACK);
      if(d.ar){
        String time=formatTime(d);
        android.text.TextPaint clockPaint=new android.text.TextPaint(p);clockPaint.setTextAlign(Paint.Align.LEFT);clockPaint.setTextScaleX(Math.min(1,(textW-1)/Math.max(1,android.text.Layout.getDesiredWidth(time,clockPaint))));
        android.text.StaticLayout clock=detailedRow(time,clockPaint,textW);
        detailedText(c,clock,textL,textR,at,true);
        android.text.StaticLayout day=fitStampRow(formatDate(d),tp,textW,true);
        detailedText(c,day,textL,textR,at+23,true);
      }else{
        String time=formatTime(d);p.setTextScaleX(Math.min(1,textW/Math.max(1,p.measureText(time))));c.drawText(time,textL,at+16,p);p.setTextScaleX(1);
        android.text.StaticLayout day=detailedRow(formatDate(d),tp,textW);
        detailedText(c,day,textL,textR,at+23,false);
      }
      p.clearShadowLayer();
      if(!rows.isEmpty()){
        p.setColor(Math.round(alpha*(104f/255f))<<24|0xffffff);c.save();c.clipPath(outline);
        c.drawRect(textL,at+40,textR,at+41,p);c.restore();
      }
      at+=heading;
    }
    for(int i=0;i<layouts.size();i++){
      android.text.StaticLayout l=layouts.get(i);float x=detailedText(c,l,textL,textR,at,d.ar);
      if(i==note)d.noteRect=textHit(l,x,at);if(i==project)d.projectRect=textHit(l,x,at);
      at+=l.getHeight()+4;
    }
    if(map&&!pinnedTop){float my=card.centerY()-mapSide/2;paintMap(c,p,d,new RectF(mx,my,mx+mapSide,my+mapSide));}
    if(qr){float qx=d.ar?innerL:map&&!pinnedTop?mx+mapSide-qrSide:innerR-qrSide;stampQr(c,p,d,new RectF(qx,y-extra,qx+qrSide,y-DETAIL_GAP));}
    c.restore();scaleStampRects(d,fit,y);
    if(pinnedTop){float x=mapLeft?d.mediaLeft+pinnedInset:d.mediaRight-pinnedInset-pinnedWidth;paintMap(c,p,d,new RectF(x,pinnedInset,x+pinnedWidth,pinnedInset+pinnedWidth));}
    drawMarks(c,d,p,h,y,hh*fit);
  }
  private static android.text.StaticLayout detailedRow(String s,android.text.TextPaint p,int w){
    return android.text.StaticLayout.Builder.obtain(s,0,s.length(),p,w).setIncludePad(false).setMaxLines(1).setEllipsize(android.text.TextUtils.TruncateAt.END).setTextDirection(android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL).build();
  }
  static android.text.StaticLayout fitStampRow(String s,android.text.TextPaint base,int width,boolean rtl){
    android.text.TextPaint p=new android.text.TextPaint(base);
    float demand=android.text.Layout.getDesiredWidth(s,p);if(demand>width-1)p.setTextSize(base.getTextSize()*Math.max(.76f,(width-1)/Math.max(1,demand)));
    return android.text.StaticLayout.Builder.obtain(s,0,s.length(),p,Math.max(1,width)).setIncludePad(false).setTextDirection(rtl?android.text.TextDirectionHeuristics.RTL:android.text.TextDirectionHeuristics.LTR).setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL).build();
  }
  private static float detailedText(Canvas c,android.text.StaticLayout l,float left,float right,float y,boolean rtl){
    float x=(rtl?right-l.getLineWidth(0):left)-l.getLineLeft(0);c.save();c.translate(x,y);l.draw(c);c.restore();return x;
  }
  private static Path detailedOutline(RectF r,Data d){
    Path p=new Path();if(d.asymmetric)p.addRoundRect(r,d.ar?new float[]{3,3,25,25,3,3,25,25}:new float[]{25,25,3,3,25,25,3,3},Path.Direction.CW);else p.addRoundRect(r,d.square?0:9,d.square?0:9,Path.Direction.CW);return p;
  }
  private static void drawDetailedAccent(Canvas c,Paint p,RectF r,Data d,int alpha,boolean left){
    float b=2, a=left?r.left+b:r.right-b;
    float sign=left?1:-1;
    float rTop=d.asymmetric?(left!=d.ar?25:3):d.square?0:9;
    float rBottom=d.asymmetric?(left!=d.ar?3:25):d.square?0:9;
    Path line=new Path();
    if(rTop>b){line.moveTo(a+sign*(rTop-b),r.top+b);line.quadTo(a,r.top+b,a,r.top+rTop);}else line.moveTo(a,r.top);
    line.lineTo(a,r.bottom-rBottom);
    if(rBottom>b)line.quadTo(a,r.bottom-b,a+sign*(rBottom-b),r.bottom-b);else line.lineTo(a,r.bottom);
    c.save();c.clipPath(detailedOutline(r,d));p.setColor(d.detailedAccent);p.setAlpha(alpha);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);c.drawPath(line,p);p.setStyle(Paint.Style.FILL);c.restore();
  }
  static void drawAlternate(Canvas c,Data d,Paint p,float h,boolean map){
    boolean qr=d.qr!=null;
    float left=9,right=311,mapW=65+d.mapSize*.35f,qrW=d.qrPercent>0?qrWidth(map?mapW+2:mapW,d.qrPercent):map?36:mapW;
    boolean satellite=map&&d.mapMode==1&&d.imagerySource==0;
    float mediaW=map?mapW:qr?qrW:0, mediaH=map?(mapW+(qr?qrW+5:0)):qr?qrW:0;
    boolean compact=d.compactLandscape&&d.open&&!d.top&&h<320;
    int textW=(int)(right-left-(compact?mapW+12:mediaW>0?mediaW+12:0));
    float textX=d.ar?right-textW:left;
    android.text.TextPaint tp=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);tp.setColor(Color.WHITE);tp.setTextSize(9+d.font*.058f);tp.setShadowLayer(1.5f,0,1,Color.BLACK);
    ArrayList<android.text.StaticLayout> details=new ArrayList<>();int note=-1,coord=-1,project=-1;float detailsH=0;
    tp.setShadowLayer(.65f,0,.65f,0x99212a33);
    java.util.ArrayList<String> fl=new java.util.ArrayList<>();fl.add(d.showAddress?d.address:null);
    int projectRow=hasProject(d)?fl.size():-1;fl.addAll(extraLines(d));int coordinateRow=fl.size();
    fl.add(d.showCoords?(d.coords==null?(d.ar?"الموقع غير متاح":"Location unavailable"):(d.ar?"الإحداثيات: ":"Coordinate: ")+"\u2066"+d.coords+"\u2069"):null);
    fl.add(d.showNote?d.note:null);
    String[] fields=fl.toArray(new String[0]);
    for(int i=0;i<fields.length;i++){String value=fields[i];if(value==null||value.isEmpty())continue;
      android.text.StaticLayout layout=i==0||i==projectRow?fitStampRow(value,tp,textW-(i>0?8:0),d.ar):android.text.StaticLayout.Builder.obtain(value,0,value.length(),tp,textW-(i>0?8:0)).setIncludePad(false).setMaxLines(i==0?Integer.MAX_VALUE:1).setEllipsize(i==0?null:android.text.TextUtils.TruncateAt.END).setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL).setTextDirection(d.ar?android.text.TextDirectionHeuristics.RTL:android.text.TextDirectionHeuristics.LTR).build();
      if(i==projectRow)project=details.size();if(i==coordinateRow)coord=details.size();if(i==fields.length-1)note=details.size();details.add(layout);detailsH+=layout.getHeight()+4;
    }
    if(!d.date&&!map&&!qr&&details.isEmpty()){drawMarks(c,d,p,h,0,0);return;}
    float heading=d.date?51:0;
    boolean grouped=coord>=0||note>=0;
    if(grouped)detailsH+=6+(coord>=0&&note>=0?5:0);
    float textH=heading+detailsH,block=d.splitMedia?textH:Math.max(textH,mediaH);
    if(compact){
      drawCompactLandscape(c,d,p,h,map,satellite,qr,mapW,qrW,mediaH,textW,textH,heading,details,coord,note,project);
      return;
    }
    float minY=12+d.insetTop,maxY=h-12-d.insetBottom;
    float fit=fitStamp(minY,maxY,block);
    float y=d.top?minY:Math.max(minY,maxY-block*fit);
    d.stampBounds=new RectF(left,y,right,y+block);
    if(!d.splitMedia)drawMarks(c,d,p,h,y,block*fit);
    c.save();if(fit<1)c.scale(fit,fit,160,y);
    float base=d.top?y:y+block-textH;
    drawOpenDetails(c,d,p,textX,textW,base,heading,details,coord,note,project);
    float my=d.top?y:y+block-(map?mapW:qrW),mx=d.ar?left:right-(map?mapW:qrW);
    if(map&&!d.splitMedia){p.setColor(Color.WHITE);c.drawRect(mx-1,my-1,mx+mapW+1,my+mapW+1,p);paintMap(c,p,d,new RectF(mx,my,mx+mapW,my+mapW));}
    if(satellite&&!d.splitMedia){
      if(d.livePreview){float iconLeft=d.ar?mx:mx+mapW-41;float iconTop=my-47;d.mapInfoRect=new RectF(iconLeft,iconTop,iconLeft+41,iconTop+41);}
      drawSatelliteEdgeCredit(c,p,new RectF(mx,my,mx+mapW,my+mapW));
    }
    if(qr&&!d.splitMedia){float qx=d.ar?left:map&&d.qrPercent>0?qrLeft(mx+mapW+1,qrW):right-qrW,qy=map?(d.top?my+mapW+5:my-qrW-5):my;stampQr(c,p,d,new RectF(qx,qy,qx+qrW,qy+qrW));}
    c.restore();
    scaleStampRects(d,fit,y);
    if(d.splitMedia){drawPinnedMedia(c,d,p,h,map,mapW,qr,Math.min(qrW,mapW),satellite);drawMarks(c,d,p,h,y,block*fit);}
  }
  private static void drawOpenDetails(Canvas c,Data d,Paint p,float textX,int textW,float base,float heading,ArrayList<android.text.StaticLayout> details,int coord,int note,int project){
    if(d.date)drawOpenClock(c,p,d,textX,textW,base);
    float at=base+heading;
    boolean grouped=coord>=0||note>=0;
    int groupStart=coord>=0?coord:note;
    for(int i=0;i<details.size();i++){
      android.text.StaticLayout lay=details.get(i);boolean shaded=i==coord||i==note;float x=textX+(shaded?4:0);
      if(grouped&&i==groupStart){
        float groupHeight=6+lay.getHeight()+4;
        if(coord>=0&&note>=0)groupHeight+=details.get(note).getHeight()+9;
        int opaque=0x4dffffff,fade=0x13ffffff;
        p.setShader(new LinearGradient(d.ar?textX+textW:textX,0,d.ar?textX:textX+textW,0,opaque,fade,Shader.TileMode.CLAMP));
        c.drawRoundRect(textX,at-1,textX+textW,at+groupHeight-1,3,3,p);p.setShader(null);at+=4;
      }
      c.save();c.translate(x,at);lay.draw(c);c.restore();if(i==note)d.noteRect=new RectF(textX,at-2,textX+textW,at+lay.getHeight()+2);if(i==project)d.projectRect=textHit(lay,x,at);at+=lay.getHeight()+4;
      if(i==coord&&note>=0)at+=5;
    }
  }
  // The preview and the encoded photo both normalize against the actual capture rectangle.
  private static void drawCompactLandscape(Canvas c,Data d,Paint p,float h,boolean map,boolean satellite,boolean qr,float mapW,float qrW,float mediaH,int textW,float textH,float heading,ArrayList<android.text.StaticLayout> details,int coord,int note,int project){
    final float edge=4.5f,mediaEdge=6;
    float textScale=Math.min(.53f,Math.max(1,h*.52f)/Math.max(1,textH));
    float mediaScale=Math.min(.58f,Math.max(1,h*.54f)/Math.max(1,mediaH));
    float tx=d.ar?320-edge-textW*textScale:edge,ty=h-5-textH*textScale;
    float mediaW=map?mapW:qr?qrW:0;
    float mx=d.ar?mediaEdge:320-mediaEdge-mediaW*mediaScale,my=h-mediaEdge-mediaH*mediaScale;
    if(textH>0)d.landscapeTextBounds=new RectF(tx,ty,tx+textW*textScale,h-5);
    if(mediaH>0)d.landscapeMediaBounds=new RectF(mx-mediaScale,my-mediaScale,mx+(mediaW+1)*mediaScale,h-mediaEdge+mediaScale);
    if(d.landscapeTextBounds!=null)d.stampBounds=new RectF(d.landscapeTextBounds);
    if(d.landscapeMediaBounds!=null&&!d.splitMedia){if(d.stampBounds==null)d.stampBounds=new RectF(d.landscapeMediaBounds);else d.stampBounds.union(d.landscapeMediaBounds);}
    boolean live=d.livePreview;d.livePreview=false;
    try{
      if(!d.splitMedia)drawMarks(c,d,p,h,d.stampBounds==null?0:d.stampBounds.top,d.stampBounds==null?0:d.stampBounds.height());
      if(textH>0){c.save();c.translate(tx,ty);c.scale(textScale,textScale);drawOpenDetails(c,d,p,0,textW,0,heading,details,coord,note,project);c.restore();}
      for(RectF r:new RectF[]{d.noteRect,d.projectRect})if(r!=null)r.set(tx+r.left*textScale,ty+r.top*textScale,tx+r.right*textScale,ty+r.bottom*textScale);
      if(d.splitMedia){drawPinnedMedia(c,d,p,h,map,mapW*mediaScale,qr,Math.min(qrW,mapW)*mediaScale,satellite);drawMarks(c,d,p,h,d.stampBounds==null?0:d.stampBounds.top,d.stampBounds==null?0:d.stampBounds.height());}
      else if(mediaH>0){
        c.save();c.translate(mx,my);c.scale(mediaScale,mediaScale);
        if(qr){float qx=d.ar?0:d.qrPercent>0?qrLeft(mediaW+(map?1:0),qrW):mediaW-qrW;stampQr(c,p,d,new RectF(qx,0,qx+qrW,qrW));}
        if(map){float y=mediaH-mapW;RectF mapBox=new RectF(0,y,mapW,y+mapW);
          p.setColor(Color.WHITE);c.drawRoundRect(-1,y-1,mapW+1,y+mapW+1,2,2,p);
          c.save();Path rounded=new Path();rounded.addRoundRect(mapBox,1.2f,1.2f,Path.Direction.CW);c.clipPath(rounded);
          paintMap(c,p,d,mapBox);if(satellite)drawSatelliteEdgeCredit(c,p,mapBox);c.restore();
        }
        c.restore();
        moveMediaRect(d.mapBox,mx,my,mediaScale);moveMediaRect(d.qrBox,mx,my,mediaScale);
      }
    }finally{d.livePreview=live;}
  }
  private static void moveMediaRect(RectF r,float x,float y,float scale){if(r!=null)r.set(x+r.left*scale,y+r.top*scale,x+r.right*scale,y+r.bottom*scale);}
  private static float fitStamp(float minY,float maxY,float height){return Math.min(1,Math.max(1,maxY-minY)/Math.max(1,height));}
  private static void scaleStampRects(Data d,float fit,float y){if(fit<1){scaleAboutStamp(d.stampBounds,fit,y);scaleAboutStamp(d.noteRect,fit,y);scaleAboutStamp(d.projectRect,fit,y);scaleAboutStamp(d.mapInfoRect,fit,y);scaleAboutStamp(d.mapBox,fit,y);scaleAboutStamp(d.qrBox,fit,y);}}
  private static void scaleAboutStamp(RectF r,float fit,float y){if(r!=null)r.set(160+(r.left-160)*fit,y+(r.top-y)*fit,160+(r.right-160)*fit,y+(r.bottom-y)*fit);}
  private static void drawOpenClock(Canvas c,Paint p,Data d,float textX,int textW,float base){
    String full=formatTime(d),digits=full,suffix="";
    if(d.timeFormat==1){int space=full.indexOf(' ');if(space>0){digits=full.substring(0,space);suffix=full.substring(space+1).trim();}}
    String date=d.dateFormat==0?new SimpleDateFormat("d MMM yyyy",d.locale).format(new Date(d.time)):formatDate(d);
    String day=new SimpleDateFormat("EEE",d.locale).format(new Date(d.time));
    p.setTypeface(Typeface.DEFAULT);p.setTextSize(11);p.setTextScaleX(1);float dayDateW=Math.max(p.measureText(date),p.measureText(day));
    p.setTextSize(14);float suffixW=suffix.isEmpty()?0:4+p.measureText(suffix);
    Typeface face=d.openClock!=null?d.openClock:Typeface.create("sans-serif-condensed",Typeface.BOLD);
    p.setTypeface(face);p.setTextSize(48);p.setTextScaleX(.74f);float digitsW=p.measureText(digits);
    float dateLimit=Math.max(24,textW*.56f);
    float allocatedDate=Math.min(dayDateW,dateLimit);
    float fit=Math.max(.10f,Math.min(1,(textW-allocatedDate-suffixW-12)/Math.max(1,digitsW)));
    float clockW=digitsW*fit+suffixW;
    if(d.ar){
      float right=textX+textW,clockStart=right-clockW;
      p.setColor(Color.WHITE);p.setTextAlign(Paint.Align.RIGHT);p.setTextScaleX(.74f*fit);p.setShadowLayer(.45f,0,.5f,0xa3212a33);
      c.drawText(digits,right,base+38,p);
      p.setTextScaleX(1);p.setTypeface(Typeface.DEFAULT);
      if(!suffix.isEmpty()){p.setTextSize(14);c.drawText(suffix,right-digitsW*fit-4,base+36,p);}
      float dateRight=clockStart-11;
      p.setTextSize(11);p.setTextScaleX(Math.min(1,allocatedDate/Math.max(1,dayDateW)));
      c.drawText(date,dateRight,base+15,p);c.drawText(day,dateRight,base+38,p);
      p.setTextScaleX(1);p.clearShadowLayer();p.setColor(d.openAccent);c.drawRect(dateRight+5,base+4,dateRight+7,base+40,p);return;
    }
    float x=textX;
    p.setColor(Color.WHITE);p.setTextScaleX(.74f*fit);p.setTextAlign(Paint.Align.LEFT);p.setShadowLayer(.45f,0,.5f,0xa3212a33);
    c.drawText(digits,x,base+38,p);
    p.setTextScaleX(1);p.setTypeface(Typeface.DEFAULT);
    if(!suffix.isEmpty()){p.setTextSize(14);c.drawText(suffix,x+digitsW*fit+4,base+36,p);}
    float dx=x+clockW+11;
    p.setTextSize(11);p.setTextScaleX(Math.min(1,allocatedDate/Math.max(1,dayDateW)));
    c.drawText(date,dx,base+15,p);c.drawText(day,dx,base+38,p);
    p.setTextScaleX(1);p.clearShadowLayer();p.setColor(d.openAccent);c.drawRect(dx-7,base+4,dx-5,base+40,p);
  }
  static void drawSatelliteEdgeCredit(Canvas c,Paint p,RectF map){
    String[] rows={"EOxCloudless https://cloudless.eox.at","by EOX IT Services GmbH (Contains modified","Copernicus Sentinel data 2016) · CC BY 4.0"};
    float size=5.7f,step=6f;
    p.setTypeface(Typeface.create("sans-serif-condensed",Typeface.NORMAL));p.setTextSize(size);p.setTextAlign(Paint.Align.LEFT);
    float top=map.bottom-rows.length*step-1;
    c.save();c.clipRect(map);
    p.setShader(new LinearGradient(0,top-4,0,top+3,0x00101923,0xaa101923,Shader.TileMode.CLAMP));
    c.drawRect(map.left,top-4,map.right,map.bottom,p);p.setShader(null);
    p.setColor(Color.WHITE);p.setShadowLayer(1f,0,.6f,Color.BLACK);
    for(int i=0;i<rows.length;i++){p.setTextScaleX(Math.min(1,(map.width()-4)/p.measureText(rows[i])));c.drawText(rows[i],map.left+2,top+size+i*step,p);p.setTextScaleX(1);}
    p.clearShadowLayer();c.restore();
  }
  private static boolean hasProject(Data d){return d.project!=null&&!d.project.isEmpty();}
  private static RectF textHit(android.text.StaticLayout l,float left,float top){return new RectF(left+l.getLineLeft(0)-3,top-2,left+l.getLineRight(0)+3,top+l.getHeight()+2);}
  static java.util.ArrayList<String> extraLines(Data d){java.util.ArrayList<String> out=new java.util.ArrayList<>();if(d.project!=null&&!d.project.isEmpty())out.add(d.project);if(d.altitude!=null)out.add(d.altitude);if(d.compass!=null)out.add(d.compass);if(d.count!=null)out.add(d.count);if(d.tz&&d.date){TimeZone zone=d.zone==null?TimeZone.getDefault():d.zone;int minutes=zone.getOffset(d.time)/60000;String offset=String.format(Locale.US,"GMT%s%02d:%02d",minutes<0?"-":"+",Math.abs(minutes)/60,Math.abs(minutes)%60);String name=zone.getDisplayName(zone.inDaylightTime(new Date(d.time)),TimeZone.SHORT,d.locale);out.add(name.startsWith("GMT")||name.equals("UTC")?offset:offset+" · "+name);}return out;}
  static String formatDate(Data d){String[] formats={d.ar?"EEEE، d MMMM yyyy":"EEEE, d MMMM yyyy","dd/MM/yyyy","yyyy-MM-dd","MM/dd/yyyy"};int index=Math.max(0,Math.min(formats.length-1,d.dateFormat));return new SimpleDateFormat(formats[index],d.locale).format(new Date(d.time));}
  static String formatTime(Data d){String[] formats={"HH:mm","h:mm a","HH:mm:ss"};int index=Math.max(0,Math.min(formats.length-1,d.timeFormat));SimpleDateFormat format=new SimpleDateFormat(formats[index],d.ar&&!d.simple?Locale.forLanguageTag("ar-u-nu-arab"):index==1?d.locale:Locale.US);if(d.zone!=null)format.setTimeZone(d.zone);return format.format(new Date(d.time));}
  static final int CORNER_AUTO=4;
  static boolean hasCustomLogo(Data d){return d.logo!=null&&d.logoOpacity>0;}
  static int customCorner(Data d){
    int preferred=d.corner>=0&&d.corner<CORNER_AUTO?d.corner:d.splitMedia||d.top?2:0;
    return preferred==d.mapCorner?preferred^1:preferred;
  }
  static int brandCorner(Data d){return hasCustomLogo(d)?customCorner(d)^1:d.top?3:1;}
  static void drawMarks(Canvas c,Data d,Paint p,float h,float cardY,float cardH){
    float top=Math.max(8,d.logoTopReserve),bottom=h-13-d.logoBottomReserve;
    if(d.logoTopReserve==0&&d.logoBottomReserve==0)bottom-=d.insetBottom;
    if(cardH>0){if(d.top)top=Math.max(top,cardY+cardH+8);else bottom=Math.min(bottom,cardY-8);}
    if(hasCustomLogo(d)){
      float scale=Math.min(70f/d.logo.getWidth(),37f/d.logo.getHeight())*Math.max(1,d.logoSize)/100f;
      int corner=customCorner(d);float width=scale*d.logo.getWidth();
      d.customLogoBox=markBounds(d,d.logo,corner,top,mediaClearBottom(d,corner,bottom,width),width);
      if(d.customLogoBox!=null)paintMark(c,p,d.logo,d.customLogoBox,Math.round(d.logoOpacity*2.55f));
    }
    if(d.brand==null)return;
    int preferred=brandCorner(d);float width=d.open?76f:92.5f;
    for(int corner:new int[]{preferred,preferred^2,preferred^3,preferred^1}){
      if(d.splitMedia&&d.mapBox!=null&&d.mapCorner==corner)continue;
      RectF candidate=markBounds(d,d.brand,corner,top,mediaClearBottom(d,corner,bottom,width),width);
      if(candidate==null||overlaps(candidate,d.customLogoBox)||overlaps(candidate,d.mapBox)||overlaps(candidate,d.qrBox)||overlaps(candidate,d.stampBounds))continue;
      d.brandLogoBox=candidate;paintMark(c,p,d.brand,candidate,BRAND_ALPHA);break;
    }
  }
  static boolean overlaps(RectF mark,RectF obstacle){return obstacle!=null&&RectF.intersects(mark,obstacle);}
  static float mediaClearBottom(Data d,int corner,float bottom,float width){
    if(!d.splitMedia||corner<2)return bottom;
    float x=logoX(d,corner,width),right=x+width;
    if(d.qrBox!=null&&right>d.qrBox.left-5&&x<d.qrBox.right+5)bottom=Math.min(bottom,d.qrBox.top-6);
    if(!d.mapAtTop&&d.mapBox!=null&&right>d.mapBox.left-5&&x<d.mapBox.right+5)bottom=Math.min(bottom,d.mapBox.top-6);
    return bottom;
  }
  static float logoX(Data d,int corner,float width){
    float l=d.splitMedia?d.mediaLeft:0,r=d.splitMedia&&d.mediaRight>0?d.mediaRight:320;
    return corner%2==0?l+13:r-13-width;
  }
  static RectF markBounds(Data d,Bitmap b,int corner,float top,float bottom,float w){
    float h=w*b.getHeight()/b.getWidth(),x=logoX(d,corner,w),y=corner<2?top:bottom-h;
    return y<top||y+h>bottom?null:new RectF(x,y,x+w,y+h);
  }
  static void paintMark(Canvas c,Paint p,Bitmap bitmap,RectF box,int alpha){p.setAlpha(alpha);c.drawBitmap(bitmap,null,box,p);p.setAlpha(255);}

}
