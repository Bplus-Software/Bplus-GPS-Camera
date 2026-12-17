package com.bplus.gpscamera;

import android.graphics.Bitmap;

/** Removes a near-uniform background that is connected to the image border. */
final class LogoCutout {
 static Bitmap remove(Bitmap src) {
  int w=src.getWidth(), h=src.getHeight(), n=w*h;
  int[] p=new int[n];src.getPixels(p,0,w,0,0,w,h);
  int bg=dominantBackground(p,w,h);if(bg==0)return src;
  int nr=(bg>>16)&255,ng=(bg>>8)&255,nb=bg&255;
  int[] q=new int[n];int tail=0;byte[] seen=new byte[n];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(y==0||y==h-1||x==0||x==w-1)tail=enqueue(y*w+x,p,seen,q,tail,nr,ng,nb);
  for(int i=0;i<tail;i++){int at=q[i],x=at%w;p[at]=0;
   if(x>0)tail=enqueue(at-1,p,seen,q,tail,nr,ng,nb);if(x<w-1)tail=enqueue(at+1,p,seen,q,tail,nr,ng,nb);if(at>=w)tail=enqueue(at-w,p,seen,q,tail,nr,ng,nb);if(at<n-w)tail=enqueue(at+w,p,seen,q,tail,nr,ng,nb);
  }
  if(tail==0||tail>=n*0.995)return src; // Never turn an essentially blank input into an invisible logo.
  return Bitmap.createBitmap(p,w,h,Bitmap.Config.ARGB_8888);
 }
 static int dominantBackground(Bitmap src){int w=src.getWidth(),h=src.getHeight();int[] p=new int[w*h];src.getPixels(p,0,w,0,0,w,h);return dominantBackground(p,w,h);}
 private static int dominantBackground(int[] p,int w,int h){
  int[] edges=new int[4096], red=new int[4096], green=new int[4096], blue=new int[4096];int solid=0;
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(y==0||y==h-1||x==0||x==w-1){int c=p[y*w+x];if((c>>>24)<240)continue;solid++;int r=(c>>16)&255,g=(c>>8)&255,b=c&255,k=(r>>4)*256+(g>>4)*16+(b>>4);edges[k]++;red[k]+=r;green[k]+=g;blue[k]+=b;}
  int best=0;for(int i=1;i<edges.length;i++)if(edges[i]>edges[best])best=i;
  if(solid==0||edges[best]*2<solid)return 0;
  return 0xff000000|(red[best]/edges[best]<<16)|(green[best]/edges[best]<<8)|(blue[best]/edges[best]);
 }
 /** Remove only the background-colored island the user tapped. */
 static Bitmap removeSelectedIsland(Bitmap original,Bitmap preview,int x,int y,int confirmedBackground){
  int w=preview.getWidth(),h=preview.getHeight();if(x<0||x>=w||y<0||y>=h||original.getWidth()!=w||original.getHeight()!=h)return preview;
  int seed=y*w+x;int[] pixels=new int[w*h];preview.getPixels(pixels,0,w,0,0,w,h);
  int nr=(confirmedBackground>>16)&255,ng=(confirmedBackground>>8)&255,nb=confirmedBackground&255;
  int chosen=pixels[seed];if((chosen>>>24)<240||!matches(chosen,nr,ng,nb))return preview;
  int[] q=new int[pixels.length];q[0]=seed;int tail=1;pixels[seed]=0;
  for(int i=0;i<tail;i++){
   int at=q[i],col=at%w;
   if(col>0)tail=selectedNeighbor(pixels,q,tail,at-1,nr,ng,nb);
   if(col+1<w)tail=selectedNeighbor(pixels,q,tail,at+1,nr,ng,nb);
   if(at>=w)tail=selectedNeighbor(pixels,q,tail,at-w,nr,ng,nb);
   if(at<pixels.length-w)tail=selectedNeighbor(pixels,q,tail,at+w,nr,ng,nb);
  }
  int remains=0;for(int p:pixels)if((p>>>24)>0)remains++;
  if(remains==0)return preview;
  return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
 }
 private static boolean matches(int c,int r,int g,int b){return Math.abs(((c>>16)&255)-r)<=12&&Math.abs(((c>>8)&255)-g)<=12&&Math.abs((c&255)-b)<=12;}
 private static int selectedNeighbor(int[] p,int[] q,int tail,int at,int r,int g,int b){int c=p[at];if((c>>>24)>=240&&matches(c,r,g,b)){p[at]=0;q[tail++]=at;}return tail;}
 private static int enqueue(int at,int[] p,byte[] seen,int[] q,int tail,int r,int g,int b){
  if(seen[at]!=0)return tail;seen[at]=1;int c=p[at];
  if((c>>>24)==0||(Math.abs(((c>>16)&255)-r)<=24&&Math.abs(((c>>8)&255)-g)<=24&&Math.abs((c&255)-b)<=24))q[tail++]=at;
  return tail;
 }
}
