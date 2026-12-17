package com.bplus.gpscamera;

import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import java.io.*;
import java.util.*;

final class UpdateInstaller {
 static void verify(PackageManager pm,String packageName,File apk,Updates.Release release)throws IOException {
  try{PackageInfo installed=pm.getPackageInfo(packageName,PackageManager.GET_SIGNING_CERTIFICATES), candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
   if(candidate==null||candidate.signingInfo==null||installed.signingInfo==null||!matches(packageName,installed.getLongVersionCode(),installed.signingInfo.getApkContentsSigners(),candidate,release,candidate.signingInfo.getApkContentsSigners()))throw new IOException("APK package, version, or signer mismatch");
  }catch(PackageManager.NameNotFoundException|RuntimeException e){throw new IOException("Cannot verify APK identity",e);}
 }
 static boolean matches(String expected,long installed,Signature[] current,PackageInfo candidate,Updates.Release release,Signature[] next){
  return expected.equals(candidate.packageName)&&candidate.getLongVersionCode()>installed&&candidate.versionName!=null&&Updates.version(candidate.versionName)>=0&&Updates.version(candidate.versionName)==Updates.version(release.tag)&&current!=null&&next!=null&&current.length>0&&current.length==next.length&&new HashSet<>(Arrays.asList(current)).equals(new HashSet<>(Arrays.asList(next)));
 }
 static int stage(PackageInstaller installer,String packageName,File apk)throws IOException {
  PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);params.setAppPackageName(packageName);params.setSize(apk.length());if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
  int id=installer.createSession(params);boolean ok=false;
  try{try(PackageInstaller.Session session=installer.openSession(id);FileInputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("base.apk",0,apk.length())){
   byte[] buffer=new byte[32768];int n;while((n=in.read(buffer))!=-1){if(Thread.currentThread().isInterrupted())throw new IOException("Install staging canceled");out.write(buffer,0,n);}session.fsync(out);}ok=true;
  }finally{if(!ok)abandon(installer,id);}return id;
 }
 static void abandon(PackageInstaller installer,int id){if(id>=0)try{installer.abandonSession(id);}catch(RuntimeException ignored){}}
}
