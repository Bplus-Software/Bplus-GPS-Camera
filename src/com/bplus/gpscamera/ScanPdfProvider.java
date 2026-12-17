package com.bplus.gpscamera;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Shared through Android's temporary read grant only; no directory listing or write access. */
public final class ScanPdfProvider extends ContentProvider {
 @Override public boolean onCreate(){return true;}
 private File file(Uri uri){if(uri.getPathSegments().size()!=1)return null;String name=uri.getLastPathSegment();if(name==null||!name.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.pdf"))return null;return new File(new File(getContext().getCacheDir(),"scan-pdf"),name);}
 @Override public String getType(Uri u){return file(u)==null?null:"application/pdf";}
 @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{File f=file(u);if(f==null||!"r".equals(mode)||!f.isFile())throw new FileNotFoundException();return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);}
 @Override public Cursor query(Uri u,String[] fields,String where,String[] args,String sort){File f=file(u);if(f==null||!f.isFile())return null;if(fields==null)fields=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};MatrixCursor c=new MatrixCursor(fields);Object[] row=new Object[fields.length];for(int i=0;i<fields.length;i++)row[i]=OpenableColumns.DISPLAY_NAME.equals(fields[i])?display(u):OpenableColumns.SIZE.equals(fields[i])?f.length():null;c.addRow(row);return c;}
 private String display(Uri u){String name=u.getQueryParameter("name");return name!=null&&name.length()<=84&&name.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")&&!name.matches(".*[\\p{Cc}/\\\\].*")?name:"B+_Scan.pdf";}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] args){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] args){throw new UnsupportedOperationException();}
}
