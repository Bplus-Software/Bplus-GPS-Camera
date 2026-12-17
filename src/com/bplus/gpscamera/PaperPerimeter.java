package com.bplus.gpscamera;

import android.graphics.Bitmap;
import java.util.Arrays;

/** Finds paper regions and checks the surface on both sides of each of the four lines. */
final class PaperPerimeter {
 static final int LIMIT=384;
 private static final int SAMPLES=19;
 private static final int[] SHADOW_TAPS={-16,-11,-6,-1,4,9,14};
 private static final float[] RADII={3.5f,5f,6.5f,8f};
 final int w,h;final float scale;final float[] chroma;final byte[] light;final int centerLight;
 PaperPerimeter(Bitmap bitmap){
  int ow=bitmap.getWidth(),oh=bitmap.getHeight();float shrink=Math.min(1,LIMIT/(float)Math.max(ow,oh));w=Math.max(1,Math.round(ow*shrink));h=Math.max(1,Math.round(oh*shrink));scale=Math.max(w,h)/533f;
  Bitmap small=(w==ow&&h==oh)?bitmap:Bitmap.createScaledBitmap(bitmap,w,h,true);int[] pixels=new int[w*h];small.getPixels(pixels,0,w,0,0,w,h);if(small!=bitmap)small.recycle();
  ScanColorEdges.Lab lab=new ScanColorEdges.Lab(pixels);light=lab.l;int[] hist=new int[256];int x0=(int)(w*.38),x1=(int)(w*.65),y0=(int)(h*.39),y1=(int)(h*.70);
  for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++)hist[light[y*w+x]&255]++;
  int n=(x1-x0)*(y1-y0),floor=quantile(hist,n/3);Arrays.fill(hist,0);int[] ah=new int[256],bh=new int[256];n=0;
  for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){int i=y*w+x,l=light[i]&255;if(l<floor)continue;hist[l]++;ah[lab.a[i]+128]++;bh[lab.b[i]+128]++;n++;}
  centerLight=quantile(hist,n/2);int ca=quantile(ah,n/2)-128,cb=quantile(bh,n/2)-128;chroma=new float[w*h];
  for(int i=0;i<chroma.length;i++){int da=lab.a[i]-ca,db=lab.b[i]-cb;chroma[i]=da*da+db*db;}
 }
 private static int quantile(int[] hist,int rank){int total=0;for(int i=0;i<256;i++)if((total+=hist[i])>rank)return i;return 128;}
 static final class Evidence {
  final float score;final boolean excluded;
  Evidence(float score,boolean excluded){this.score=score;this.excluded=excluded;}
  boolean strong(){return score>0;}
 }
 float[][] find(){
  if(w<36||h<36)return null;
  int n=w*h;byte[] a=new byte[n],b=new byte[n],temp=new byte[n];int[] queue=new int[n];float max=0;float[] best=null;
  int close=Math.max(1,Math.round(2*scale)),open=Math.max(1,Math.round(scale));
  for(float radius:RADII){
   float r=radius*radius;
   for(int i=0;i<n;i++)a[i]=(byte)(chroma[i]<=r&&Math.abs((light[i]&255)-centerLight)<48?1:0);
   morph(a,b,temp,close,true);morph(b,a,temp,close,false);morph(a,b,temp,open,false);morph(b,a,temp,open,true);
   for(int y=(int)(.39*h);y<.70*h;y+=Math.max(6,h/13))for(int x=(int)(.38*w);x<.65*w;x+=Math.max(6,w/10)){
    if(a[y*w+x]==0)continue;int len=component(a,queue,y*w+x),touch=w*h;
    if(len<.15f*touch||len>.79f*touch)continue;
    float[] q=outer(queue,len);
    if(q==null)continue;Evidence e=measure(q);
    if(e.strong()&&e.score>max){max=e.score;best=q;}
   }
  }
  if(best==null)return null;
  float[] adjusted=refine(best);
  return adjusted!=null&&measure(adjusted).strong()?new float[][]{best,adjusted}:new float[][]{best};
 }
 FoldedPaper.Result folded(){
  if(w<36||h<36)return null;int n=w*h,close=Math.max(1,Math.round(scale));
  byte[] a=new byte[n],b=new byte[n],temp=new byte[n];int[] queue=new int[n];FoldedPaper.Result fallback=null;
  // Use a compact, brighter page-like surface; neutral fabric or low contrast remains manual.
  for(float radius:new float[]{4.5f,7f}){
   float r=radius*radius;
   for(int i=0;i<n;i++)a[i]=(byte)(chroma[i]<=r&&Math.abs((light[i]&255)-centerLight)<40?1:0);
   morph(a,b,temp,close,true);morph(b,a,temp,close,false);
   for(int y=(int)(.40*h);y<.67*h;y+=Math.max(6,h/13))for(int x=(int)(.39*w);x<.63*w;x+=Math.max(6,w/10)){
    if(a[y*w+x]==0)continue;int len=component(a,queue,y*w+x);
    if(len<.14*n||len>.78*n)continue;FoldedPaper.Result result=FoldedPaper.fit(this,queue,len);
    if(result!=null&&result.crop)return result;if(result!=null)fallback=result;
   }
  }
  return fallback;
 }
 // Shadows can fool chroma segmentation, but a broad smooth luminance ramp is not an edge.
 boolean diffuseBoundary(float[] q){
  for(int k=0;k<4;k++){
   int j=(k+1)%4;FoldedPaper.Side side=new FoldedPaper.Side(q[2*k]*(w-1),q[2*k+1]*(h-1),q[2*j]*(w-1),q[2*j+1]*(h-1));
   int diffuse=0;for(int n=1;n<=9;n++)if(diffuseAt(side,.19f+n*.062f))diffuse++;
   if(diffuse>=6)return true;
  }
  return false;
 }
 private boolean diffuseAt(FoldedPaper.Side side,float t){
  float x=side.rx(t),y=side.ry(t),nx=-side.dy/side.length,ny=side.dx/side.length;
  int previous=0,first=0,low=256,high=0;
  for(int j=0;j<SHADOW_TAPS.length;j++){
   int p=point(x,y,nx,ny,SHADOW_TAPS[j]);if(p<0)return false;int v=light[p]&255;
   if(j==0)first=v;else{int d=v-previous;low=Math.min(low,d);high=Math.max(high,d);}previous=v;
  }
  int rise=previous-first;return rise>=24&&low>=-2&&high<rise*.38f;
 }
 boolean foldSide(FoldedPaper.Side side){
  float nx=-side.dy/side.length,ny=side.dx/side.length;int yes=0,run=0,best=0;
  for(int j=1;j<=11;j++){
   float f=j/12f,x=side.rx(f),y=side.ry(f);int a=point(x,y,nx,ny,4),b=point(x,y,nx,ny,8),o=point(x,y,nx,ny,-5),far=point(x,y,nx,ny,-13);
   int before=point(x,y,nx,ny,-2),after=point(x,y,nx,ny,2);
   int rise=a<0||b<0||o<0||far<0?0:Math.min(light[a]&255,light[b]&255)-Math.max(light[o]&255,light[far]&255);
   boolean sharp=before>=0&&after>=0&&(light[after]&255)-(light[before]&255)>=Math.max(6,rise*.40f);
   boolean hit=rise>=15&&sharp&&chroma[a]<25&&chroma[b]<25&&!diffuseAt(side,f);
   if(hit){yes++;best=Math.max(best,++run);}else run=0;
  }
  return yes>=8&&best>=6;
 }
 private float[] refine(float[] q){
  float[][] lines=new float[4][4];
  for(int k=0;k<4;k++){
   int a=k*2,b=(a+2)%8;float ax=q[a]*(w-1),ay=q[a+1]*(h-1),dx=q[b]*(w-1)-ax,dy=q[b+1]*(h-1)-ay,d=(float)Math.hypot(dx,dy),nx=-dy/d,ny=dx/d;
   float weight=0,wt=0,wtt=0,wz=0,wtz=0;
   for(int j=0;j<SAMPLES;j++){
    float t=.10f+.80f*j/(SAMPLES-1),x=ax+t*dx,y=ay+t*dy,peak=0,ofs=0;
    for(int step=-7;step<=7;step++){
     int i=point(x,y,nx,ny,step+3),o=point(x,y,nx,ny,step-3);if(i<0||o<0)continue;
     float inner=(float)Math.sqrt(chroma[i]),contrast=(float)Math.sqrt(chroma[o])-inner;
     if(inner>4.3f||contrast<1.5f)continue;
     float response=(contrast+.07f*Math.max(0,(light[i]&255)-(light[o]&255)))*(1-.035f*Math.abs(step));
     if(response>peak){peak=response;ofs=step*scale;}
    }
    if(peak>0){float w=Math.min(8,peak);weight+=w;wt+=w*t;wtt+=w*t*t;wz+=w*ofs;wtz+=w*t*ofs;}
   }
   float den=weight*wtt-wt*wt,slope=0,start=0;
   if(den>30&&weight>18){slope=Math.max(-7,Math.min(7,(weight*wtz-wt*wz)/den));start=Math.max(-5,Math.min(5,(wz-slope*wt)/weight));}
   lines[k][0]=ax+start*nx;lines[k][1]=ay+start*ny;lines[k][2]=dx+slope*nx;lines[k][3]=dy+slope*ny;
  }
  float[] adjusted=new float[8];
  for(int i=0;i<4;i++){
   float[] a=lines[i],b=lines[(i+3)%4];float det=a[2]*b[3]-a[3]*b[2];if(Math.abs(det)<1)return null;
   float t=((b[0]-a[0])*b[3]-(b[1]-a[1])*b[2])/det;adjusted[i*2]=(a[0]+t*a[2])/(w-1);adjusted[i*2+1]=(a[1]+t*a[3])/(h-1);
  }
  return DocumentEdges.valid(adjusted)&&DocumentEdges.distance(adjusted,q)<.032f?adjusted:null;
 }
 Evidence measure(float[] q){
  if(!DocumentEdges.valid(q)||w<36||h<36)return new Evidence(0,true);
  boolean mismatch=false;float worst=Float.POSITIVE_INFINITY;float countGood=99;
  for(int k=0;k<4;k++){
   int a=k*2,b=(a+2)%8;float ax=q[a]*(w-1),ay=q[a+1]*(h-1),dx=q[b]*(w-1)-ax,dy=q[b+1]*(h-1)-ay,d=(float)Math.hypot(dx,dy);if(d<14)return new Evidence(0,true);
   float nx=-dy/d,ny=dx/d;float[] inner=new float[SAMPLES],outer=new float[SAMPLES],contrast=new float[SAMPLES];int support=0,missing=0;
   for(int j=0;j<SAMPLES;j++){
    float f=.10f+.80f*j/(SAMPLES-1),x=ax+f*dx,y=ay+f*dy;
    int p=point(x,y,nx,ny,4),r=point(x,y,nx,ny,7),s=point(x,y,nx,ny,10),u=point(x,y,nx,ny,-4),v=point(x,y,nx,ny,-7),t=point(x,y,nx,ny,-10);
    if(p<0||r<0||s<0||u<0||v<0||t<0){missing++;continue;}
    float in=(float)Math.sqrt(mid(chroma[p],chroma[r],chroma[s])),out=(float)Math.sqrt(mid(chroma[u],chroma[v],chroma[t]));
    inner[j]=in;outer[j]=out;contrast[j]=out-in;
    if(in<=4.0&&out-in>=1.65) support++;
   }
   if(missing>3)return new Evidence(0,true); // Covers cut-off page and the edge of the oriented sensor crop.
   Arrays.sort(inner);Arrays.sort(outer);Arrays.sort(contrast);float in=inner[SAMPLES/2],out=outer[SAMPLES/2],delta=contrast[SAMPLES/2];
   // Exclude a demonstrably different inner strip, even if it is separated by a strong fabric seam.
   // Weak, neutral hue alone is inconclusive and can be examined independently by luminance.
   if(in>=5.5f||(in>3.5f&&out>=4.5f&&delta<.7f))mismatch=true;
   if(in>3.5f||delta<2.4f||support<11)worst=0;
   else worst=Math.min(worst,delta);
   countGood=Math.min(countGood,support);
  }
  return new Evidence(mismatch||worst<=0?0:worst+.25f*countGood,mismatch);
 }
 // Independent full-resolution luma confirmation for near-neutral scenes, for which a hue
 // outline is not expected. An interior printed line is thin; the outer transition persists.
 boolean neutralOutline(float[] q){
  if(!DocumentEdges.valid(q))return false;
  for(int k=0;k<4;k++){
   int a=k*2,b=(a+2)%8;float ax=q[a]*(w-1),ay=q[a+1]*(h-1),dx=q[b]*(w-1)-ax,dy=q[b+1]*(h-1)-ay,d=(float)Math.hypot(dx,dy);
   float nx=-dy/d,ny=dx/d;int support=0,strong=0,miss=0;float[] vals=new float[SAMPLES],wide=new float[SAMPLES];
   for(int j=0;j<SAMPLES;j++){
    float f=.09f+.82f*j/(SAMPLES-1),x=ax+f*dx,y=ay+f*dy;
    int p=point(x,y,nx,ny,4),r=point(x,y,nx,ny,7),s=point(x,y,nx,ny,11),u=point(x,y,nx,ny,-4),v=point(x,y,nx,ny,-7),t=point(x,y,nx,ny,-11);
    if(p<0||r<0||s<0||u<0||v<0||t<0){miss++;continue;}
    float step=mid(light[p]&255,light[r]&255,light[s]&255)-mid(light[u]&255,light[v]&255,light[t]&255),at=(light[p]&255)-(light[u]&255);
    int f0=point(x,y,nx,ny,-15),f1=point(x,y,nx,ny,-18),f2=point(x,y,nx,ny,-21);
    float far=f0<0||f1<0||f2<0?step:mid(light[p]&255,light[r]&255,light[s]&255)-mid(light[f0]&255,light[f1]&255,light[f2]&255);
    vals[j]=step;wide[j]=far;if(step>=7&&at>=4)support++;if(step>=13)strong++;
   }
   Arrays.sort(vals);Arrays.sort(wide);
   float near=vals[SAMPLES/2],far=wide[SAMPLES/2];
   // A bright-dark-bright ridge can meet the narrow edge threshold but it is not a surface boundary.
   if(miss>3||support<13||strong<9||(near>=30&&far<near*.56f))return false;
  }
  return true;
 }
 private int point(float x,float y,float nx,float ny,int step){int c=Math.round(x+nx*step*scale),r=Math.round(y+ny*step*scale);return c<0||r<0||c>=w||r>=h?-1:r*w+c;}
 private static float mid(float x,float y,float z){return x+y+z-Math.min(x,Math.min(y,z))-Math.max(x,Math.max(y,z));}
 private int component(byte[] p,int[] qs,int start){
  int end=1;p[start]=0;qs[0]=start;
  for(int i=0;i<end;i++){int v=qs[i],x=v%w,j;
   if(x>0&&p[j=v-1]!=0){p[j]=0;qs[end++]=j;}
   if(x<w-1&&p[j=v+1]!=0){p[j]=0;qs[end++]=j;}
   if(v>=w&&p[j=v-w]!=0){p[j]=0;qs[end++]=j;}
   if(v+w<p.length&&p[j=v+w]!=0){p[j]=0;qs[end++]=j;}
  }
  return end;
 }
 private void morph(byte[] src,byte[] dst,byte[] tmp,int r,boolean grow){
  for(int y=0;y<h;y++){int n=0,start=y*w;for(int x=0;x<=r&&x<w;x++)n+=src[start+x];
   for(int x=0;x<w;x++){int size=Math.min(w-1,x+r)-Math.max(0,x-r)+1;tmp[start+x]=(byte)((grow?n>0:n==size)?1:0);int k=x-r,l=x+r+1;if(k>=0)n-=src[start+k];if(l<w)n+=src[start+l];}}
  for(int x=0;x<w;x++){int n=0;for(int y=0;y<=r&&y<h;y++)n+=tmp[y*w+x];
   for(int y=0;y<h;y++){int size=Math.min(h-1,y+r)-Math.max(0,y-r)+1;dst[y*w+x]=(byte)((grow?n>0:n==size)?1:0);int k=y-r,l=y+r+1;if(k>=0)n-=tmp[k*w+x];if(l<h)n+=tmp[l*w+x];}}
 }
 int[] hull(int[] queue,int len){
  int[] min=new int[h],max=new int[h];Arrays.fill(min,w);Arrays.fill(max,-1);
  for(int j=0;j<len;j++){int i=queue[j],y=i/w,x=i%w;min[y]=Math.min(min[y],x);max[y]=Math.max(max[y],x);}
  int[] xs=new int[h*2];int count=0;for(int y=0;y<h;y++)if(max[y]>=0){xs[count++]=min[y]*h+y;if(min[y]!=max[y])xs[count++]=max[y]*h+y;}
  Arrays.sort(xs,0,count);int[] hull=new int[count*2];int m=0;
  for(int i=0;i<count;i++){while(m>=2&&cross(hull[m-2],hull[m-1],xs[i])<=0)m--;hull[m++]=xs[i];}
  int first=m+1;for(int i=count-2;i>=0;i--){while(m>=first&&cross(hull[m-2],hull[m-1],xs[i])<=0)m--;hull[m++]=xs[i];}m--;
  return Arrays.copyOf(hull,Math.max(0,m));
 }
 private float[] outer(int[] queue,int len){
  int[] hull=hull(queue,len);int m=hull.length;
  if(m<4)return null;float perimeter=0;for(int i=0;i<m;i++)perimeter+=distance(hull[i],hull[(i+1)%m]);
  // Trim tiny convex-hull corners only; do not invent a missing corner across a large occlusion.
  float maxRemoved=0;while(m>4){int k=0;float weak=Float.MAX_VALUE;for(int i=0;i<m;i++){
    int a=hull[(i+m-1)%m],b=hull[i],c=hull[(i+1)%m];float how=Math.abs(cross(a,c,b))/Math.max(1,distance(a,c));if(how<weak){weak=how;k=i;}}
   maxRemoved=Math.max(maxRemoved,weak);if(maxRemoved>perimeter*.025f)return null;System.arraycopy(hull,k+1,hull,k,m-k-1);m--;
  }
  float area=0;int start=0;
  for(int i=0;i<4;i++){int a=hull[i],b=hull[(i+1)%4];area+=(a/h)*(b%h)-(a%h)*(b/h);if(a/h+a%h<hull[start]/h+hull[start]%h)start=i;}
  float abs=Math.abs(area)*.5f;if(abs<.16f*w*h||abs>.78f*w*h||len<abs*.88f||len>abs*1.13f)return null;
  float[] out=new float[8];for(int i=0;i<4;i++){int a=hull[(start+i)%4];out[i*2]=(a/h)/(float)(w-1);out[i*2+1]=(a%h)/(float)(h-1);}
  return DocumentEdges.valid(out)?out:null;
 }
 private int cross(int a,int b,int c){return (b/h-a/h)*(c%h-a%h)-(b%h-a%h)*(c/h-a/h);}
 private float distance(int a,int b){return (float)Math.hypot(a/h-b/h,a%h-b%h);}
}
