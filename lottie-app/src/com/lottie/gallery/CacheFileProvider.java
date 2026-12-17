package com.lottie.gallery;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Read-only provider for edited JSON files shared from the app cache. */
public final class CacheFileProvider extends ContentProvider {
    @Override public boolean onCreate(){ return true; }

    private File resolve(Uri uri) throws FileNotFoundException {
        String name=uri.getLastPathSegment();
        if(name==null || name.trim().isEmpty())throw new FileNotFoundException("Missing file name");
        File dir=new File(getContext().getCacheDir(),"shared");
        try{
            File root=dir.getCanonicalFile();
            File file=new File(root,name).getCanonicalFile();
            if(!file.getPath().startsWith(root.getPath()+File.separator) || !file.isFile())
                throw new FileNotFoundException("File not found");
            return file;
        }catch(java.io.IOException e){ throw new FileNotFoundException("Invalid file path"); }
    }

    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] selectionArgs,String sortOrder){
        try{
            File file=resolve(uri);
            String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
            MatrixCursor cursor=new MatrixCursor(cols,1);
            Object[] row=new Object[cols.length];
            for(int i=0;i<cols.length;i++){
                if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]=file.getName();
                else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=file.length();
            }
            cursor.addRow(row); return cursor;
        }catch(FileNotFoundException e){ return null; }
    }

    @Override public String getType(Uri uri){ return "application/json"; }
    @Override public Uri insert(Uri uri,ContentValues values){ return null; }
    @Override public int delete(Uri uri,String selection,String[] selectionArgs){ return 0; }
    @Override public int update(Uri uri,ContentValues values,String selection,String[] selectionArgs){ return 0; }

    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Read only");
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
}
