package com.bplus.gpscamera;

import java.util.Arrays;

/** Color consensus on the same bounded, oriented image used by the existing luma search. */
final class ScanColorEdges {
 private static final int STEPS=15;
 private static final float[] LINEAR=new float[256], CURVE=new float[4097];
 static {
  for(int i=0;i<LINEAR.length;i++){double s=i/255.;LINEAR[i]=(float)(s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4));}
  for(int i=0;i<CURVE.length;i++){double n=i/4096.;CURVE[i]=(float)(n>.008856?Math.cbrt(n):7.787*n+16./116.);}
 }
 private static float curve(float n){float k=Math.min(4095.999f,Math.max(0,4096*n));int i=(int)k;return CURVE[i]+(k-i)*(CURVE[i+1]-CURVE[i]);}
 static final class Lab {
  final byte[] l,a,b;
  Lab(int[] rgb){l=new byte[rgb.length];a=new byte[rgb.length];b=new byte[rgb.length];
   for(int i=0;i<rgb.length;i++){
    int c=rgb[i];float r=LINEAR[c>>16&255],g=LINEAR[c>>8&255],z=LINEAR[c&255];
    float x0=curve((.4124564f*r+.3575761f*g+.1804375f*z)/.95047f),y0=curve(.2126729f*r+.7151522f*g+.0721750f*z),z0=curve((.0193339f*r+.1191920f*g+.9503041f*z)/1.08883f);
    l[i]=(byte)Math.round((116*y0-16)*2.55f);a[i]=(byte)Math.round(500*(x0-y0));b[i]=(byte)Math.round(200*(y0-z0));
   }
  }
 }
 static float[] guarded(int[] rgb,int[] brightness,int w,int h){
  Lab lab=new Lab(rgb);int[] hist=new int[256];
  int cx0=Math.round(w*41/108f),cx1=Math.round(w*67/108f),cy0=Math.round(h*78/192f),cy1=Math.round(h*132/192f);
  int sy0=Math.round(h*67/192f),sy1=Math.round(h*146/192f),sx0=Math.round(w*6/108f),sx1=Math.round(w*12/108f);
  float ca=region(lab.a,hist,w,cx0,cx1,cy0,cy1,false),cb=region(lab.b,hist,w,cx0,cx1,cy0,cy1,false);
  float da=ca-region(lab.a,hist,w,sx0,sx1,sy0,sy1,true),db=cb-region(lab.b,hist,w,sx0,sx1,sy0,sy1,true);
  float sep=(float)Math.hypot(da,db);
  // Skip color proposals when the center and side samples provide no usable hue direction.
  if(sep<3f)return luma(brightness,w,h);
  float ua=da/sep,ub=db/sep,sign=db>0?1:-1;
  int[] projection=new int[w*h];float[][] candidates=new float[4][];
  for(int k=0;k<4;k++){
   for(int i=0;i<projection.length;i++){
    int light=lab.l[i]&255;float ch=(lab.a[i]-ca)*ua+(lab.b[i]-cb)*ub;
    float v;switch(k){case 0:v=.62f*light+3.7f*sign*lab.b[i];break;case 1:v=.32f*light+6.4f*sign*lab.b[i]+60;break;case 2:v=.60f*light+3.5f*ch+55;break;default:v=.36f*light+5*ch+91;}
    projection[i]=Math.max(0,Math.min(255,(int)v));
   }
   candidates[k]=DocumentEdges.find(projection,w,h);
  }
  float score=Float.NEGATIVE_INFINITY;float[] best=null;
  for(int i=0;i<4;i++){
   float[] q=candidates[i];if(q==null)continue;
   boolean adaptive=i>=2;int agreement=0;float[] consensus=q.clone();
   for(int j=0;j<4;j++)if(i!=j&&candidates[j]!=null&&DocumentEdges.distance(q,candidates[j])<=.032f){
    agreement++;adaptive|=j>=2;for(int p=0;p<q.length;p++)consensus[p]+=candidates[j][p];
   }
   if(!adaptive||agreement==0)continue;
   for(int p=0;p<q.length;p++)consensus[p]/=agreement+1;
   if(!DocumentEdges.valid(consensus))continue;
   float quality=boundary(lab,w,h,consensus)+1.5f*agreement;
   if(quality>score){score=quality;best=consensus;}

  }
  // On colorful scenes a disagreeing outline may be an interior mark or an occlusion.
  if(best==null)return sep<15f?luma(brightness,w,h):null;
  float[] refined=refine(lab,w,h,best,ua,ub);
  return refined!=null&&boundary(lab,w,h,refined)>Float.NEGATIVE_INFINITY?refined:best;
 }
 // Snap a corroborated outline to the strongest near-boundary chroma transition.
 // Each side stays close to its corroborated line and gets independently validated again.
 private static float[] refine(Lab lab,int w,int h,float[] q,float ua,float ub){
  float[][] line=new float[4][4];
  for(int k=0;k<4;k++){
   int a=k*2,b=(a+2)%8;float ox=q[a]*(w-1),oy=q[a+1]*(h-1),dx=q[b]*(w-1)-ox,dy=q[b+1]*(h-1)-oy,d=(float)Math.hypot(dx,dy),nx=-dy/d,ny=dx/d;
   float m0=0,m1=0,m2=0,z0=0,z1=0;
   for(int j=0;j<STEPS;j++){
    float t=.12f+j*.76f/(STEPS-1),x=ox+t*dx,y=oy+t*dy;
    float peak=0;int pick=0;
    for(int f=-4;f<=4;f++){
     float response=0;for(int k0=-1;k0<=1;k0++){
      float xx=x+k0*dx/d,yy=y+k0*dy/d;
      int in=sample(w,h,xx,yy,nx,ny,f+2),out=sample(w,h,xx,yy,nx,ny,f-2);
      response+=(lab.a[in]-lab.a[out])*ua+(lab.b[in]-lab.b[out])*ub;
     }
     response*=1-.05f*Math.abs(f);if(response>peak){peak=response;pick=f;}
    }
    if(peak>=9){float weight=Math.min(30,peak);m0+=weight;m1+=t*weight;m2+=t*t*weight;z0+=pick*weight;z1+=t*pick*weight;}
   }
   float a0=0,slope=0,den=m0*m2-m1*m1;
   if(den>40&&m0>=60){slope=Math.max(-6,Math.min(6,(m0*z1-m1*z0)/den));a0=Math.max(-3.5f,Math.min(3.5f,(z0-slope*m1)/m0));}
   line[k][0]=ox+a0*nx;line[k][1]=oy+a0*ny;line[k][2]=dx+slope*nx;line[k][3]=dy+slope*ny;
  }
  float[] refined=new float[8];
  for(int i=0;i<4;i++){
   float[] a=line[i],b=line[(i+3)%4];float det=a[2]*b[3]-a[3]*b[2];if(Math.abs(det)<1)return null;
   float t=((b[0]-a[0])*b[3]-(b[1]-a[1])*b[2])/det;refined[2*i]=(a[0]+t*a[2])/(w-1);refined[2*i+1]=(a[1]+t*a[3])/(h-1);
  }
  return DocumentEdges.valid(refined)&&DocumentEdges.distance(q,refined)<=.038f?refined:null;
 }
 private static float[] luma(int[] p,int w,int h){
  float[] q=DocumentEdges.find(p,w,h);if(q==null)return null;
  float spanX=(q[2]-q[0]+q[4]-q[6])*.5f*(w-1),spanY=(q[7]-q[1]+q[5]-q[3])*.5f*(h-1);
  if(Math.min(spanX,spanY)>.72f*Math.max(spanX,spanY))return q;
  // Inspect the true edge, not just contrast with ink a few pixels inside a flat sheet.
  for(int k=0;k<4;k++){
   int a=2*k,b=(a+2)%8;float x=q[a]*(w-1),y=q[a+1]*(h-1),dx=q[b]*(w-1)-x,dy=q[b+1]*(h-1)-y,d=(float)Math.hypot(dx,dy),nx=-dy/d,ny=dx/d;
   int support=0;float[] far=new float[STEPS];
   for(int j=0;j<STEPS;j++){
    float t=.09f+j*.82f/(STEPS-1),xx=x+t*dx,yy=y+t*dy;
    int inn=mid(p[sample(w,h,xx,yy,nx,ny,3)],p[sample(w,h,xx,yy,nx,ny,5)],p[sample(w,h,xx,yy,nx,ny,8)]);
    int out=mid(p[sample(w,h,xx,yy,nx,ny,-4)],p[sample(w,h,xx,yy,nx,ny,-6)],p[sample(w,h,xx,yy,nx,ny,-8)]);
    int rim=p[sample(w,h,xx,yy,nx,ny,2)]-p[sample(w,h,xx,yy,nx,ny,-2)];
    far[j]=inn-out;if(inn-out>=5&&rim>=3)support++;
   }
   if(support<14)return null;Arrays.sort(far);if(far[STEPS/2]<12)return null;
  }
  return q;
 }
 private static float region(byte[] p,int[] hist,int w,int x0,int x1,int y0,int y1,boolean mirror){
  Arrays.fill(hist,0);int n=(x1-x0)*(y1-y0)*(mirror?2:1);
  for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){hist[128+p[y*w+x]]++;if(mirror)hist[128+p[y*w+w-1-x]]++;}
  int lo=0,hi=0,c=0;for(int i=0;i<256;i++){c+=hist[i];if(c<=(n-1)/2)lo=i+1;if(c>n/2){hi=i;break;}}
  return (lo+hi)*.5f-128;
 }
 private static int sample(int w,int h,float x,float y,float nx,float ny,int d){return Math.max(0,Math.min(h-1,Math.round(y+d*ny)))*w+Math.max(0,Math.min(w-1,Math.round(x+d*nx)));}
 private static int mid(int x,int y,int z){return x+y+z-Math.min(x,Math.min(y,z))-Math.max(x,Math.max(y,z));}
 private static int mt(byte[] p,int i,int j,int k){return mid(p[i],p[j],p[k]);}
 private static float boundary(Lab lab,int w,int h,float[] q){
  int n=4*STEPS;int[][] side=new int[8][n];
  for(int k=0;k<4;k++){
   int t=k*2,u=(t+2)%8;float ax=q[t]*(w-1),ay=q[t+1]*(h-1),dx=q[u]*(w-1)-ax,dy=q[u+1]*(h-1)-ay,d=(float)Math.hypot(dx,dy),nx=-dy/d,ny=dx/d;
   for(int j=0;j<STEPS;j++){
    int p=k*STEPS+j;float f=.09f+j*.82f/(STEPS-1),x=ax+dx*f,y=ay+dy*f;
    int i0=sample(w,h,x,y,nx,ny,3),i1=sample(w,h,x,y,nx,ny,5),i2=sample(w,h,x,y,nx,ny,8),o0=sample(w,h,x,y,nx,ny,-4),o1=sample(w,h,x,y,nx,ny,-6),o2=sample(w,h,x,y,nx,ny,-8),a=sample(w,h,x,y,nx,ny,2),b=sample(w,h,x,y,nx,ny,-2);
    side[0][p]=mt(lab.a,i0,i1,i2);side[1][p]=mt(lab.b,i0,i1,i2);side[2][p]=mt(lab.a,o0,o1,o2);side[3][p]=mt(lab.b,o0,o1,o2);
    side[4][p]=lab.a[a]-lab.a[b];side[5][p]=lab.b[a]-lab.b[b];side[6][p]=(lab.l[a]&255)-(lab.l[b]&255);
    side[7][p]=mid(lab.l[i0]&255,lab.l[i1]&255,lab.l[i2]&255)-mid(lab.l[o0]&255,lab.l[o1]&255,lab.l[o2]&255);
   }
  }
  float da=median(side[0])-median(side[2]),db=median(side[1])-median(side[3]),size=(float)Math.hypot(da,db);
  if(size<10)return Float.NEGATIVE_INFINITY;da/=size;db/=size;
  float weakest=1,sum=0;float[] delta=new float[STEPS];
  for(int k=0;k<4;k++){
   int rim=0,provided=0;for(int j=0;j<STEPS;j++){
    int p=k*STEPS+j;float d=(side[0][p]-side[2][p])*da+(side[1][p]-side[3][p])*db,r=side[4][p]*da+side[5][p]*db;delta[j]=d;
    if(d>3&&(r>1||side[6][p]>6))rim++;if(d>2||side[7][p]>8)provided++;
   }
   Arrays.sort(delta);float middle=delta[STEPS/2];
   if(middle<6||rim<9||provided<11)return Float.NEGATIVE_INFINITY;
   weakest=Math.min(weakest,rim/(float)STEPS);sum+=middle;
  }
  return sum/4+9*weakest;
 }
 private static float median(int[] v){int[] sorted=v.clone();Arrays.sort(sorted);return .5f*(sorted[(sorted.length-1)/2]+sorted[sorted.length/2]);}
}
