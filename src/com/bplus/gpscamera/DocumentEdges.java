package com.bplus.gpscamera;

import android.graphics.*;
import java.util.*;

/** Bounded edge search. Coordinates are TL, TR, BR, BL in the oriented image. */
final class DocumentEdges {
 static final int LIMIT=192;
 static float[] find(Bitmap image){return fromBitmap(image,false);}
 static float[] scan(Bitmap image){float[][] result=scanCandidates(image);return result==null?null:result[0];}
 static float[][] scanCandidates(Bitmap image){return scanCandidates(image,new PaperPerimeter(image));}
 private static float[][] scanCandidates(Bitmap image,PaperPerimeter paper){
  float[][] outer=paper.find();
  if(outer!=null){ArrayList<float[]> confirmed=new ArrayList<>();for(float[] q:outer)if(!paper.diffuseBoundary(q))confirmed.add(q);if(!confirmed.isEmpty())return confirmed.toArray(new float[0][]);}
  float[] prior=fromBitmap(image,true);if(prior==null||paper.diffuseBoundary(prior))return null;
  PaperPerimeter.Evidence proof=paper.measure(prior);
  return proof.strong()||(!proof.excluded&&paper.neutralOutline(prior))?new float[][]{prior}:null;
 }
 static final class CaptureEdges{
  final float[][] normal;final FoldedPaper.Result fold;
  CaptureEdges(float[][] normal,FoldedPaper.Result fold){this.normal=normal;this.fold=fold;}
 }
 static CaptureEdges preview(Bitmap image){
  PaperPerimeter paper=new PaperPerimeter(image);float[][] normal=scanCandidates(image,paper);
  return new CaptureEdges(normal,normal==null?paper.folded():null);
 }
 static float[] verifyFoldedStill(Bitmap image,float[] preferred,float aspect){
  if(preferred==null)return null;
  FoldedPaper.Result found=new PaperPerimeter(image).folded();
  return found!=null&&found.crop&&agreeAcrossFrames(preferred,aspect,found.frame,image.getWidth()/(float)image.getHeight())?found.frame:null;
 }
 static float[] verifyStill(Bitmap image,float[] preferred,float previewAspect){
  float[][] choices=scanCandidates(image);if(choices==null)return null;
  if(preferred==null)return choices[0];
  for(float[] points:choices)if(agreeAcrossFrames(preferred,previewAspect,points,image.getWidth()/(float)image.getHeight()))return points;
  return null;
 }
 private static float[] fromBitmap(Bitmap image,boolean guard){
  int ow=image.getWidth(),oh=image.getHeight();float shrink=Math.min(1,LIMIT/(float)Math.max(ow,oh));int w=Math.max(12,Math.round(ow*shrink)),h=Math.max(12,Math.round(oh*shrink));
  int factor=shrink<.85f?2:1,sw=w*factor,sh=h*factor;
  Bitmap reduced=ow==sw&&oh==sh?image:Bitmap.createScaledBitmap(image,sw,sh,true);int[] src=new int[sw*sh];reduced.getPixels(src,0,sw,0,0,sw,sh);if(reduced!=image)reduced.recycle();
  int[] pixels=factor==1&&!guard?src:new int[w*h];
  int[] rgb=guard&&factor!=1?new int[w*h]:src;
  for(int y=0;y<h;y++)for(int x=0;x<w;x++){
   int i=y*factor*sw+x*factor;
   if(guard&&factor==2)rgb[y*w+x]=resampleColor(src,sw,sh,x*2,y*2);
   pixels[y*w+x]=factor==1?luma(src[i]):(luma(src[i])+luma(src[i+1])+luma(src[i+sw])+luma(src[i+sw+1])+2)/4;
  }
  return guard&&w>=25&&h>=25?ScanColorEdges.guarded(rgb,pixels,w,h):find(pixels,w,h);
 }
 // Triangle low-pass before color reduction avoids aliasing thin fabric and print patterns.
 static int resampleColor(int[] src,int w,int h,int x,int y){
  int r=0,g=0,b=0,s=0;for(int j=-1;j<=2;j++)for(int i=-1;i<=2;i++){
   int xx=x+i,yy=y+j;if(xx<0||xx>=w||yy<0||yy>=h)continue;
   int c=src[yy*w+xx],k=(i==0||i==1?3:1)*(j==0||j==1?3:1);s+=k;r+=k*(c>>16&255);g+=k*(c>>8&255);b+=k*(c&255);
  }
  return ((r+s/2)/s<<16)|((g+s/2)/s<<8)|(b+s/2)/s;
 }
 private static int luma(int c){return (77*(c>>16&255)+150*(c>>8&255)+29*(c&255))>>8;}
 static float[] find(int[] g,int w,int h){
  if(w<25||h<25)return null;
  List<Line> left=lines(g,w,h,true,true),right=lines(g,w,h,true,false),top=lines(g,w,h,false,true),bottom=lines(g,w,h,false,false);
  if(left.isEmpty()||right.isEmpty()||top.isEmpty()||bottom.isEmpty())return null;
  float[] best=null;float score=Float.NEGATIVE_INFINITY;
  for(Line l:left)for(Line r:right)for(Line t:top)for(Line b:bottom){
   float[] q=new float[8];if(!intersect(l,t,q,0,w,h)||!intersect(r,t,q,2,w,h)||!intersect(r,b,q,4,w,h)||!intersect(l,b,q,6,w,h)||!valid(q))continue;
   float area=0;for(int i=0;i<8;i+=2){int n=(i+2)%8;area+=q[i]*q[n+1]-q[n]*q[i+1];}if(area<.38||area>1.85)continue;
   float x0=(q[0]+q[2]+q[4]+q[6])/4,y0=(q[1]+q[3]+q[5]+q[7])/4;
   if(x0<.23||x0>.77||y0<.23||y0>.77)continue;
   float weighted=0,weak=100;
   for(int i=0;i<8;i+=2){float v=edge(g,w,h,q,i);weighted+=v;weak=Math.min(weak,v);}
   // A seat seam or table row is not a page: all four projected edges need support.
   if(weak<.48||weighted<3.7)continue;
   float width=(Math.abs(q[2]-q[0])+Math.abs(q[4]-q[6]))*w/2;
   float length=(Math.abs(q[7]-q[1])+Math.abs(q[5]-q[3]))*h/2;
   float ratio=width/Math.max(1,length);if(ratio<.35||ratio>2.6)continue;
   if(oppositeRatio(q,0,4,w,h)<.61f||oppositeRatio(q,2,6,w,h)<.61f)continue;
   float shape=Math.abs(l.m-r.m)+Math.abs(t.m-b.m);if(shape>.66f)continue;
   float rank=weighted+weak*1.15f+.60f*area-.70f*shape;
   if(rank>score){score=rank;best=q;}
  }
  return best;
 }
 private static float oppositeRatio(float[] q,int a,int b,int w,int h){
  int a1=(a+2)%8,b1=(b+2)%8;double d1=Math.hypot((q[a]-q[a1])*w,(q[a+1]-q[a1+1])*h),d2=Math.hypot((q[b]-q[b1])*w,(q[b+1]-q[b1+1])*h);
  return (float)(Math.min(d1,d2)/Math.max(d1,d2));
 }
 private static final class Line {final float m,b,score;Line(float slope,float offset,float score){m=slope;b=offset;this.score=score;}float at(float x){return m*x+b;}}
 private static List<Line> lines(int[] g,int w,int h,boolean vertical,boolean first){
  List<Line> main=lines(g,w,h,vertical,first,false);
  if(!main.isEmpty()&&main.get(0).score>=5.4f)return main;
  ArrayList<Line> both=new ArrayList<>(main);for(Line alternative:lines(g,w,h,vertical,first,true)){
   boolean duplicate=false;for(Line use:both)if(Math.abs(use.at((vertical?h:w)*.5f)-alternative.at((vertical?h:w)*.5f))<1.2f&&Math.abs(use.m-alternative.m)<.10f){duplicate=true;break;}
   if(!duplicate)both.add(alternative);if(both.size()>=7)break;
  }return both;
 }
 private static List<Line> lines(int[] g,int w,int h,boolean vertical,boolean first,boolean narrow){
  int len=vertical?h:w,side=vertical?w:h,n=15,depth=4;float[][] ys=new float[n][depth],strength=new float[n][depth];float[] xs=new float[n];
  for(int s=0;s<n;s++){
   int a=Math.round((.17f+.049f*s)*(len-1));xs[s]=a;float[] scores=new float[side];
   for(int z=6;z<side-6;z++){
    if(first?z>side*.49f:z<side*.51f)continue;
    int near=0,far=0;for(int da=-2;da<=2;da++){
     for(int k=1;k<=2;k++)near+=gradient(g,w,vertical,a+da,z,k);
     for(int k=narrow?2:4;k<=(narrow?3:5);k++)far+=gradient(g,w,vertical,a+da,z,k);
    }
    float f=(first?far:-far)/10f,n1=(first?near:-near)/10f;
    float foreground=first?1-z/(float)side:z/(float)side;
    if(f>=3.2f&&n1>=1.8f)scores[z]=Math.min(f,n1*1.8f)*(.65f+.35f*foreground);
   }
   for(int k=0;k<depth;k++){
    int z0=0;for(int z=1;z<side;z++)if(scores[z]>scores[z0])z0=z;
    if(scores[z0]<=0)break;ys[s][k]=z0;strength[s][k]=scores[z0];
    for(int z=Math.max(0,z0-4);z<=Math.min(side-1,z0+4);z++)scores[z]=0;
   }
  }
  ArrayList<Line> picks=new ArrayList<>();float tol=Math.max(1.7f,side*.021f),half=len*.5f;
  for(int i=0;i<n;i++)for(int j=i+4;j<n;j++)for(int u=0;u<depth&&strength[i][u]>0;u++)for(int v=0;v<depth&&strength[j][v]>0;v++){
   float m=(ys[j][v]-ys[i][u])/(xs[j]-xs[i]);if(Math.abs(m)>.59)continue;float b=ys[i][u]-m*xs[i];
   float sx=0,sy=0,sxy=0,sxx=0,weight=0;int count=0,min=-1,max=-1;
   for(int k=0;k<n;k++){
    float best=0,y0=0;
    for(int j0=0;j0<depth&&strength[k][j0]>0;j0++){
     float err=Math.abs(ys[k][j0]-(m*xs[k]+b));if(err>tol)continue;float w0=(.6f+Math.min(.55f,strength[k][j0]/50))*(1-.25f*err/tol);
     if(w0>best){best=w0;y0=ys[k][j0];}
    }
    if(best>0){float x=xs[k];sx+=x;sy+=y0;sxy+=x*y0;sxx+=x*x;weight+=best;if(min<0)min=k;max=k;count++;}
   }
   if(count<4||max-min<5)continue;
   float slope=(count*sxy-sx*sy)/Math.max(1,count*sxx-sx*sx),off=(sy-slope*sx)/count;Line cand=new Line(slope,off,weight);
   boolean similar=false;
   for(int ii=0;ii<picks.size();ii++){
    Line q=picks.get(ii);if(Math.abs(q.at(half)-cand.at(half))<tol*1.55f&&Math.abs(q.m-cand.m)<.22){
     if(cand.score>q.score)picks.set(ii,cand);similar=true;break;
    }
   }
   if(!similar)picks.add(cand);
  }
  Collections.sort(picks,(a,b)->Float.compare(b.score,a.score));return picks.subList(0,Math.min(7,picks.size()));
 }
 private static int gradient(int[] p,int w,boolean v,int a,int z,int k){return v?p[a*w+z+k]-p[a*w+z-k]:p[(z+k)*w+a]-p[(z-k)*w+a];}
 private static int pixel(int[] g,int w,int h,float x,float y){int xx=Math.round(x),yy=Math.round(y);return (xx<0||yy<0||xx>=w||yy>=h)?-1:g[yy*w+xx];}
 private static float edge(int[] g,int w,int h,float[] q,int a){
  int b=(a+2)%8;float ax=q[a]*(w-1),ay=q[a+1]*(h-1),dx=q[b]*(w-1)-ax,dy=q[b+1]*(h-1)-ay;
  float len=(float)Math.hypot(dx,dy);if(len<1)return 0;float nx=-dy/len,ny=dx/len;
  int count=0,hit=0,pos=0,first=0,last=0;float quality=0;
  for(int k=1;k<=20;k++){
   float step=.04f+.92f*k/21,x=ax+dx*step,y=ay+dy*step;
   int in=pixel(g,w,h,x+nx*3.4f,y+ny*3.4f),out=pixel(g,w,h,x-nx*3.4f,y-ny*3.4f);
   int inf=pixel(g,w,h,x+nx*6,y+ny*6),outf=pixel(g,w,h,x-nx*6,y-ny*6);
   if(in<0||out<0||inf<0||outf<0)continue;count++;
   int near=in-out,far=inf-outf;if(near>0)pos++;
   if(near>=3&&far>=3){hit++;if(k<=5)first++;if(k>=16)last++;quality+=Math.min(1,Math.min(near,far)/17f);}
   else if(near<=-8&&far<=-8){quality+=.18f;}
  }
  if(count<12)return 0;
  return (hit+quality+.35f*pos)/count*(first>1&&last>1?1f:.57f);
 }
 private static boolean intersect(Line v,Line h,float[] q,int off,int w,int height){
  float y=(h.m*v.b+h.b)/(1-h.m*v.m),x=v.m*y+v.b;if(x<2||x>w-3||y<2||y>height-3)return false;q[off]=x/(w-1);q[off+1]=y/(height-1);return true;
 }
 static boolean valid(float[] q){if(q==null||q.length!=8)return false;
  for(int i=0;i<8;i+=2){int j=(i+2)%8,k=(i+4)%8;if(!Float.isFinite(q[i])||!Float.isFinite(q[i+1])||q[i]<0||q[i]>1||q[i+1]<0||q[i+1]>1)return false;
   float dx=q[j]-q[i],dy=q[j+1]-q[i+1];if(dx*dx+dy*dy<.016f||dx*(q[k+1]-q[j+1])-dy*(q[k]-q[j])<.015f)return false;
  }return true;
 }
 static float distance(float[] a,float[] b){if(a==null||b==null)return 2;float worst=0;for(int i=0;i<8;i++)worst=Math.max(worst,Math.abs(a[i]-b[i]));return worst;}
 // Volatile, rectified inside-page pattern only; no image data written or transmitted.
 static float[] pagePattern(Bitmap input,float[] q){
  if(!valid(q))return null;
  float[] src=q.clone();for(int i=0;i<8;i++)src[i]*=i%2==0?input.getWidth()-1:input.getHeight()-1;
  int width=80,height=104;Bitmap aligned=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
  int[] pixels=new int[width*height];try{
   Matrix m=new Matrix();if(!m.setPolyToPoly(src,0,new float[]{0,0,width,0,width,height,0,height},0,4))return null;
   new Canvas(aligned).drawBitmap(input,m,new Paint(Paint.FILTER_BITMAP_FLAG));aligned.getPixels(pixels,0,width,0,0,width,height);
  }finally{aligned.recycle();}
  int n=width+1;int[] sum=new int[n*(height+1)];for(int y=0;y<height;y++)for(int x=0;x<width;x++){
   int p=(y+1)*n+x+1;sum[p]=luma(pixels[y*width+x])+sum[p-1]+sum[p-n]-sum[p-n-1];
  }
  float[] v=new float[80];for(int row=0;row<10;row++)for(int col=0;col<8;col++){
   int xa=8+8*col,xb=xa+8,ya=9+(86*row)/10,yb=9+(86*(row+1))/10,sharp=0;
   for(int y=ya;y<yb;y++)for(int x=xa;x<xb;x++){
    int local=sum[(y+4)*n+x+4]-sum[(y-3)*n+x+4]-sum[(y+4)*n+x-3]+sum[(y-3)*n+x-3];
    if(local-luma(pixels[y*width+x])*49>9*49)sharp++;
   }
   v[row*8+col]=sharp/(float)((yb-ya)*8);
  }
  return v;
 }
 static float patternDistance(float[] a,float[] b){if(a==null||b==null)return -1;float sum=0;for(int i=0;i<a.length;i++)sum+=Math.abs(a[i]-b[i]);return sum/a.length;}
 static final class Stable {
  private static final class Run {
   final ArrayDeque<float[]> recent=new ArrayDeque<>(),patterns=new ArrayDeque<>();
   void clear(){recent.clear();patterns.clear();}
   float[] add(float[] q,float[] pattern,boolean close,float[] firedPattern){
    if(q==null)return null;
    if(close&&patternDistance(firedPattern,pattern)<=.095f){clear();return null;}
    if(!recent.isEmpty()&&(distance(q,recent.peekLast())>.09||(pattern!=null&&!patterns.isEmpty()&&patternDistance(pattern,patterns.peekLast())>.055f)))clear();
    recent.add(q.clone());if(pattern!=null)patterns.add(pattern);
    if(recent.size()>5)recent.removeFirst();if(patterns.size()>5)patterns.removeFirst();if(recent.size()<5)return null;
    float[] median=new float[8];float[] values=new float[5];for(int i=0;i<8;i++){int j=0;for(float[] p:recent)values[j++]=p[i];Arrays.sort(values);median[i]=values[2];}
    // Bounded detector jitter is not drift. Keep the rolling window unless a real jump occurs.
   // Require both small total spread and recurrence of the first/last two estimates.
   float[][] sampled=recent.toArray(new float[0][]);
   for(int i=0;i<8;i++){
    float low=1,high=0;for(float[] sample:sampled){low=Math.min(low,sample[i]);high=Math.max(high,sample[i]);}
    if(high-low>.043f||Math.abs((sampled[0][i]+sampled[1][i])-(sampled[3][i]+sampled[4][i]))>.031f)return null;
    median[i]=Math.max(low+.28f*(high-low),Math.min(high-.28f*(high-low),median[i]));
   }
    if(close){if(patterns.size()!=5)return null;for(float[] p:patterns)if(patternDistance(firedPattern,p)<=.095f||patternDistance(patterns.peekLast(),p)>.055f)return null;}
    return median;
   }
  }
  final Run main=new Run(),refined=new Run();float[] fired,firedPattern;int empty,altEmpty,kind;
  float[] add(float[] q){return add(q,null,null,null);}
  float[] add(float[] q,float[] pattern){return add(q,pattern,null,null);}
  float[] add(float[] q,float[] pattern,float[] alternate,float[] altPattern){
   return add(q,pattern,alternate,altPattern,0);
  }
  float[] add(float[] q,float[] pattern,float[] alternate,float[] altPattern,int type){
   if(q!=null&&type!=kind){kind=type;main.clear();refined.clear();altEmpty=0;}
   if(q==null){if(++empty>=2){main.clear();refined.clear();}if(empty>=3){fired=null;firedPattern=null;}return null;}empty=0;
   if(alternate==null){if(++altEmpty>=2)refined.clear();}else altEmpty=0;
   // Track the region and nearby line-fit independently; never fill a missing fifth frame from the other path.
   float[] primary=main.add(q,pattern,fired!=null&&distance(q,fired)<=.13,firedPattern);
   float[] secondary=refined.add(alternate,altPattern,fired!=null&&distance(alternate,fired)<=.13,firedPattern);
   if(primary==null&&secondary==null)return null;
   fired=primary!=null?primary:secondary;firedPattern=primary!=null?pattern:altPattern;main.clear();refined.clear();return fired;
  }
  void reset(){main.clear();refined.clear();fired=null;firedPattern=null;empty=0;altEmpty=0;}
 }
 // The still and preview can have different center crops of the same camera frame.
 static boolean agreeAcrossFrames(float[] preview,float previewAspect,float[] still,float stillAspect){
  if(!valid(preview)||!valid(still)||previewAspect<=0||stillAspect<=0)return false;
  float sx=Math.min(1,previewAspect/stillAspect),sy=Math.min(1,stillAspect/previewAspect);
  float[] projected=preview.clone();for(int i=0;i<8;i+=2){projected[i]=.5f+(preview[i]-.5f)*sx;projected[i+1]=.5f+(preview[i+1]-.5f)*sy;}
  return distance(projected,still)<.068f;
 }
 // A calibrated camera gives the best rectification. For a clearly projective quadrilateral,
 // estimate focal length from the orthogonality of its two vanishing directions. If the pose
 // gives an unstable estimate, average opposite edge lengths instead of imposing a sheet size.
 static double physicalRatio(float[] q,int w,int h){
  double[] z=new double[8];for(int i=0;i<8;i++)z[i]=(q[i]-.5)*(i%2==0?w-1:h-1);
  double flatW=(norm(z,0,2)+norm(z,4,6))*.5,flatH=(norm(z,0,6)+norm(z,2,4))*.5,flat=flatW/flatH;
  double x1=z[2]-z[4],x2=z[6]-z[4],x3=z[0]-z[2]+z[4]-z[6];
  double y1=z[3]-z[5],y2=z[7]-z[5],y3=z[1]-z[3]+z[5]-z[7];
  double det=x1*y2-x2*y1;if(Math.abs(det)<1e-3)return flat;
  double g=(x3*y2-x2*y3)/det,k=(x1*y3-x3*y1)/det;if(Math.abs(g*k)<.002)return flat;
  double ax=z[2]-z[0]+g*z[2],ay=z[3]-z[1]+g*z[3],bx=z[6]-z[0]+k*z[6],by=z[7]-z[1]+k*z[7];
  double f2=-(ax*bx+ay*by)/(g*k);int max=Math.max(w,h);
  if(!Double.isFinite(f2)||f2<.19*max*max||f2>5.0*max*max)return flat;
  double corrected=Math.sqrt((ax*ax+ay*ay+f2*g*g)/(bx*bx+by*by+f2*k*k));
  return (corrected>.35&&corrected<2.8&&corrected/flat>.68&&corrected/flat<1.47)?corrected:flat;
 }
 private static double norm(double[] q,int i,int j){return Math.hypot(q[i]-q[j],q[i+1]-q[j+1]);}
 static Bitmap crop(Bitmap photo,float[] q,int bound){
  int w=photo.getWidth(),h=photo.getHeight();if(!valid(q)){float k=Math.min(1,bound/(float)Math.max(w,h));return k>=1?photo:Bitmap.createScaledBitmap(photo,Math.max(1,Math.round(k*w)),Math.max(1,Math.round(k*h)),true);}
  float[] pix=q.clone();for(int i=0;i<8;i++)pix[i]*=i%2==0?w-1:h-1;
  double geometricW=(dist(pix,0,2)+dist(pix,4,6))/2,geometricH=(dist(pix,2,4)+dist(pix,6,0))/2;
  double ratio=physicalRatio(q,w,h),wide=Math.sqrt(geometricW*geometricH*ratio),tall=wide/ratio;
  double f=Math.min(1,bound/Math.max(wide,tall));int tw=Math.max(2,(int)Math.round(wide*f)),th=Math.max(2,(int)Math.round(tall*f));
  Matrix m=new Matrix();if(!m.setPolyToPoly(pix,0,new float[]{0,0,tw,0,tw,th,0,th},0,4))return photo;
  Bitmap out=Bitmap.createBitmap(tw,th,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.drawBitmap(photo,m,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));return out;
 }
 private static double dist(float[] q,int i,int j){return Math.hypot(q[i]-q[j],q[i+1]-q[j+1]);}
}
