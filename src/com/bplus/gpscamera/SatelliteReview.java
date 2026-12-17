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

/** Private 2026 Q2 review: only pinned, locally bundled, complete tiles. No provider fallback. */
final class SatelliteReview {
 static final int MODE=5,Z=13,JEDDAH_Z=14,TILE=256,MAX_TILES=432;
 static final String ASSETS="satellite-review/",JEDDAH_ASSETS="satellite-review-jeddah/",CONSENT="satelliteReviewQ2LocalConsent";
 static final String CREDIT="Contains modified Copernicus Sentinel data 2026";
 static final String SOURCE="https://documentation.dataspace.copernicus.eu/Data/SentinelMissions/Sentinel2.html";
 static final String MOSAICS="https://browser.stac.dataspace.copernicus.eu/collections/sentinel-2-global-mosaics";
 interface Open {InputStream file(String name)throws IOException;}
 final Open open; private Map<Integer,byte[]> baseIndex,jeddahIndex;
 // Tile loading and eviction run on the serial tile executor. These pixels never leave the app.
 final Map<Integer,Bitmap> tiles=new LinkedHashMap<>(17,.75f,true);
 static final class Crop {
  final int x,y,side,z;
  Crop(double lat,double lon,int baseSide){
   double tileX=Geo.worldX(lon,JEDDAH_Z),tileY=Geo.worldY(lat,JEDDAH_Z);
   // Bounded audited Jeddah pack: same ground extent as the former z13 pack.
   boolean nativeDetail=tileX>=9968&&tileX<9984&&tileY>=7174&&tileY<7200;
   z=nativeDetail?JEDDAH_Z:Z;side=nativeDetail?baseSide*2:baseSide;
   x=(int)Math.floor(Geo.worldX(lon,z)*TILE-side/2.);
   y=(int)Math.floor(Geo.worldY(lat,z)*TILE-side/2.);
  }
  String key(){return MODE+":"+z+":"+x+":"+y+":"+side;}
 }
 SatelliteReview(Open open){this.open=open;}
 private static String folder(int z){return z==JEDDAH_Z?JEDDAH_ASSETS:ASSETS;}
 private Map<Integer,byte[]> catalog(int z)throws IOException{
  Map<Integer,byte[]> approved=z==JEDDAH_Z?jeddahIndex:baseIndex;
  if(approved!=null)return approved;
  approved=new HashMap<>();
  try(BufferedReader br=new BufferedReader(new InputStreamReader(open.file(folder(z)+"index.txt"),StandardCharsets.US_ASCII))){
   if(!("2026q2 "+z).equals(br.readLine()))throw new IOException("Unexpected Satellite review index");
   for(String line;(line=br.readLine())!=null;){
    if(approved.size()>=MAX_TILES||!line.matches("[0-9]{1,5} [0-9]{1,5} [0-9a-f]{64}"))throw new IOException("Unexpected Satellite review entry");
    String[] part=line.split(" ");int x=Integer.parseInt(part[0]),y=Integer.parseInt(part[1]);
    if(!inside(z,x,y)||approved.put(key(z,x,y),digestBytes(part[2]))!=null)throw new IOException("Invalid Satellite review tile");
   }
  }
  if(approved.isEmpty())throw new IOException("No Satellite review tiles");
  if(z==JEDDAH_Z)jeddahIndex=approved;else baseIndex=approved;
  return approved;
 }
 private static byte[] digestBytes(String hex){byte[] b=new byte[32];for(int i=0;i<32;i++)b[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);return b;}
 private static int key(int z,int x,int y){return (z<<28)|(y<<14)|x;}
 private static boolean inside(int z,int x,int y){return x>=0&&y>=0&&x<(1<<z)&&y<(1<<z);}
 private static boolean grid(double lat,double lon){return Double.isFinite(lat)&&Double.isFinite(lon)&&lat>-85.05113&&lat<85.05113&&lon>-180&&lon<180;}
 static String requestedKey(double lat,double lon,int side){return grid(lat,lon)?new Crop(lat,lon,side).key():MODE+":outside";}
 Bitmap load(double lat,double lon,int side,BooleanSupplier current)throws IOException {
  if(!grid(lat,lon)||!current.getAsBoolean()||(side!=192&&side!=96&&side!=48))return null;
  Crop c=new Crop(lat,lon,side);side=c.side;int z=c.z;Map<Integer,byte[]> approved=catalog(z);int x0=Math.floorDiv(c.x,TILE),x1=Math.floorDiv(c.x+side-1,TILE),y0=Math.floorDiv(c.y,TILE),y1=Math.floorDiv(c.y+side-1,TILE);
  for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++)if(!inside(z,x,y)||!approved.containsKey(key(z,x,y)))return null;
  Bitmap out=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);boolean complete=false;
  try {
   Canvas canvas=new Canvas(out);
   for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
    if(!current.getAsBoolean())return null;
    int k=key(z,x,y);Bitmap tile=tiles.get(k);
    if(tile==null){tile=read(z,x,y,approved.get(k));tiles.put(k,tile);if(tiles.size()>16){java.util.Iterator<Bitmap> it=tiles.values().iterator();it.next().recycle();it.remove();}}
    canvas.drawBitmap(tile,x*TILE-c.x,y*TILE-c.y,null);
   }
   if(!current.getAsBoolean())return null;
   Bitmap result=z==JEDDAH_Z?out:MapTile.normalizeCrop(out,side);complete=true;return result;
  }finally{if(!complete&&!out.isRecycled())out.recycle();}
 }
 private Bitmap read(int z,int x,int y,byte[] expected)throws IOException {
  byte[] pixels;
  try(InputStream in=open.file(folder(z)+x+"-"+y+".jpg");ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
   byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>=0;){if(bytes.size()+n>256*1024)throw new IOException("Oversized tile");bytes.write(buf,0,n);}pixels=bytes.toByteArray();
  }
  try{if(!Arrays.equals(MessageDigest.getInstance("SHA-256").digest(pixels),expected))throw new IOException("Satellite tile hash mismatch");}catch(NoSuchAlgorithmException e){throw new IOException(e);}
  Bitmap image=BitmapFactory.decodeByteArray(pixels,0,pixels.length);
  if(image==null||image.getWidth()!=TILE||image.getHeight()!=TILE){if(image!=null)image.recycle();throw new IOException("Invalid Satellite tile");}
  return image;
 }
}
