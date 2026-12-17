package com.bplus.gpscamera;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Pinned EarthView 2022 Jeddah. Do not use any crop containing an unavailable pixel. */
final class EarthView {
 static final String CREDIT="Satellogic EarthView 2022 · modified\nCC BY 4.0: creativecommons.org/licenses/by/4.0/";
 static final String SOURCE="https://satellogic-earthview.s3.us-west-2.amazonaws.com/index.html", LICENSE="https://creativecommons.org/licenses/by/4.0/";
 static final String ROOT="earthview-jeddah/";
 static final int Z=16,TILE=512, FAULT=0,EARTH=1,SENTINEL=2;
 static final int X0=9968*4,X1=9984*4,Y0=7174*4,Y1=7200*4;
 static final class PixelTile {final byte[] sha;final boolean whole;PixelTile(byte[] sha,boolean whole){this.sha=sha;this.whole=whole;}}
 static final class Crop {
  final int x,y,n;
  Crop(double lat,double lon,int side){SatelliteReview.Crop ref=new SatelliteReview.Crop(lat,lon,side);x=ref.x*8;y=ref.y*8;n=ref.side*8;}
 }
 static boolean jeddah(double lat,double lon){double x=Geo.worldX(lon,Z),y=Geo.worldY(lat,Z);return x>=X0&&x<X1&&y>=Y0&&y<Y1;}
 private final SatelliteReview.Open open;
 private Map<Integer,PixelTile> index;
 private final LinkedHashMap<Integer,Bitmap> cache=new LinkedHashMap<>(25,.75f,true);
 EarthView(SatelliteReview.Open open){this.open=open;}
 private static int key(int x,int y){return (y-Y0)*(X1-X0)+x-X0;}
 private static boolean in(int x,int y){return x>=X0&&x<X1&&y>=Y0&&y<Y1;}
 private Map<Integer,PixelTile> catalog()throws IOException {
  if(index!=null)return index;
  HashMap<Integer,PixelTile> rows=new HashMap<>();
  try(BufferedReader r=new BufferedReader(new InputStreamReader(open.file(ROOT+"index.txt"),StandardCharsets.US_ASCII))){
   if(!"earthview-2022-z16-t512".equals(r.readLine()))throw new IOException("EarthView catalog header");
   for(String s;(s=r.readLine())!=null;){
    if(!s.matches("[0-9]{1,5} [0-9]{1,5} [01] [a-f0-9]{64}")||rows.size()>=(X1-X0)*(Y1-Y0))throw new IOException("EarthView catalog row");
    String[] q=s.split(" ");int x=Integer.parseInt(q[0]),y=Integer.parseInt(q[1]);if(!in(x,y))throw new IOException("EarthView tile outside region");
    byte[] sha=new byte[32];for(int i=0;i<sha.length;i++)sha[i]=(byte)Integer.parseInt(q[3].substring(i*2,i*2+2),16);
    if(rows.put(key(x,y),new PixelTile(sha,"1".equals(q[2])))!=null)throw new IOException("EarthView duplicate tile");
   }
  }
  if(rows.isEmpty())throw new IOException("EarthView empty catalog");return index=rows;
 }
 Bitmap load(double lat,double lon,int side,BooleanSupplier current)throws IOException{
  if(!jeddah(lat,lon)||!current.getAsBoolean()||(side!=192&&side!=96&&side!=48))return null;
  Crop c=new Crop(lat,lon,side);int x0=c.x/TILE,y0=c.y/TILE,x1=(c.x+c.n-1)/TILE,y1=(c.y+c.n-1)/TILE;
  if(!in(x0,y0)||!in(x1,y1))return null;Map<Integer,PixelTile> rows=catalog();
  for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++)if(!rows.containsKey(key(x,y)))return null;
  for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
   if(!current.getAsBoolean())return null;
   PixelTile t=rows.get(key(x,y));if(!t.whole){
    Bitmap bitmap=get(x,y,t);int l=Math.max(0,c.x-x*TILE),r=Math.min(TILE,c.x+c.n-x*TILE),top=Math.max(0,c.y-y*TILE),b=Math.min(TILE,c.y+c.n-y*TILE);
    int w=r-l,h=b-top;int[] a=new int[w*h];bitmap.getPixels(a,0,w,l,top,w,h);for(int rgba:a)if((rgba>>>24)!=255)return null;
   }
  }
  Bitmap out=Bitmap.createBitmap(c.n,c.n,Bitmap.Config.ARGB_8888);boolean done=false;
  try{
   Canvas canvas=new Canvas(out);
   for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
    if(!current.getAsBoolean())return null;
    canvas.drawBitmap(get(x,y,rows.get(key(x,y))),x*TILE-c.x,y*TILE-c.y,null);
   }
   if(!current.getAsBoolean())return null;done=true;return out;
  }finally{if(!done)out.recycle();}
 }
 private Bitmap get(int x,int y,PixelTile t)throws IOException{
  int k=key(x,y);Bitmap got=cache.get(k);if(got!=null)return got;
  byte[] a;
  try(InputStream r=open.file(ROOT+x+"-"+y+".webp");ByteArrayOutputStream b=new ByteArrayOutputStream()){
   byte[] chunk=new byte[8192];for(int n;(n=r.read(chunk))!=-1;){if(b.size()+n>512*1024)throw new IOException("EarthView tile too large");b.write(chunk,0,n);}a=b.toByteArray();
  }
  try{if(!Arrays.equals(t.sha,MessageDigest.getInstance("SHA-256").digest(a)))throw new IOException("EarthView checksum mismatch");}catch(NoSuchAlgorithmException e){throw new IOException(e);}
  Bitmap bitmap=BitmapFactory.decodeByteArray(a,0,a.length);
  if(bitmap==null||bitmap.getWidth()!=TILE||bitmap.getHeight()!=TILE){if(bitmap!=null)bitmap.recycle();throw new IOException("EarthView tile shape");}
  cache.put(k,bitmap);if(cache.size()>20){java.util.Iterator<Bitmap> it=cache.values().iterator();it.next().recycle();it.remove();}return bitmap;
 }
}
