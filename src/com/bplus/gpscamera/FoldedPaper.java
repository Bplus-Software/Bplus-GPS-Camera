package com.bplus.gpscamera;


/** Bounded continuation of observed outer paper edges. Never supplies a crop from only three sides. */
final class FoldedPaper {
 static final class Result {
  final float[] frame, spans; final boolean crop;
  Result(float[] frame,float[] spans,boolean crop){this.frame=frame;this.spans=spans;this.crop=crop;}
 }
 static final class Side {
  final float x,y,dx,dy,length;
  Side(float x,float y,float xx,float yy){this.x=x;this.y=y;dx=xx-x;dy=yy-y;length=(float)Math.hypot(dx,dy);}
  float rx(float v){return x+v*dx;} float ry(float v){return y+v*dy;}
  float project(float x,float y){return ((x-this.x)*dx+(y-this.y)*dy)/(length*length);}
 }
 static Result fit(PaperPerimeter paper,int[] queue,int len){
  int w=paper.w,h=paper.h;int[] hull=paper.hull(queue,len);int n=hull.length;if(n<5)return null;
  int minX=w,maxX=0,minY=h,maxY=0;for(int z:hull){minX=Math.min(minX,z/h);maxX=Math.max(maxX,z/h);minY=Math.min(minY,z%h);maxY=Math.max(maxY,z%h);}
  float width=maxX-minX,height=maxY-minY;if(width<w*.31f||height<h*.29f||minX<5||minY<5||maxX>w-6||maxY>h-6)return null;
  float area=width*height;if(area>w*h*.79f||len<area*.61f||len>area*1.02f)return null;
  Side[] sides=new Side[4];float[] ranks=new float[4];
  for(int k=0;k<n;k++){
   int a=hull[k],b=hull[(k+1)%n];Side l=new Side(a/h,a%h,b/h,b%h);
   int side=-1;float span=0,edge=0;
   if(l.dx>0&&Math.abs(l.dy)<l.dx*.47f){side=0;span=l.dx/width;edge=((l.y+l.ry(1))*.5f-minY)/height;}
   else if(l.dy>0&&Math.abs(l.dx)<l.dy*.47f){side=1;span=l.dy/height;edge=(maxX-(l.x+l.rx(1))*.5f)/width;}
   else if(l.dx<0&&Math.abs(l.dy)<-l.dx*.47f){side=2;span=-l.dx/width;edge=(maxY-(l.y+l.ry(1))*.5f)/height;}
   else if(l.dy<0&&Math.abs(l.dx)<-l.dy*.47f){side=3;span=-l.dy/height;edge=((l.x+l.rx(1))*.5f-minX)/width;}
   if(side<0||span<.32f||edge>.24f||!paper.foldSide(l))continue;
   float rank=span-.60f*edge;if(rank>ranks[side]){ranks[side]=rank;sides[side]=l;}
  }
  int supported=0;for(Side side:sides)if(side!=null)supported++;
  if(supported<3)return null;
  if(supported==3){
   // A stable component with three certified sides can save the original but not define a crop.
   return new Result(new float[]{minX/(float)(w-1),minY/(float)(h-1),maxX/(float)(w-1),minY/(float)(h-1),maxX/(float)(w-1),maxY/(float)(h-1),minX/(float)(w-1),maxY/(float)(h-1)},null,false);
  }
  float[] q=new float[8],spans=new float[8];float cx=0,cy=0;
  for(int i=0;i<4;i++){
   Side curr=sides[i],prev=sides[(i+3)%4];float det=curr.dx*prev.dy-curr.dy*prev.dx;
   if(Math.abs(det)<curr.length*prev.length*.57f)return null;
   float t=((prev.x-curr.x)*prev.dy-(prev.y-curr.y)*prev.dx)/det;
   float x=curr.rx(t),y=curr.ry(t);if(x<4||y<4||x>w-5||y>h-5)return null;q[2*i]=x/(w-1);q[2*i+1]=y/(h-1);cx+=x;cy+=y;
  }
  boolean folded=false;
  for(int i=0;i<4;i++){
   int j=(i+1)%4;Side fitted=new Side(q[i*2]*(w-1),q[i*2+1]*(h-1),q[j*2]*(w-1),q[j*2+1]*(h-1));
   float a=fitted.project(sides[i].x,sides[i].y),b=fitted.project(sides[i].rx(1),sides[i].ry(1));
   if(a<-.045f||a>.35f||b<.65f||b>1.045f||b-a<.49f)return null;
   spans[2*i]=Math.max(0,a);spans[2*i+1]=Math.min(1,b);folded|=a>.085f||b<.915f;
   // Reject outer content beyond the candidate, including a folded or curled flap protruding from the crop.
   for(int z:hull){float off=(fitted.dx*(z%h-fitted.y)-fitted.dy*(z/h-fitted.x))/fitted.length;if(off < -Math.max(2,Math.max(w,h)*.013f))return null;}
  }
  if(!folded||!DocumentEdges.valid(q))return null;
  // Keep a small safety margin around the fitted outside edges, never invent image pixels.
  cx/=4*(w-1);cy/=4*(h-1);
  for(int j=0;j<8;j+=2){q[j]=cx+(q[j]-cx)*1.032f;q[j+1]=cy+(q[j+1]-cy)*1.032f;}
  return DocumentEdges.valid(q)?new Result(q,spans,true):null;
 }
}
