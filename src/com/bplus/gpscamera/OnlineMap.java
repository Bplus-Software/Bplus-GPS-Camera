package com.bplus.gpscamera;

import android.graphics.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.zip.GZIPInputStream;
import org.json.JSONObject;

final class OnlineMap {
 static final int RELIEF=4, SIZE=320;
 static final String ROADS="OpenFreeMap © OpenMapTiles\nData from OpenStreetMap";
 static final String DEM="Terrain Tiles (Mapzen)\nSRTM data courtesy of the\nU.S. Geological Survey";
 static final String ROADS_URL="https://openfreemap.org/";
 static final String DEM_URL="https://registry.opendata.aws/terrain-tiles/";
 static final String TILEJSON="https://tiles.openfreemap.org/planet";
 static final String HEIGHTS="https://elevation-tiles-prod.s3.amazonaws.com/terrarium/15/";
 private String url;
 private long loaded;
 private final LinkedHashMap<String,byte[]> ram=new LinkedHashMap<>(16,.75f,true);
 interface Source {byte[] get(String url,int cap,long deadline) throws IOException;}
 static boolean reliefRegion(double lat,double lon){return (lat>=22.01&&lat<=31.99&&lon>=25.02&&lon<=36.88)||(lat>=16.02&&lat<=32.14&&lon>=34.02&&lon<=55.98);}
 Bitmap compose(int mode,double lat,double lon,int preset,Bitmap satellite,BooleanSupplier live) throws IOException {return compose(mode,lat,lon,preset,satellite,live,this::fetch);}
 Bitmap compose(int mode,double lat,double lon,int preset,Bitmap satellite,BooleanSupplier live,Source src) throws IOException {
  if(!live.getAsBoolean()||(mode==2&&satellite==null)||(mode==RELIEF&&!reliefRegion(lat,lon)))return null;
  long end=android.os.SystemClock.elapsedRealtime()+8500;
  Bitmap map=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(map);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  canvas.drawColor(0xffe8ece8);
  if(mode==2)canvas.drawBitmap(satellite,null,new Rect(0,0,SIZE,SIZE),p);
  if(mode==RELIEF)relief(canvas,lat,lon,preset,live,src,end);
  if(!live.getAsBoolean())return null;
  addRoads(canvas,mode,lat,lon,preset,live,src,end);
  return live.getAsBoolean()?map:null;
 }
 private static int side(int preset){return 320>>Math.max(0,Math.min(2,preset));} // pixels at z15, equivalent to 320 px at z15..17
 private static void check(BooleanSupplier live,long end)throws IOException{if(!live.getAsBoolean()||android.os.SystemClock.elapsedRealtime()>=end)throw new IOException("Stale map request");}
 private void relief(Canvas c,double lat,double lon,int preset,BooleanSupplier live,Source src,long end)throws IOException {
  int w=side(preset),n=w+2,ox=(int)Math.floor(Geo.worldX(lon,15)*256-n/2.),oy=(int)Math.floor(Geo.worldY(lat,15)*256-n/2.);
  double[] heights=new double[n*n];
  for(int ty=oy/256;ty<=(oy+n-1)/256;ty++)for(int tx=ox/256;tx<=(ox+n-1)/256;tx++){
   check(live,end);byte[] data=src.get(HEIGHTS+tx+"/"+ty+".png",350000,end);Bitmap tile=BitmapFactory.decodeByteArray(data,0,data.length);
   if(tile==null||tile.getWidth()!=256||tile.getHeight()!=256)throw new IOException("Bad elevation tile");
   int[] px=new int[65536];tile.getPixels(px,0,256,0,0,256,256);tile.recycle();
   for(int y=Math.max(0,ty*256-oy);y<Math.min(n,(ty+1)*256-oy);y++)for(int x=Math.max(0,tx*256-ox);x<Math.min(n,(tx+1)*256-ox);x++){
    int rgb=px[(oy+y-ty*256)*256+ox+x-tx*256];heights[y*n+x]=((rgb>>16)&255)*256+((rgb>>8)&255)+(rgb&255)/256.-32768;
   }
  }
  double mpp=40075016.686*Math.cos(Math.toRadians(lat))/(256*(1<<15));int[] pixels=new int[w*w];
  for(int y=1;y<=w;y++)for(int x=1;x<=w;x++){
   int i=y*n+x;double a=(heights[i-1]-heights[i+1])/(2*mpp),b=(heights[i+n]-heights[i-n])/(2*mpp),mag=Math.sqrt(a*a+b*b+1);
   double shade=Math.max(0,Math.min(1,((-.224*a+.224*b+.813)/mag-.29)/.65));
   pixels[(y-1)*w+x-1]=Color.rgb((int)(143+98*shade),(int)(125+98*shade),(int)(102+79*shade));
  }
  Paint p=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);Bitmap bmp=Bitmap.createBitmap(pixels,w,w,Bitmap.Config.ARGB_8888);c.drawBitmap(bmp,null,new Rect(0,0,SIZE,SIZE),p);bmp.recycle();
  p.setColor(0xff8e735c);p.setStrokeWidth(.85f);float scale=(float)SIZE/w;
  for(int y=1;y<w;y++)for(int x=1;x<w;x++){
   int i=y*n+x;double[] hs={heights[i],heights[i+1],heights[i+n+1],heights[i+n]};
   double lo=Math.min(Math.min(hs[0],hs[1]),Math.min(hs[2],hs[3])),hi=Math.max(Math.max(hs[0],hs[1]),Math.max(hs[2],hs[3]));
   int level=(int)Math.ceil(lo/40)*40;
   for(;level<hi;level+=40){float sx=Float.NaN,sy=0;
    for(int j=0;j<4;j++){int k=(j+1)%4;if((hs[j]<level)==(hs[k]<level))continue;
     float f=(float)((level-hs[j])/(hs[k]-hs[j]));float xx=(x-.5f+(j==0?f:j==1?1:j==2?1-f:0))*scale,yy=(y-.5f+(j==0?0:j==1?f:j==2?1:1-f))*scale;
     if(Float.isNaN(sx)){sx=xx;sy=yy;}else{c.drawLine(sx,sy,xx,yy,p);sx=Float.NaN;}
    }
   }
  }
 }
 // The same allowlist on every Android version; no regex engine or static pattern to initialize.
 static boolean tileTemplateAllowed(String candidate){
  final String head="https://tiles.openfreemap.org/planet/",tail="/{z}/{x}/{y}.pbf";
  if(candidate==null||!candidate.startsWith(head)||!candidate.endsWith(tail))return false;
  int from=head.length(),to=candidate.length()-tail.length();
  if(to-from<1||to-from>60)return false;
  for(int i=from;i<to;i++){
   char c=candidate.charAt(i);
   if(!(c>='0'&&c<='9'||c>='a'&&c<='z'||c>='A'&&c<='Z'||c=='_'||c=='-'))return false;
  }
  return true;
 }
 private String template(Source src,long end)throws IOException{
  long now=android.os.SystemClock.elapsedRealtime();if(url!=null&&now-loaded<30*60000)return url;
  try{String s=new JSONObject(new String(src.get(TILEJSON,180000,end),StandardCharsets.UTF_8)).getJSONArray("tiles").getString(0);if(!tileTemplateAllowed(s))throw new IOException("Unexpected map endpoint");url=s;loaded=now;return s;}catch(org.json.JSONException e){throw new IOException("Invalid map index",e);}
 }
 private void addRoads(Canvas c,int mode,double lat,double lon,int preset,BooleanSupplier live,Source src,long end)throws IOException {
  String t=template(src,end);int z=14,n=1<<z; double wx=Geo.worldX(lon,z),wy=Geo.worldY(lat,z),span=side(preset)/512.;double sx=wx-span/2,sy=wy-span/2;
  ArrayList<Stroke> strokes=new ArrayList<>();
  ArrayList<RoadName> labels=mode==0?new ArrayList<>():null;
  for(int ty=(int)Math.floor(sy);ty<=Math.floor(sy+span);ty++)for(int tx=(int)Math.floor(sx);tx<=Math.floor(sx+span);tx++){
   if(ty<0||ty>=n)continue; check(live,end);
   String u=t.replace("{z}","14").replace("{x}",Integer.toString(Math.floorMod(tx,n))).replace("{y}",Integer.toString(ty));
   ArrayList<Stroke> tile=mvt(src.get(u,4000000,end),(float)((tx-sx)*SIZE/span),(float)((ty-sy)*SIZE/span),(float)(SIZE/span),mode==RELIEF||mode==0,labels);
   strokes.addAll(tile);
  }
  strokes.sort(Comparator.comparingDouble(s->s.width));Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
  for(Stroke s:strokes){if(s.water){p.setColor(0xff428b98);p.setStrokeWidth(2.6f);}else{p.setStrokeWidth(s.width+2.8f);p.setColor(mode==0?0xff738382:0xff4a382a);}c.drawPath(s.path,p);}
  for(Stroke s:strokes)if(!s.water){p.setStrokeWidth(s.width);p.setColor(s.width>=5.2f?0xffffe9a9:0xfffff6dc);if(s.pathOnly)p.setPathEffect(new DashPathEffect(new float[]{5,3},0));c.drawPath(s.path,p);p.setPathEffect(null);}
  if(labels!=null)drawStreetNames(c,labels);
 }
 static final class Stroke {final Path path;final float width;final boolean water,pathOnly;Stroke(Path p,float w,boolean a,boolean b){path=p;width=w;water=a;pathOnly=b;}}
 static ArrayList<Stroke> mvt(byte[] content,float ox,float oy,float scale,boolean water)throws IOException{
  return mvt(content,ox,oy,scale,water,null);
 }
 private static ArrayList<Stroke> mvt(byte[] content,float ox,float oy,float scale,boolean water,ArrayList<RoadName> labels)throws IOException{
  ArrayList<Stroke> out=new ArrayList<>();Pbf t=new Pbf(content);while(t.more()){int tag=t.num();if(tag==26){Pbf l=t.msg();String name="";int e=4096;ArrayList<Pbf> fs=new ArrayList<>();ArrayList<String> keys=new ArrayList<>(),vals=new ArrayList<>();
   while(l.more()){int k=l.num();switch(k){case 10:name=l.txt();break;case 18:fs.add(l.msg());break;case 26:keys.add(l.txt());break;case 34:Pbf v=l.msg();String a="";while(v.more()){int f=v.num();if(f==10)a=v.txt();else v.skip(f);}vals.add(a);break;case 40:e=l.num();break;default:l.skip(k);}}
   if(e<=0||e>65536)throw new IOException("Bad map extent");
   boolean wet=water&&name.equals("waterway"),names=labels!=null&&name.equals("transportation_name");if(wet||names||name.equals("transportation"))for(Pbf f:fs){
    Pbf tags=null,g=null;int type=0;while(f.more()){int k=f.num();switch(k){case 18:tags=f.msg();break;case 24:type=f.num();break;case 34:g=f.msg();break;default:f.skip(k);}}
    if(type!=2||tags==null||g==null)continue;String cl="",nativeName="",arabic="",english="";
    while(tags.more()){int k=tags.num(),v=tags.num();if(k>=keys.size()||v>=vals.size())continue;String key=keys.get(k),value=vals.get(v);if(key.equals("class"))cl=value;else if(names&&key.equals("name"))nativeName=value;else if(names&&key.equals("name:ar"))arabic=value;else if(names&&(key.equals("name_en")||key.equals("name:en")))english=value;}
    float w;switch(cl){case "motorway":case "trunk":case "primary":w=7;break;case "secondary":case "tertiary":w=5.6f;break;case "minor":case "living_street":w=4.7f;break;case "service":case "track":case "pedestrian":w=3.4f;break;case "path":w=2.8f;break;default:w=0;}
    if(wet&&!(cl.equals("river")||cl.equals("stream")))continue;if(!wet&&w==0)continue;
    String label=names?streetLabel(nativeName.isEmpty()?(arabic.isEmpty()?english:arabic):nativeName):null;
    if(names&&(label==null||labels.size()>=256||(w<4.7f&&!cl.equals("service"))))continue;
    Path p=new Path();long x=0,y=0;boolean began=false;while(g.more()){int command=g.num(),n=command>>>3,op=command&7;if(n<1||n>100000||(op!=1&&op!=2))throw new IOException("Bad map geometry");
     for(int j=0;j<n;j++){int a0=g.num(),b0=g.num();x+=(a0>>>1)^-(a0&1);y+=(b0>>>1)^-(b0&1);if(Math.abs(x)>16L*e||Math.abs(y)>16L*e)throw new IOException("Bad map coordinate");float a=ox+x*scale/e,b=oy+y*scale/e;if(op==1){p.moveTo(a,b);began=true;}else if(began)p.lineTo(a,b);else throw new IOException("Invalid road geometry");}}
    RectF bounds=new RectF();p.computeBounds(bounds,true);if(bounds.right>=0&&bounds.bottom>=0&&bounds.left<=SIZE&&bounds.top<=SIZE){if(names)labels.add(new RoadName(p,label,w));else out.add(new Stroke(p,w,wet,cl.equals("path")));}
   }
  }else t.skip(tag);}return out;
 }
 private static String streetLabel(String name){
  if(name.length()>80)return null;StringBuilder clean=new StringBuilder();
  for(int i=0;i<name.length();i++){
   char ch=name.charAt(i);int type=Character.getType(ch);
   if(Character.isISOControl(ch)||type==Character.LINE_SEPARATOR||type==Character.PARAGRAPH_SEPARATOR)clean.append(' ');
   else if(type!=Character.FORMAT||ch=='\u200c'||ch=='\u200d')clean.append(ch);
  }
  String value=clean.toString().trim();return value.isEmpty()?null:value;
 }
 private static final class RoadName{
  final Path path;final String text;final float priority;
  RoadName(Path p,String t,float w){path=p;text=t;priority=w;}
 }
 private static void drawStreetNames(Canvas canvas,ArrayList<RoadName> names){
  names.sort((a,b)->Float.compare(b.priority,a.priority));
  android.text.TextPaint p=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
  p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(23f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(4f);
  RectF pin=new RectF(132,129,188,187);ArrayList<RectF> placed=new ArrayList<>();HashSet<String> seen=new HashSet<>();
  float[] at=new float[2];
  for(RoadName name:names){
   if(placed.size()==4)break;if(seen.contains(name.text))continue;
   int width=Math.round(android.text.Layout.getDesiredWidth(name.text,p))+3;if(width>SIZE-14)continue;
   android.text.StaticLayout layout=android.text.StaticLayout.Builder.obtain(name.text,0,name.text.length(),p,width)
      .setIncludePad(false).setMaxLines(1).setTextDirection(android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
   if(layout.getLineEnd(0)!=name.text.length())continue;
   PathMeasure line=new PathMeasure(name.path,false);RectF best=null;float bestScore=Float.POSITIVE_INFINITY;
   do {
    float len=line.getLength();if(len<18)continue;int steps=Math.min(48,Math.max(3,(int)(len/16)));
    for(int i=1;i<steps;i++){
     if(!line.getPosTan(len*i/steps,at,null))continue;
     float x=at[0],y=at[1];if(x<7||x>SIZE-7||y<12||y>242)continue;
     float left=x-width/2f;if(left<7||left+width>SIZE-7)continue;
     RectF box=new RectF(left-3,y-layout.getHeight()-5,left+width+3,y+1);
     if(box.top<6||RectF.intersects(box,pin))continue;
     boolean overlaps=false;for(RectF occupied:placed)if(RectF.intersects(occupied,box)){overlaps=true;break;}
     if(overlaps)continue;
     float score=Math.abs(x-160)*.6f+Math.abs(y-131)*.35f;
     if(score<bestScore){best=box;bestScore=score;}
    }
   }while(line.nextContour());
   if(best==null)continue;
   canvas.save();canvas.translate(best.left+3,best.top+2);
   p.setStyle(Paint.Style.STROKE);p.setColor(0xfffafffa);layout.draw(canvas);
   p.setStyle(Paint.Style.FILL);p.setColor(0xff162e37);layout.draw(canvas);canvas.restore();
   placed.add(best);seen.add(name.text);
  }
  if(placed.isEmpty())drawSparseStreetName(canvas,names,p,pin);
 }
 // At close zoom the visible part of a named road may be short or near an edge.
 // Place one original name beside its visible line with a small leader, never on the pin or credits.
 private static void drawSparseStreetName(Canvas canvas,ArrayList<RoadName> names,android.text.TextPaint p,RectF pin){
  float[] at=new float[2];RectF chosen=null;android.text.StaticLayout choice=null;float roadX=0,roadY=0,best=Float.POSITIVE_INFINITY;
  for(RoadName road:names){
   p.setTextSize(22f);float measured=android.text.Layout.getDesiredWidth(road.text,p);
   if(measured>SIZE-36){p.setTextSize(Math.max(16f,22f*(SIZE-36)/measured));measured=android.text.Layout.getDesiredWidth(road.text,p);}
   int width=(int)Math.ceil(measured)+5;if(width>SIZE-18)continue;
   android.text.TextPaint labelPaint=new android.text.TextPaint(p);
   android.text.StaticLayout layout=android.text.StaticLayout.Builder.obtain(road.text,0,road.text.length(),labelPaint,width).setIncludePad(false).setMaxLines(1).setTextDirection(android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).build();
   if(layout.getLineEnd(0)!=road.text.length())continue;
   PathMeasure m=new PathMeasure(road.path,false);do{
    float len=m.getLength();if(len<=0)continue;int steps=Math.min(144,Math.max(3,(int)Math.ceil(len/6)));
    for(int i=0;i<=steps;i++){
     if(!m.getPosTan(len*i/steps,at,null))continue;float x=at[0],y=at[1];
     if(x<5||x>SIZE-5||y<5||y>242||pin.contains(x,y))continue;
     for(int vert:new int[]{-1,1}){
      float left=Math.max(7,Math.min(SIZE-width-7,x-width/2f));
      float top=vert<0?y-layout.getHeight()-11:y+11;
      RectF box=new RectF(left-3,top-2,left+width+3,top+layout.getHeight()+2);
      if(box.top<6||box.bottom>243||RectF.intersects(box,pin))continue;
      float score=Math.abs(x-160)*.45f+Math.abs(y-125)*.3f+Math.abs(x-(left+width/2f))*.2f-road.priority*5f;
      if(score<best){best=score;chosen=new RectF(left,top,left+width,top+layout.getHeight());choice=layout;roadX=x;roadY=y;}
     }
    }
   }while(m.nextContour());
  }
  if(chosen==null)return;
  Paint leader=new Paint(Paint.ANTI_ALIAS_FLAG);leader.setColor(0xff42616a);leader.setStrokeWidth(1.4f);
  float endX=Math.max(chosen.left+4,Math.min(chosen.right-4,roadX));canvas.drawLine(roadX,roadY,endX,roadY<chosen.top?chosen.top-1:chosen.bottom+1,leader);
  canvas.save();canvas.translate(chosen.left,chosen.top);android.text.TextPaint ink=choice.getPaint();ink.setStyle(Paint.Style.STROKE);ink.setColor(0xfffafffa);choice.draw(canvas);ink.setStyle(Paint.Style.FILL);ink.setColor(0xff162e37);choice.draw(canvas);canvas.restore();
 }

 private static final class Pbf {
  final byte[] b;int i;final int end;Pbf(byte[] b){this(b,0,b.length);}Pbf(byte[] b,int i,int e){this.b=b;this.i=i;end=e;}
  boolean more(){return i<end;}int num()throws IOException{long l=var();if(l<0||l>Integer.MAX_VALUE)throw new IOException("Unexpected map integer");return (int)l;}
  long var()throws IOException{long a=0;for(int s=0;s<64;s+=7){if(i>=end)throw new EOFException("Incomplete map data");int q=b[i++]&255;a|=((long)(q&127))<<s;if((q&128)==0)return a;}throw new IOException("Bad map varint");}
  Pbf msg()throws IOException{int n=num(),j=i;advance(n);return new Pbf(b,j,i);}
  String txt()throws IOException{Pbf p=msg();return new String(b,p.i,p.end-p.i,StandardCharsets.UTF_8);}
  void advance(int j)throws IOException{if(j<0||j>end-i)throw new EOFException("Incomplete map field");i+=j;}
  void skip(int k)throws IOException{switch(k&7){case 0:var();break;case 1:advance(8);break;case 2:advance(num());break;case 5:advance(4);break;default:throw new IOException("Bad map field");}}
 }
 private byte[] fetch(String u,int cap,long deadline)throws IOException{
  byte[] hit=ram.get(u);if(hit!=null&&!u.equals(TILEJSON))return hit;
  int wait=(int)Math.min(3200,deadline-android.os.SystemClock.elapsedRealtime());if(wait<1)throw new IOException("Map request timed out");
  HttpURLConnection http=(HttpURLConnection)new URL(u).openConnection();http.setInstanceFollowRedirects(false);http.setConnectTimeout(wait);http.setReadTimeout(wait);http.setRequestProperty("User-Agent","Bplus-GpsCamera/1.0.25 (+https://github.com/Bplus-Software/Bplus-GPS-Camera)");http.setRequestProperty("Accept-Encoding","gzip");
  try{if(http.getResponseCode()!=200)throw new IOException("Online map unavailable");try(InputStream raw=http.getInputStream();InputStream in="gzip".equalsIgnoreCase(http.getContentEncoding())?new GZIPInputStream(raw):raw;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;){if(n+out.size()>cap||android.os.SystemClock.elapsedRealtime()>=deadline)throw new IOException("Map data exceeds limit");out.write(buf,0,n);}byte[] b=out.toByteArray();if(!u.equals(TILEJSON)&&b.length<800000){ram.put(u,b);while(ram.size()>12)ram.remove(ram.keySet().iterator().next());}return b;}}
  finally{http.disconnect();}
 }
}
