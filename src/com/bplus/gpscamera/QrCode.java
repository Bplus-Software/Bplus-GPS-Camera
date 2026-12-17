package com.bplus.gpscamera;
import java.nio.charset.StandardCharsets;
// Self-contained QR encoder: byte mode, error correction level M, versions 1-9.
final class QrCode {
  // Per version, level M: {eccCodewordsPerBlock, blocksGroup1, dataCodewordsGroup1, blocksGroup2, dataCodewordsGroup2}
  static final int[][] BLOCKS={{10,1,16,0,0},{16,1,28,0,0},{26,1,44,0,0},{18,2,32,0,0},{24,2,43,0,0},{16,4,27,0,0},{18,4,31,0,0},{22,2,38,2,39},{22,3,36,2,37}};
  static final int[][] ALIGN={{},{6,18},{6,22},{6,26},{6,30},{6,34},{6,22,38},{6,24,42},{6,26,46}};
  static String cachedUrl; static boolean[][] cachedMatrix;
  static synchronized boolean[][] modules(String url){
    if(url.equals(cachedUrl))return cachedMatrix;
    cachedMatrix=encode(url);cachedUrl=url;return cachedMatrix;
  }
  static boolean[][] encode(String text){
    byte[] data=text.getBytes(StandardCharsets.UTF_8);
    for(int v=0;v<9;v++){
      int[] b=BLOCKS[v];
      int capacity=(b[1]*b[2]+b[3]*b[4])*8;
      if(12+8*data.length<=capacity){
        boolean[][] best=null;int bestPenalty=Integer.MAX_VALUE;
        for(int mask=0;mask<8;mask++){boolean[][] m=encode(text,v+1,mask);int p=penalty(m);if(p<bestPenalty){bestPenalty=p;best=m;}}
        return best;
      }
    }
    throw new IllegalArgumentException("QR payload too long");
  }
  static boolean[][] encode(String text,int version,int mask){
    byte[] payload=text.getBytes(StandardCharsets.UTF_8);
    int[] b=BLOCKS[version-1];
    int dataCodewords=b[1]*b[2]+b[3]*b[4];
    int capacity=dataCodewords*8;
    int[] bits=new int[capacity];int bi=0;
    bi=append(bits,bi,4,4);bi=append(bits,bi,payload.length,8);
    for(byte d:payload)bi=append(bits,bi,d&0xff,8);
    for(int i=0;i<4&&bi<capacity;i++)bits[bi++]=0;
    while(bi%8!=0)bits[bi++]=0;
    int[] cw=new int[dataCodewords];
    for(int i=0;i<bi/8;i++)for(int j=0;j<8;j++)cw[i]|=bits[i*8+j]<<(7-j);
    for(int i=bi/8,pad=0;i<dataCodewords;i++,pad++)cw[i]=(pad%2==0)?0xEC:0x11;
    // Split into blocks and compute error correction.
    int blocks=b[1]+b[3];int[][] data=new int[blocks][];int[][] ecc=new int[blocks][];
    int pos=0,idx=0;
    for(int g=0;g<2;g++){int count=g==0?b[1]:b[3],len=g==0?b[2]:b[4];
      for(int k=0;k<count;k++){data[idx]=new int[len];for(int j=0;j<len;j++)data[idx][j]=cw[pos++];ecc[idx]=ecc(data[idx],b[0]);idx++;}}
    int total=dataCodewords+blocks*b[0];
    int[] interleaved=new int[total];int o=0;
    int maxData=b[3]>0?b[4]:b[2];
    for(int j=0;j<maxData;j++)for(int k=0;k<blocks;k++)if(j<data[k].length)interleaved[o++]=data[k][j];
    for(int j=0;j<b[0];j++)for(int k=0;k<blocks;k++)interleaved[o++]=ecc[k][j];
    // Build matrix.
    int size=17+4*version;
    boolean[][] m=new boolean[size][size];boolean[][] fn=new boolean[size][size];
    finder(m,fn,3,3);finder(m,fn,size-4,3);finder(m,fn,3,size-4);
    for(int i=8;i<size-8;i++){boolean v=i%2==0;m[6][i]=v;fn[6][i]=true;m[i][6]=v;fn[i][6]=true;}
    int[] ap=ALIGN[version-1];
    for(int ci=0;ci<ap.length;ci++)for(int cj=0;cj<ap.length;cj++){
      if((ci==0&&cj==0)||(ci==0&&cj==ap.length-1)||(ci==ap.length-1&&cj==0))continue;
      int cy=ap[ci],cx=ap[cj];
      for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++){int d=Math.max(Math.abs(dx),Math.abs(dy));m[cy+dy][cx+dx]=d!=1;fn[cy+dy][cx+dx]=true;}}
    m[size-8][8]=true;fn[size-8][8]=true;
    int versionInfo=0;
    if(version>=7){
      int f=version<<12;
      for(int i=17;i>=12;i--)if(((f>>i)&1)!=0)f^=0x1F25<<(i-12);
      versionInfo=(version<<12)|f;
      for(int i=0;i<18;i++){fn[i/3][size-11+i%3]=true;fn[size-11+i%3][i/3]=true;}
    }
    for(int i=0;i<9;i++){fn[8][i]=true;fn[i][8]=true;}
    for(int i=0;i<8;i++){fn[8][size-1-i]=true;fn[size-1-i][8]=true;}
    // Place data bits, zigzag from bottom right.
    int bitIndex=0;int totalBits=total*8;boolean up=true;
    for(int x=size-1;x>0;x-=2){
      if(x==6)x=5;
      for(int j=0;j<size;j++){
        int y=up?size-1-j:j;
        for(int k=0;k<2;k++){
          int col=x-k;
          if(fn[y][col])continue;
          boolean bit=bitIndex<totalBits&&((interleaved[bitIndex/8]>>(7-bitIndex%8))&1)!=0;
          bitIndex++;
          m[y][col]=bit^mask(mask,y,col);
        }
      }
      up=!up;
    }
    // Format information, level M (indicator 00).
    int data5=mask; // level M indicator bits are 00, so the 5-bit field is just the mask
    int f=data5<<10;
    for(int i=14;i>=10;i--)if(((f>>i)&1)!=0)f^=0x537<<(i-10);
    int info=((data5<<10)|f)^0x5412;
    for(int i=0;i<15;i++){boolean bit=((info>>i)&1)!=0;
      if(i<6)m[i][8]=bit;else if(i==6)m[7][8]=bit;else if(i==7)m[8][8]=bit;else if(i==8)m[8][7]=bit;else m[8][14-i]=bit;
      if(i<8)m[8][size-1-i]=bit;else m[size-15+i][8]=bit;}
    if(version>=7)for(int i=0;i<18;i++){boolean bit=((versionInfo>>i)&1)!=0;
      m[i/3][size-11+i%3]=bit;m[size-11+i%3][i/3]=bit;}
    return m;
  }
  static int append(int[] bits,int i,int value,int n){for(int k=n-1;k>=0;k--)bits[i++]=(value>>k)&1;return i;}
  static void finder(boolean[][] m,boolean[][] fn,int cx,int cy){
    int size=m.length;
    for(int dy=-4;dy<=4;dy++)for(int dx=-4;dx<=4;dx++){
      int x=cx+dx,y=cy+dy;if(x<0||y<0||x>=size||y>=size)continue;
      int d=Math.max(Math.abs(dx),Math.abs(dy));
      m[y][x]=d==3||d<=1;fn[y][x]=true;
    }
  }
  static boolean mask(int mask,int y,int x){
    switch(mask){
      case 0:return (y+x)%2==0;
      case 1:return y%2==0;
      case 2:return x%3==0;
      case 3:return (y+x)%3==0;
      case 4:return (y/2+x/3)%2==0;
      case 5:return (y*x)%2+(y*x)%3==0;
      case 6:return ((y*x)%2+(y*x)%3)%2==0;
      default:return ((y+x)%2+(y*x)%3)%2==0;
    }
  }
  static int[] gfExp=new int[512];static int[] gfLog=new int[256];
  static {int x=1;for(int i=0;i<255;i++){gfExp[i]=x;gfLog[x]=i;x<<=1;if(x>=256)x^=0x11D;}for(int i=255;i<512;i++)gfExp[i]=gfExp[i-255];}
  static int gfMul(int a,int b){return a==0||b==0?0:gfExp[gfLog[a]+gfLog[b]];}
  static int[] ecc(int[] data,int degree){
    int[] gen={1};
    for(int i=0;i<degree;i++){int[] next=new int[gen.length+1];
      for(int j=0;j<gen.length;j++){next[j]^=gfMul(gen[j],gfExp[i]);next[j+1]^=gen[j];}
      gen=next;}
    int[] out=new int[degree];
    for(int d:data){int factor=d^out[0];
      System.arraycopy(out,1,out,0,degree-1);out[degree-1]=0;
      for(int j=0;j<degree;j++)out[j]^=gfMul(gen[degree-1-j],factor);}
    return out;
  }
  static int penalty(boolean[][] m){
    int size=m.length,pen=0;
    for(int y=0;y<size;y++)pen+=runs(m[y]);
    for(int x=0;x<size;x++){boolean[] col=new boolean[size];for(int y=0;y<size;y++)col[y]=m[y][x];pen+=runs(col);}
    for(int y=0;y<size-1;y++)for(int x=0;x<size-1;x++){boolean v=m[y][x];if(m[y][x+1]==v&&m[y+1][x]==v&&m[y+1][x+1]==v)pen+=3;}
    boolean[] p1={true,false,true,true,true,false,true,false,false,false,false};
    boolean[] p2={false,false,false,false,true,false,true,true,true,false,true};
    for(int y=0;y<size;y++)for(int x=0;x<=size-11;x++){if(match(m,p1,x,y,true)||match(m,p2,x,y,true))pen+=40;}
    for(int x=0;x<size;x++)for(int y=0;y<=size-11;y++){if(match(m,p1,y,x,false)||match(m,p2,y,x,false))pen+=40;}
    int dark=0;for(boolean[] row:m)for(boolean v:row)if(v)dark++;
    pen+=Math.abs(dark*20-size*size*10)/(size*size)*10;
    return pen;
  }
  static int runs(boolean[] line){int pen=0,run=1;
    for(int i=1;i<line.length;i++){if(line[i]==line[i-1]){run++;}else{if(run>=5)pen+=run-2;run=1;}}
    if(run>=5)pen+=run-2;return pen;
  }
  static boolean match(boolean[][] m,boolean[] pat,int a,int b,boolean row){
    for(int i=0;i<11;i++)if((row?m[b][a+i]:m[a+i][b])!=pat[i])return false;
    return true;
  }
}
