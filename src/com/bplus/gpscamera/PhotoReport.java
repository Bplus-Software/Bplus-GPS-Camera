package com.bplus.gpscamera;

import android.graphics.*;
import android.text.*;
import java.io.*;

/** Offline report using only selected stamped photos, preserving the entire frame and attribution. */
final class PhotoReport {
 interface Photos { Bitmap get(int index) throws IOException; }
 static final int MAX_PAGES=50;
 static void write(OutputStream out,int total,Photos photos,String project,boolean ar) throws IOException {
  if(total<1||total>MAX_PAGES)throw new IOException("Invalid report photo count");
  // Encode one page at a time to bound memory as the number of photos grows.
  PdfWriter pdf=new PdfWriter(out,2+total*4);
  pdf.ascii("%PDF-1.4\n");
  pdf.obj(1,"<< /Type /Catalog /Pages 2 0 R >>");
  StringBuilder kids=new StringBuilder("[");for(int i=0;i<total;i++)kids.append(3+i*4).append(" 0 R ");
  pdf.obj(2,"<< /Type /Pages /Count "+total+" /Kids "+kids+"] >>");
  for(int i=0;i<total;i++){
   Bitmap photo=photos.get(i);if(photo==null)throw new IOException("Could not read selected photo");
   Bitmap page=Bitmap.createBitmap(1190,1684,Bitmap.Config.ARGB_8888);
   byte[] jpeg;
   try{Canvas c=new Canvas(page);c.scale(2,2);drawPage(c,photo,project,i+1,total,ar);ByteArrayOutputStream bytes=new ByteArrayOutputStream();if(!page.compress(Bitmap.CompressFormat.JPEG,94,bytes))throw new IOException("Could not encode report page");jpeg=bytes.toByteArray();}
   finally{page.recycle();photo.recycle();}
   int n=3+i*4;
   pdf.obj(n,"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources "+(n+1)+" 0 R /Contents "+(n+2)+" 0 R >>");
   pdf.obj(n+1,"<< /XObject << /PageImage "+(n+3)+" 0 R >> >>");
   pdf.stream(n+2,"", "q 595 0 0 842 0 0 cm /PageImage Do Q".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
   pdf.stream(n+3,"/Type /XObject /Subtype /Image /Width 1190 /Height 1684 /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode ",jpeg);
  }
  pdf.finish();
 }
 private static final class PdfWriter {
  final OutputStream out; final long[] offsets;long offset;
  PdfWriter(OutputStream target,int count){out=target;offsets=new long[count+1];}
  void raw(byte[] b)throws IOException{out.write(b);offset+=b.length;}
  void ascii(String s)throws IOException{raw(s.getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
  void start(int i)throws IOException{offsets[i]=offset;ascii(i+" 0 obj\n");}
  void obj(int i,String s)throws IOException{start(i);ascii(s+"\nendobj\n");}
  void stream(int i,String dict,byte[] data)throws IOException{start(i);ascii("<< "+dict+"/Length "+data.length+" >>\nstream\n");raw(data);ascii("\nendstream\nendobj\n");}
  void finish()throws IOException{long xref=offset;ascii("xref\n0 "+offsets.length+"\n0000000000 65535 f \n");for(int i=1;i<offsets.length;i++)ascii(String.format(java.util.Locale.US,"%010d 00000 n \n",offsets[i]));ascii("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");}
 }
 static void drawPage(Canvas c,Bitmap photo,String project,int index,int total,boolean ar){
  c.drawColor(Color.WHITE);
  Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  ink.setColor(0xff182939);ink.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));ink.setTextSize(11);
  c.drawText("B+ GPS Camera",40,47,ink);
  text(c,ar?"تقرير الصور الميدانية":"Field photo report",22,64,ar,true);
  if(project!=null&&!project.isEmpty())text(c,(ar?"المشروع: ":"Project: ")+project,12,105,ar,false);
  ink.setColor(0xffdce5ef);c.drawRect(40,146,555,147,ink);
  RectF box=new RectF(40,160,555,778);
  float scale=Math.min(box.width()/photo.getWidth(),box.height()/photo.getHeight());
  float halfW=photo.getWidth()*scale/2,halfH=photo.getHeight()*scale/2;
  c.drawBitmap(photo,null,new RectF(box.centerX()-halfW,box.centerY()-halfH,box.centerX()+halfW,box.centerY()+halfH),ink);
  ink.setColor(0xffdce5ef);c.drawRect(40,789,555,790,ink);
  text(c,(ar?"صورة ":"Photo ")+index+(ar?" من ":" of ")+total,11,800,ar,false);
 }
 private static void text(Canvas c,String value,int size,int y,boolean ar,boolean bold){
  TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xff182939);p.setTextSize(size);
  p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
  StaticLayout layout=StaticLayout.Builder.obtain(value,0,value.length(),p,515)
   .setTextDirection(ar?TextDirectionHeuristics.RTL:TextDirectionHeuristics.LTR)
   .setEllipsize(TextUtils.TruncateAt.END).setMaxLines(2).build();
  c.save();c.translate(40,y);layout.draw(c);c.restore();
 }
}
