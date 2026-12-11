package com.zoeykl.simpleshell;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class ShareFile extends ContentProvider {
    static Uri uri(Context context,File file){
        return new Uri.Builder().scheme("content").authority(context.getPackageName()+".files")
                .appendPath(file.getAbsolutePath()).build();
    }

    @Override public boolean onCreate(){return true;}

    private File allowed(Uri uri)throws IOException {
        if(uri.getPathSegments().size()!=1)throw new FileNotFoundException();
        File file=new File(uri.getLastPathSegment()).getCanonicalFile();
        String workspace=new File(getContext().getFilesDir(),"SimpleFiles").getCanonicalPath();
        String shared=Environment.getExternalStorageDirectory().getCanonicalPath();
        if(!file.isFile()||(!file.getPath().startsWith(workspace+File.separator)
                && !file.getPath().startsWith(shared+File.separator)))throw new FileNotFoundException();
        return file;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException {
        if(!"r".equals(mode))throw new FileNotFoundException();
        try{return ParcelFileDescriptor.open(allowed(uri),ParcelFileDescriptor.MODE_READ_ONLY);}
        catch(IOException e){throw new FileNotFoundException();}
    }

    @Override public String getType(Uri uri){
        try{return Explorer.type(allowed(uri).getName());}
        catch(IOException e){return null;}
    }

    @Override public Cursor query(Uri uri,String[] columns,String selection,String[] args,String order){
        if(columns==null)columns=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor data=new MatrixCursor(columns);
        try{
            File file=allowed(uri);
            Object[] row=new Object[columns.length];
            for(int i=0;i<columns.length;i++){
                if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))row[i]=file.getName();
                if(OpenableColumns.SIZE.equals(columns[i]))row[i]=file.length();
            }
            data.addRow(row);
        }catch(IOException ignored){}
        return data;
    }

    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
}
