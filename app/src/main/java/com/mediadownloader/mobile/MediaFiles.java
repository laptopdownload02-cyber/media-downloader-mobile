package com.mediadownloader.mobile;
import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.*;
final class MediaFiles {
    interface Writer{void write(OutputStream out)throws Exception;}
    static Uri save(Context c,String filename,String mime,String folder,Writer writer)throws Exception{
        ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,filename);v.put(MediaStore.MediaColumns.MIME_TYPE,mime);v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Media Downloader/"+folder);v.put(MediaStore.MediaColumns.IS_PENDING,1);
        ContentResolver r=c.getContentResolver();Uri uri=r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("Cannot create file");
        try{try(OutputStream out=r.openOutputStream(uri)){if(out==null)throw new IOException("Cannot open file");writer.write(out);}v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(r.update(uri,v,null,null)==0)throw new IOException("Cannot publish file");return uri;}catch(Exception e){r.delete(uri,null,null);throw e;}
    }
    static void export(Context c,File f)throws Exception{
        String name=f.getName();String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(java.util.Locale.ROOT);String mime=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);if(mime==null)mime="application/octet-stream";
        save(c,name,mime,Rules.imageFile(name)?"Images":"Videos",out->{try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}});
    }
}
