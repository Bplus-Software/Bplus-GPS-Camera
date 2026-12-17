package com.bplus.gpscamera;

import java.io.File;
import java.io.IOException;
import java.util.regex.*;

/** The review build intentionally has no update feed or download permissions. */
final class Updates {
 static final Pattern VERSION=Pattern.compile("v?(\\d{1,6})\\.(\\d{1,6})\\.(\\d{1,6})(?:-[a-zA-Z0-9._-]{1,40})?");
 static final class Release {final String tag,apk,digest;final boolean test;final long size;Release(String t,String a,boolean p,String d,long s){tag=t;apk=a;test=p;digest=d;size=s;}}
 static long version(String s){Matcher m=VERSION.matcher(s);if(!m.matches())return -1;return Integer.parseInt(m.group(1))*1000000000000L+Integer.parseInt(m.group(2))*1000000L+Integer.parseInt(m.group(3));}
 interface Progress {void report(int percent)throws IOException;}
 static boolean validAsset(Release release){return false;}
 static void download(Release release,File destination,Progress progress)throws IOException{throw new IOException("Updates disabled in the zoom review build");}
}
