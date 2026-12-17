package com.bplus.gpscamera;
import java.util.Locale;
final class Geo {
  static String axis(double v, int kind, boolean latitude) {
    double a=Math.abs(v); String sign=(v<0?"−":"");
    if(kind==0) return String.format(Locale.US,"%s%.5f°",sign,a);
    long ticks=Math.round(a*360000); long degrees=ticks/360000; long rem=ticks%360000;
    if(kind==1) {long m=Math.round(a*60000); return String.format(Locale.US,"%s%d° %06.3f′", sign,m/60000,(m%60000)/1000.0);}
    return String.format(Locale.US,"%s%d° %02d′ %05.2f″", sign,degrees,rem/6000,(rem%6000)/100.0);
  }
  static String coordinates(double lat,double lon,int kind){return axis(lat,kind,true)+", "+axis(lon,kind,false);}
  static double worldX(double lon,int z){return (lon+180)/360*(1<<z);}
  static double worldY(double lat,int z){double r=Math.toRadians(Math.max(-85.05112878,Math.min(85.05112878,lat)));return (1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*(1<<z);}
}
