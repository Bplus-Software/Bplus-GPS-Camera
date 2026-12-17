package com.bplus.gpscamera;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.ArrayDeque;

final class LogoTouchup {
 final Bitmap source; final int background;
 final ArrayDeque<Step> history=new ArrayDeque<>();
 Bitmap current; int removed; float markerX=-1,markerY=-1;
 private static final class Step{
  final Bitmap image;final float x,y;Step(Bitmap image,float x,float y){this.image=image;this.x=x;this.y=y;}
 }
 LogoTouchup(Bitmap source,Bitmap start){this.source=source;current=start;background=LogoCutout.dominantBackground(source);}
 boolean remove(int x,int y){if(background==0)return false;Bitmap next=LogoCutout.removeSelectedIsland(source,current,x,y,background);if(next==current)return false;
  history.addLast(new Step(current,markerX,markerY));while(history.size()>6)history.removeFirst();current=next;removed++;markerX=x+.5f;markerY=y+.5f;return true;
 }
 boolean undo(){if(history.isEmpty())return false;Step previous=history.removeLast();current=previous.image;markerX=previous.x;markerY=previous.y;removed--;return true;}
 static File derivative(File dir,Bitmap source)throws IOException{
  try{MessageDigest sha=MessageDigest.getInstance("SHA-256");int w=source.getWidth(),h=source.getHeight();ByteBuffer bytes=ByteBuffer.allocate(Math.max(w*4,8));sha.update(bytes.putInt(w).putInt(h).array(),0,8);int[] row=new int[w];
   for(int y=0;y<h;y++){source.getPixels(row,0,w,0,y,w,1);bytes.clear();for(int pixel:row)bytes.putInt(pixel);sha.update(bytes.array(),0,w*4);}
   StringBuilder hex=new StringBuilder();for(byte b:sha.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return new File(dir,"logo-touchup-"+hex+".png");
  }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
 }
 static Bitmap load(File dir,Bitmap source){try{android.util.AtomicFile file=new android.util.AtomicFile(derivative(dir,source));try(InputStream in=file.openRead()){Bitmap b=BitmapFactory.decodeStream(in);return b!=null&&b.getWidth()==source.getWidth()&&b.getHeight()==source.getHeight()?b:null;}}catch(IOException|RuntimeException e){return null;}}
 static void save(File dir,Bitmap source,Bitmap result)throws IOException{
  android.util.AtomicFile file=new android.util.AtomicFile(derivative(dir,source));FileOutputStream out=file.startWrite();
  try{if(!result.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Cannot write PNG");file.finishWrite(out);}catch(IOException|RuntimeException e){file.failWrite(out);throw e;}
 }
 static final class Board extends View {
  final LogoTouchup edit;final Runnable changed;final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG); final RectF dst=new RectF();
  final ScaleGestureDetector scaler;float zoom=1,dx,dy,downX,downY,lastX,lastY,tapX,tapY;boolean drag,multi;
  Board(Context context,LogoTouchup edit,Runnable changed){super(context);this.edit=edit;this.changed=changed;setClickable(true);
   scaler=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){@Override public boolean onScale(ScaleGestureDetector d){changeZoom(d.getScaleFactor(),d.getFocusX(),d.getFocusY());return true;}});scaler.setQuickScaleEnabled(false);
  }
  void changeZoom(float factor,float x,float y){float old=zoom;zoom=Math.max(1,Math.min(5,old*factor));dx=x-getWidth()/2f-((x-getWidth()/2f)-dx)*zoom/old;dy=y-getHeight()/2f-((y-getHeight()/2f)-dy)*zoom/old;place();invalidate();}
  void place(){float scale=.86f*zoom*Math.min(getWidth()/(float)edit.current.getWidth(),getHeight()/(float)edit.current.getHeight());
   float w=edit.current.getWidth()*scale,h=edit.current.getHeight()*scale;
   float maxX=Math.max(0,(w-getWidth())/2+16),maxY=Math.max(0,(h-getHeight())/2+16);
   if(zoom<=1){dx=0;dy=0;}else{dx=Math.max(-maxX,Math.min(maxX,dx));dy=Math.max(-maxY,Math.min(maxY,dy));}
   float x=getWidth()/2f+dx,y=getHeight()/2f+dy;dst.set(x-w/2,y-h/2,x+w/2,y+h/2);
  }
  @Override protected void onDraw(Canvas c){c.drawColor(0xfff6f8fd);int step=Math.max(9,Math.round(13*getResources().getDisplayMetrics().density));pen.setColor(0xffe5ecf5);
   for(int y=0;y<getHeight();y+=step)for(int x=0;x<getWidth();x+=step)if((x/step+y/step)%2==0)c.drawRect(x,y,x+step,y+step,pen);
   place();pen.setColor(Color.WHITE);c.drawBitmap(edit.current,null,dst,pen);
   if(edit.markerX>=0){float x=dst.left+edit.markerX*dst.width()/edit.current.getWidth(),y=dst.top+edit.markerY*dst.height()/edit.current.getHeight();
    pen.setColor(0xff337bc3);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(2);c.drawCircle(x,y,14,pen);pen.setStyle(Paint.Style.FILL);c.drawCircle(x,y,2.5f,pen);}
  }
  @Override public boolean onTouchEvent(MotionEvent event){if(!isEnabled())return false;scaler.onTouchEvent(event);float x=event.getX(),y=event.getY();switch(event.getActionMasked()){
   case MotionEvent.ACTION_DOWN:downX=lastX=x;downY=lastY=y;drag=false;multi=false;getParent().requestDisallowInterceptTouchEvent(true);return true;
   case MotionEvent.ACTION_POINTER_DOWN:multi=true;return true;
   case MotionEvent.ACTION_MOVE:if(!multi&&!scaler.isInProgress()){int slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();if(Math.hypot(x-downX,y-downY)>slop)drag=true;if(drag&&zoom>1){dx+=x-lastX;dy+=y-lastY;invalidate();}lastX=x;lastY=y;}return true;
   case MotionEvent.ACTION_UP:getParent().requestDisallowInterceptTouchEvent(false);if(!drag&&!multi){tapX=x;tapY=y;performClick();}return true;
   case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);return true;
   default:return true;
  }}
  @Override public boolean performClick(){super.performClick();place();if(dst.contains(tapX,tapY)&&edit.remove((int)((tapX-dst.left)*edit.current.getWidth()/dst.width()),(int)((tapY-dst.top)*edit.current.getHeight()/dst.height()))){invalidate();changed.run();return true;}return false;
  }
 }
}
