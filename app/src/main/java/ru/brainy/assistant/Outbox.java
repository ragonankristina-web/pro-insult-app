package ru.brainy.assistant;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public class Outbox extends ContentProvider {
    static Uri uri(File file){return Uri.parse("content://ru.brainy.assistant.files/"+file.getName());}
    private File file(Uri uri){
        String name=uri.getLastPathSegment();
        if(name==null || !name.matches("[a-f0-9-]{36}\\.(mp4|m4a|png)"))throw new SecurityException();
        return new File(getContext().getCacheDir(),name);
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri u){
        String name=file(u).getName();
        return name.endsWith(".png")?"image/png":name.endsWith(".mp4")?"video/mp4":"audio/mp4";
    }
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new SecurityException();
        return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){
        File f=file(u);
        String[] columns=projection!=null?projection:new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(columns);
        MatrixCursor.RowBuilder row=c.newRow();
        for(String key:columns)row.add(OpenableColumns.SIZE.equals(key)?f.length():OpenableColumns.DISPLAY_NAME.equals(key)?f.getName():null);
        return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] args){throw new UnsupportedOperationException();}
}
