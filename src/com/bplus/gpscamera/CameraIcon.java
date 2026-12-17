package com.bplus.gpscamera;
import android.content.Context;
import android.graphics.*;
import android.view.View;
final class CameraIcon extends View {
 final String symbol; int tint=Color.WHITE; String flashMode="off"; boolean flashAvailable=true; final Paint p=new Paint(3);
 CameraIcon(Context c,String symbol){super(c);this.symbol=symbol;setFocusable(true);}
 void head(Canvas c,double x,double y,double deg,double u,double v){double a=Math.toRadians(deg),dx=Math.cos(a),dy=Math.sin(a),px=-dy,py=dx;Path q=new Path();q.moveTo((float)(x+dx*u),(float)(y+dy*u));q.lineTo((float)(x+px*v),(float)(y+py*v));q.lineTo((float)(x-px*v),(float)(y-py*v));q.close();p.setStyle(Paint.Style.FILL);c.drawPath(q,p);p.setStyle(Paint.Style.STROKE);}
 void path(Canvas c,float... xy){Path q=new Path();q.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)q.lineTo(xy[i],xy[i+1]);c.drawPath(q,p);}
 @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();float r=getResources().getDisplayMetrics().density;float scale=Math.min(Math.min(getWidth(),getHeight())/28f,r*(symbol.equals("flip")?1.40f:1.12f));c.translate((getWidth()-24*scale)/2,(getHeight()-24*scale)/2);c.scale(scale,scale);p.setColor(tint);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
  switch(symbol){
  case "bulb":
   Path bulb=new Path();bulb.moveTo(8,17);bulb.lineTo(8,15.5f);bulb.cubicTo(8,13,5,12.5f,5,8.8f);bulb.cubicTo(5,5,8,2.6f,12,2.6f);bulb.cubicTo(16,2.6f,19,5,19,8.8f);bulb.cubicTo(19,12.5f,16,13,16,15.5f);bulb.lineTo(16,17);bulb.close();c.drawPath(bulb,p);path(c,9,20,15,20);path(c,10.5f,22,13.5f,22);break;
  case "flash":if(!flashAvailable)p.setColor(0xffbdc5ce);else if(!flashMode.equals("off"))p.setColor(0xffffcf83);path(c,13,2,4,13,11,13,10,22,20,10,13,10,13,2);if(flashMode.equals("off"))path(c,3,3,21,21);break;
  case "flashauto":if(!flashAvailable)p.setColor(0xffbdc5ce);else if(!flashMode.equals("off"))p.setColor(0xffffcf83);path(c,13,2,4,13,11,13,10,22,20,10,13,10,13,2);p.setStyle(Paint.Style.FILL);p.setTextSize(9);c.drawText("A",15,22,p);break;
  case "torch":if(!flashAvailable)p.setColor(0xffbdc5ce);else if(!flashMode.equals("off"))p.setColor(0xffffcf83);p.setStyle(Paint.Style.FILL);path(c,13,2,4,13,11,13,10,22,20,10,13,10,13,2);break;
  case "chevron-left":path(c,15,6,9,12,15,18);break;
  case "chevron-right":path(c,9,6,15,12,9,18);break;
  case "language":c.drawCircle(12,12,9,p);c.drawOval(8,3,16,21,p);path(c,3,12,21,12);break;
  case "updates":c.drawArc(4,4,20,20,208,160,false,p);c.drawArc(4,4,20,20,28,160,false,p);path(c,16,12,20,13,21,9);path(c,3,15,4,11,8,12);break;
  case "settings":
   // Filled six-tooth gear with flat tips and an open center.
   Path gear=new Path();gear.setFillType(Path.FillType.EVEN_ODD);
   for(int i=0;i<6;i++){double angle=i*Math.PI/3-Math.PI/2,ux=Math.cos(angle),uy=Math.sin(angle),vx=-uy,vy=ux;
    float[][] edge={{7.3f,-2.8f},{10.45f,-2.5f},{10.45f,2.5f},{7.3f,2.8f}};
    for(int j=0;j<edge.length;j++){float x=(float)(12+edge[j][0]*ux+edge[j][1]*vx),y=(float)(12+edge[j][0]*uy+edge[j][1]*vy);if(i==0&&j==0)gear.moveTo(x,y);else gear.lineTo(x,y);}
   }gear.close();gear.addCircle(12,12,3.9f,Path.Direction.CW);p.setStyle(Paint.Style.FILL);c.drawPath(gear,p);p.setStyle(Paint.Style.STROKE);break;
  case "note":path(c,4,3,15,3,19,7,19,12);path(c,12,21,4,21,4,3);path(c,8,8,12,8);path(c,8,12,12,12);path(c,12,18,18,12,21,15,15,21,12,21,12,18);break;
  case "layers":path(c,3,8,12,3,21,8,12,13,3,8);path(c,3,12,12,17,21,12);path(c,3,16,12,21,21,16);break;
  case "card":c.drawRoundRect(3,5,21,19,3,3,p);path(c,7,9,17,9);path(c,7,14,14,14);break;
  case "video":c.drawRoundRect(3,6,15,18,2,2,p);path(c,15,10,21,7,21,17,15,14);break;
  case "scan":for(int i=0;i<4;i++){float x=(i%2==0)?4:20,y=(i<2)?4:20;float dx=x<12?4:-4,dy=y<12?4:-4;Path edge=new Path();edge.moveTo(x+dx,y);edge.lineTo(x,y);edge.lineTo(x,y+dy);c.drawPath(edge,p);}c.drawLine(7,12,17,12,p);break;
  case "motion":c.drawRoundRect(3,4,21,20,3,3,p);p.setStyle(Paint.Style.FILL);Path play=new Path();play.moveTo(9,8);play.lineTo(16,12);play.lineTo(9,16);play.close();c.drawPath(play,p);break;
  case "photos":c.drawRoundRect(3,4,21,20,3,3,p);c.drawCircle(8,9,1.5f,p);path(c,4,17,9,12,12,15,16,10,21,15);break;
  case "camera":path(c,3,7,7,7,9,4,15,4,17,7,21,7,21,19,3,19,3,7);c.drawCircle(12,13,3.5f,p);break;
  case "map":path(c,3,6,9,3,15,6,21,3,21,18,15,21,9,18,3,21,3,6);path(c,9,3,9,18);path(c,15,6,15,21);break;
  case "info":c.drawCircle(12,12,9,p);path(c,12,11,12,17);c.drawCircle(12,7.5f,.55f,p);break;
  case "flip":
   // Mirror-image rounded camera contours around a centered lens.
   p.setStrokeWidth(1.75f);
   Path flipLeft=new Path();flipLeft.moveTo(11,4.1f);flipLeft.lineTo(6.7f,4.1f);flipLeft.quadTo(2.6f,4.1f,2.6f,8.1f);flipLeft.lineTo(2.6f,16.1f);flipLeft.quadTo(2.6f,20.1f,6.7f,20.1f);flipLeft.lineTo(8.8f,20.1f);flipLeft.lineTo(7.4f,21.9f);c.drawPath(flipLeft,p);
   Path flipRight=new Path();flipRight.moveTo(13,20.1f);flipRight.lineTo(17.3f,20.1f);flipRight.quadTo(21.4f,20.1f,21.4f,16.1f);flipRight.lineTo(21.4f,8.1f);flipRight.quadTo(21.4f,4.1f,17.3f,4.1f);flipRight.lineTo(15.2f,4.1f);flipRight.lineTo(16.6f,2.3f);c.drawPath(flipRight,p);c.drawCircle(12,12.1f,2.9f,p);break;
  case "gps":c.drawCircle(12,12,7,p);c.drawCircle(12,12,2,p);path(c,12,2,12,5);path(c,12,19,12,22);path(c,2,12,5,12);path(c,19,12,22,12);break;
  }c.restore();
 }
}
