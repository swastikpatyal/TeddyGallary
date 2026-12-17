package com.mygallery.app;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.provider.MediaStore;
import android.util.Size;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

class Media {
    long id, date, size, duration;
    int width, height, orientation;
    boolean video;
    String name, bucketId, bucket, mime;
    Uri uri;

    static List<Media> load(Context c) {
        List<Media> out = new ArrayList<Media>();
        query(c, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, out);
        query(c, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, out);
        Collections.sort(out, new Comparator<Media>() {
            public int compare(Media a, Media b) { return Long.compare(b.date, a.date); }
        });
        return out;
    }

    private static void query(Context c, Uri base, boolean video, List<Media> out) {
        List<String> cols = new ArrayList<String>();
        Collections.addAll(cols, "_id", "bucket_id", "bucket_display_name", "date_added", "date_modified",
                "_display_name", "_size", "width", "height", "mime_type", video ? "duration" : "orientation");
        Cursor q = null;
        try {
            q = c.getContentResolver().query(base, cols.toArray(new String[0]), null, null, null);
            while (q != null && q.moveToNext()) {
                Media m = new Media();
                m.video = video;
                m.id = q.getLong(0);
                m.bucketId = String.valueOf(q.getString(1));
                m.bucket = q.getString(2) == null ? "Other" : q.getString(2);
                m.date = q.getLong(4) > 0 ? q.getLong(4) : q.getLong(3);
                m.name = q.getString(5);
                m.size = q.getLong(6);
                m.width = q.getInt(7);
                m.height = q.getInt(8);
                m.mime = q.getString(9);
                if (video) m.duration = q.getLong(10); else m.orientation = q.getInt(10);
                m.uri = ContentUris.withAppendedId(base, m.id);
                out.add(m);
            }
        } catch (Exception e) {
            android.util.Log.e("Gallery", "query failed", e);
        } finally {
            if (q != null) q.close();
        }
    }

    Bitmap thumbnail(Context c, int px) {
        ContentResolver r = c.getContentResolver();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                return (Bitmap) ContentResolver.class
                        .getMethod("loadThumbnail", Uri.class, Size.class, CancellationSignal.class)
                        .invoke(r, uri, new Size(px, px), null);
            }
            if (video) {
                return MediaStore.Video.Thumbnails.getThumbnail(r, id, MediaStore.Video.Thumbnails.MINI_KIND, null);
            }
            return rotate(MediaStore.Images.Thumbnails.getThumbnail(r, id, MediaStore.Images.Thumbnails.MINI_KIND, null));
        } catch (Throwable e) {
            return video ? null : decode(c, px);
        }
    }

    /** Decodes an image no larger than about max x max pixels, upright. */
    Bitmap decode(Context c, int max) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            InputStream in = c.getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > max) sample *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = sample;
            in = c.getContentResolver().openInputStream(uri);
            Bitmap b = BitmapFactory.decodeStream(in, null, o);
            in.close();
            return rotate(b);
        } catch (Throwable e) {
            return null;
        }
    }

    private Bitmap rotate(Bitmap b) {
        if (b == null || orientation == 0) return b;
        Matrix m = new Matrix();
        m.postRotate(orientation);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }
}
