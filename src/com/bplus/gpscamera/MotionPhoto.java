package com.bplus.gpscamera;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;

/** JPEG APP1 XMP followed by the silent ISO BMFF clip. No separate MediaStore video. */
final class MotionPhoto {
 static final int MAX_CLIP=16*1024*1024;
 static final String SUFFIX=".MP.jpg";
 private static final byte[] XMP="http://ns.adobe.com/xap/1.0/\0".getBytes(StandardCharsets.US_ASCII);
 private static final Pattern VIDEO_LENGTH=Pattern.compile("Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"([0-9]{1,8})\"");
 static boolean named(String name){return name!=null&&name.startsWith("Bplus_Gps_")&&name.endsWith(SUFFIX);}
 static byte[] packet(long len,long time){
  String x="<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\"><rdf:Description rdf:about=\"\" xmlns:Camera=\"http://ns.google.com/photos/1.0/camera/\" xmlns:Container=\"http://ns.google.com/photos/1.0/container/\" xmlns:Item=\"http://ns.google.com/photos/1.0/container/item/\" Camera:MotionPhoto=\"1\" Camera:MotionPhotoVersion=\"1\" Camera:MotionPhotoPresentationTimestampUs=\""+time+"\"><Container:Directory><rdf:Seq><rdf:li rdf:parseType=\"Resource\"><Container:Item Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\" Item:Length=\"0\" Item:Padding=\"0\"/></rdf:li><rdf:li rdf:parseType=\"Resource\"><Container:Item Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\""+len+"\"/></rdf:li></rdf:Seq></Container:Directory></rdf:Description></rdf:RDF></x:xmpmeta>";
  return x.getBytes(StandardCharsets.UTF_8);
 }
 static void write(OutputStream sink,byte[] cover,File clip,long time)throws IOException{
  if(cover==null||cover.length<4||(cover[0]&255)!=255||(cover[1]&255)!=216||(cover[cover.length-2]&255)!=255||(cover[cover.length-1]&255)!=217)throw new IOException("Invalid cover JPEG");
  long len=clip.length();if(len<16||len>MAX_CLIP)throw new IOException("Invalid motion length");
  try(DataInputStream video=new DataInputStream(new BufferedInputStream(new FileInputStream(clip)))){
   byte[] header=new byte[8];video.readFully(header);if(!ftyp(header))throw new IOException("Invalid motion MP4");
   byte[] packet=packet(len,time);DataOutputStream out=new DataOutputStream(sink);
   int point=2;
   if(cover.length>=8&&(cover[2]&255)==255&&(cover[3]&255)==224){int app0=((cover[4]&255)<<8)|(cover[5]&255);if(app0>=2&&app0+4<cover.length-2)point=app0+4;}
   out.write(cover,0,point);out.writeShort(0xffe1);out.writeShort(XMP.length+packet.length+2);out.write(XMP);out.write(packet);out.write(cover,point,cover.length-point);out.write(header);
   copy(video,out,len-8);if(video.read()!=-1)throw new IOException("Motion length changed");
  }
 }
 static boolean ftyp(byte[] h){return h.length>=8&&h[4]=='f'&&h[5]=='t'&&h[6]=='y'&&h[7]=='p';}
 static long clipLength(InputStream in)throws IOException{
  DataInputStream d=new DataInputStream(in);if(d.readUnsignedShort()!=0xffd8)throw new IOException("Invalid motion JPEG");
  int marker=d.readUnsignedShort();if(marker==0xffe0){int app0=d.readUnsignedShort()-2;if(app0<0||app0>4096)throw new IOException("Invalid JFIF header");d.readFully(new byte[app0]);marker=d.readUnsignedShort();}if(marker!=0xffe1)throw new IOException("Missing motion XMP");
  int n=d.readUnsignedShort()-2;if(n<XMP.length||n>8192)throw new IOException("Invalid motion XMP size");
  byte[] segment=new byte[n];d.readFully(segment);for(int i=0;i<XMP.length;i++)if(segment[i]!=XMP[i])throw new IOException("Missing motion namespace");
  String x=new String(segment,XMP.length,n-XMP.length,StandardCharsets.UTF_8);Matcher m=VIDEO_LENGTH.matcher(x);
  if(!x.contains("Camera:MotionPhoto=\"1\"")||!m.find())throw new IOException("Missing motion data");
  long len=Long.parseLong(m.group(1));if(len<16||len>MAX_CLIP)throw new IOException("Invalid motion length");return len;
 }
 static void extract(java.nio.channels.FileChannel src,OutputStream out,long whole,long length)throws IOException{
  long offset=whole-length;if(length<16||length>MAX_CLIP||offset<8)throw new IOException("Invalid motion offset");
  src.position(offset-2);DataInputStream data=new DataInputStream(java.nio.channels.Channels.newInputStream(src));if(data.readUnsignedShort()!=0xffd9)throw new IOException("Invalid JPEG boundary");
  byte[] header=new byte[8];data.readFully(header);if(!ftyp(header))throw new IOException("Invalid video boundary");out.write(header);copy(data,out,length-8);
 }
 private static void copy(InputStream in,OutputStream out,long left)throws IOException{
  byte[] block=new byte[8192];while(left>0){int n=in.read(block,0,(int)Math.min(block.length,left));if(n<0)throw new EOFException();out.write(block,0,n);left-=n;}
 }
}
