package com.mygallery.app;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Writes a new photo or video into the TeddyGallary folder of the phone. */
class Saver {
    interface Writer { void write(OutputStream out) throws Exception; }

    static void save(Context c, boolean video, String name, String mime, Writer writer) throws Exception {
        String folder = video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put("_display_name", name);
            v.put("mime_type", mime);
            v.put("relative_path", folder + "/TeddyGallary");
            v.put("is_pending", 1);
            Uri uri = c.getContentResolver().insert(video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            boolean done = false;
            try {
                OutputStream out = c.getContentResolver().openOutputStream(uri);
                try { writer.write(out); } finally { out.close(); }
                ContentValues finished = new ContentValues();
                finished.put("is_pending", 0);
                c.getContentResolver().update(uri, finished, null, null);
                done = true;
            } finally {
                if (!done) c.getContentResolver().delete(uri, null, null);
            }
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(folder), "TeddyGallary");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create folder");
            File file = new File(dir, name);
            boolean done = false;
            try {
                OutputStream out = new FileOutputStream(file);
                try { writer.write(out); } finally { out.close(); }
                done = true;
            } finally {
                if (!done) file.delete();
            }
            MediaScannerConnection.scanFile(c.getApplicationContext(), new String[] {file.getPath()}, null, null);
        }
    }
}
