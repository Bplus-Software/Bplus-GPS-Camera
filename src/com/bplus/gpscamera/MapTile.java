package com.bplus.gpscamera;
import android.graphics.*;
import java.io.*;
import java.net.*;
final class MapTile {
  static final String CREDIT="© OpenStreetMap contributors";
  static String credit(int mode){
    if(mode==SatelliteReview.MODE)return SatelliteReview.CREDIT;
    String satellite="EOxCloudless cloudless.eox.at\nby EOX IT Services GmbH\nContains modified Copernicus\nSentinel data 2016 · CC BY 4.0";
    if(mode==3)return "Map data: © OpenStreetMap\ncontributors, SRTM\nStyle: © OpenTopoMap (CC BY-SA)\nopentopomap.org/about";
    if(mode==1)return satellite;
    if(mode==2)return OnlineMap.ROADS+"\n"+satellite;
    if(mode==OnlineMap.RELIEF)return OnlineMap.ROADS+"\n"+OnlineMap.DEM;
    return OnlineMap.ROADS;
  }
  static final int DETAILED_CROP_SIDE=320;
  static int detailedTileZoom(int preset){return 15+Math.max(0,Math.min(2,preset));}
  static boolean detailedMode(int mode){return mode==0||mode==3||mode==OnlineMap.RELIEF;}
  static int presetCropSide(int mode,int preset){
    return detailedMode(mode)?DETAILED_CROP_SIDE:(mode==SatelliteReview.MODE?192:80)>>Math.max(0,Math.min(2,preset));
  }
  static Bitmap loadDetailedPreset(File cache,double lat,double lon,int mode,int preset)throws IOException{
    if(!detailedMode(mode))throw new IllegalArgumentException("Not a detailed map mode");
    return loadCrop(cache,lat,lon,mode,detailedTileZoom(preset),DETAILED_CROP_SIDE);
  }
  static Bitmap normalizeCrop(Bitmap bitmap,int side){if(side==192)return bitmap;Bitmap resized=Bitmap.createScaledBitmap(bitmap,192,192,true);if(resized!=bitmap)bitmap.recycle();return resized;}
  static Bitmap load(File cache,double lat,double lon) throws IOException {return load(cache,lat,lon,0);}
  static Bitmap load(File cache,double lat,double lon,int mode) throws IOException {return load(cache,lat,lon,mode,192);}
  static Bitmap load(File cache,double lat,double lon,int mode,int side) throws IOException {
    return normalizeCrop(loadCrop(cache,lat,lon,mode,(mode==0||mode==3)?15:13,side),side);
  }
  private static Bitmap loadCrop(File cache,double lat,double lon,int mode,int z,int side)throws IOException{
    final int n=1<<z;
    double dx=Geo.worldX(lon,z)*256,dy=Geo.worldY(lat,z)*256;
    int ox=(int)Math.floor(dx-side/2.),oy=(int)Math.floor(dy-side/2.);
    Bitmap out=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888); Canvas c=new Canvas(out);c.drawColor(0xffd9e4ef);
    for(int ty=Math.floorDiv(oy,256);ty<=Math.floorDiv(oy+side-1,256);ty++)for(int tx=Math.floorDiv(ox,256);tx<=Math.floorDiv(ox+side-1,256);tx++) {
      if(ty<0||ty>=n)continue;
      int x=Math.floorMod(tx,n);c.drawBitmap(tile(cache,z,x,ty,(mode==0||mode==3)?mode:1),tx*256-ox,ty*256-oy,null);
    }
    return out;
  }
  private static Bitmap tile(File cache,int z,int x,int y,int layer) throws IOException {
    File dir=new File(cache,"osm"); if(!dir.exists())dir.mkdirs();
    File file=new File(dir,(layer==0?"":layer+"_")+z+"_"+x+"_"+y+".png");
    long now=System.currentTimeMillis();
    if(file.isFile()&&now-file.lastModified()<7L*24*3600*1000){Bitmap b=BitmapFactory.decodeFile(file.getPath());if(b!=null)return b;}
    String uri=layer==0?"https://tile.openstreetmap.org/"+z+"/"+x+"/"+y+".png":layer==3?"https://tile.opentopomap.org/"+z+"/"+x+"/"+y+".png":"https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless_3857/default/GoogleMapsCompatible/"+z+"/"+y+"/"+x+".jpg";
    HttpURLConnection conn=(HttpURLConnection)new URL(uri).openConnection();
    conn.setInstanceFollowRedirects(false); conn.setConnectTimeout(3500);conn.setReadTimeout(3500);conn.setRequestProperty("User-Agent","Bplus-GpsCamera/1.0.3 (+https://github.com/Bplus-Software)");
    try {
      if(conn.getResponseCode()!=200)throw new IOException("Map unavailable");
      byte[] data; try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
        byte[] buf=new byte[8192]; int len; while((len=in.read(buf))!=-1){if(out.size()+len>1048576)throw new IOException("Tile too large");out.write(buf,0,len);}data=out.toByteArray();
      }
      Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length);if(b==null||b.getWidth()!=256||b.getHeight()!=256)throw new IOException("Invalid tile");
      try(FileOutputStream out=new FileOutputStream(file)){out.write(data);}
      File[] files=dir.listFiles();if(files!=null&&files.length>120){java.util.Arrays.sort(files,java.util.Comparator.comparingLong(File::lastModified));for(int i=0;i<files.length-100;i++)files[i].delete();}
      return b;
    } finally {conn.disconnect();}
  }
}
