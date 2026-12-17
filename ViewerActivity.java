package com.mygallery.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ViewerActivity extends Activity {
    static List<Media> items;
    private static final int DELETE = 2, RETRY = 3;

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int pos;
    private ZoomView image;
    private VideoView video;
    private ImageView play;
    private TextView date, count;
    private View top, bottom, edit;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (items == null || items.isEmpty()) { finish(); return; }
        pos = state != null ? state.getInt("pos") : getIntent().getIntExtra("pos", 0);
        pos = Math.max(0, Math.min(pos, items.size() - 1));

        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        image = new ZoomView(this, new ZoomView.Listener() {
            public void onSwipe(int d) {
                int next = pos + d;
                if (next >= 0 && next < items.size()) { pos = next; show(); }
            }
            public void onTap() {
                int v = top.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE;
                top.setVisibility(v);
                bottom.setVisibility(v);
            }
        });
        root.addView(image, new FrameLayout.LayoutParams(-1, -1));

        video = new VideoView(this);
        MediaController controls = new MediaController(this);
        controls.setAnchorView(video);
        video.setMediaController(controls);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        play = Ui.icon(this, R.drawable.ic_play, Color.WHITE);
        play.setBackground(Ui.round(0x99000000, Ui.dp(this, 40)));
        int in = Ui.dp(this, 18);
        play.setPadding(in, in, in, in);
        play.setContentDescription("Play");
        play.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { playVideo(); }
        });
        root.addView(play, new FrameLayout.LayoutParams(Ui.dp(this, 80), Ui.dp(this, 80), Gravity.CENTER));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackground(fade(GradientDrawable.Orientation.TOP_BOTTOM));
        head.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 24));
        ImageView back = Ui.icon(this, R.drawable.ic_back, Color.WHITE);
        int p = Ui.dp(this, 12);
        back.setPadding(p, p, p, p);
        back.setContentDescription("Back");
        back.setBackground(Ui.ripple(this, 24));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        head.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        date = Ui.text(this, "", 16, Color.WHITE, true);
        date.setPadding(Ui.dp(this, 8), 0, 0, 0);
        head.addView(date, new LinearLayout.LayoutParams(0, -2, 1));
        count = Ui.text(this, "", 13, 0xCCFFFFFF, false);
        head.addView(count);
        root.addView(head, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        top = head;

        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(fade(GradientDrawable.Orientation.BOTTOM_TOP));
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 28), Ui.dp(this, 16), Ui.dp(this, 12));
        bar.addView(action("Share", R.drawable.ic_share, new Runnable() { public void run() { share(); } }));
        edit = action("Edit", R.drawable.ic_edit, new Runnable() { public void run() {
            video.stopPlayback();
            Media m = items.get(pos);
            if (m.video) {
                if (video.getVisibility() == View.VISIBLE) stopVideo();
                VideoEditActivity.source = m;
                startActivity(new Intent(ViewerActivity.this, VideoEditActivity.class));
            } else {
                EditActivity.source = m;
                startActivity(new Intent(ViewerActivity.this, EditActivity.class));
            }
        } });
        bar.addView(edit);
        bar.addView(action("Info", R.drawable.ic_info, new Runnable() { public void run() { info(); } }));
        bar.addView(action("Delete", R.drawable.ic_delete, new Runnable() { public void run() { confirmDelete(); } }));
        root.addView(bar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        bottom = bar;

        setContentView(root);
        show();
    }

    private GradientDrawable fade(GradientDrawable.Orientation from) {
        return new GradientDrawable(from, new int[] {0xCC000000, 0x00000000});
    }

    private View action(String label, int icon, final Runnable run) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        box.addView(Ui.icon(this, icon, Color.WHITE), new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
        TextView t = Ui.text(this, label, 12, Color.WHITE, false);
        t.setPadding(0, Ui.dp(this, 4), 0, 0);
        box.addView(t);
        box.setForeground(Ui.ripple(this, 20));
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { run.run(); }
        });
        box.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        return box;
    }

    private void show() {
        final Media m = items.get(pos);
        video.stopPlayback();
        video.setVisibility(View.GONE);
        image.setVisibility(View.VISIBLE);
        image.setImageBitmap(null);
        play.setVisibility(m.video ? View.VISIBLE : View.GONE);
        count.setText((pos + 1) + " / " + items.size());
        date.setText(DateFormat.format("d MMM yyyy, h:mm a", new Date(m.date * 1000)));
        pool.execute(new Runnable() {
            public void run() {
                if (!current(m)) return;
                final Bitmap b = m.video ? m.thumbnail(getApplicationContext(), 1024)
                        : m.decode(getApplicationContext(), 3072);
                ui.post(new Runnable() {
                    public void run() { if (current(m) && !isDestroyed()) image.setImageBitmap(b); }
                });
            }
        });
    }

    private boolean current(Media m) { return pos < items.size() && items.get(pos) == m; }

    private void playVideo() {
        image.setVisibility(View.GONE);
        play.setVisibility(View.GONE);
        top.setVisibility(View.VISIBLE);
        bottom.setVisibility(View.GONE);
        video.setVisibility(View.VISIBLE);
        video.setVideoURI(items.get(pos).uri);
        video.setOnCompletionListener(new android.media.MediaPlayer.OnCompletionListener() {
            public void onCompletion(android.media.MediaPlayer mp) { stopVideo(); }
        });
        video.start();
    }

    private void stopVideo() {
        bottom.setVisibility(View.VISIBLE);
        show();
    }

    @Override public void onBackPressed() {
        if (video.getVisibility() == View.VISIBLE) stopVideo();
        else super.onBackPressed();
    }

    private void share() {
        Media m = items.get(pos);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(m.mime != null ? m.mime : m.video ? "video/*" : "image/*")
                .putExtra(Intent.EXTRA_STREAM, m.uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(android.content.ClipData.newRawUri("", m.uri));
        startActivity(Intent.createChooser(send, "Share"));
    }

    private void info() {
        Media m = items.get(pos);
        String s = "Name: " + m.name
                + "\nAlbum: " + m.bucket
                + "\nDate: " + DateFormat.format("d MMM yyyy, h:mm a", new Date(m.date * 1000))
                + "\nSize: " + Formatter.formatFileSize(this, m.size)
                + "\nResolution: " + m.width + " × " + m.height;
        new AlertDialog.Builder(this).setTitle("Details").setMessage(s).setPositiveButton("OK", null).show();
    }

    private void confirmDelete() {
        // Android 11+ shows its own confirmation dialog.
        if (Build.VERSION.SDK_INT >= 30) { delete(); return; }
        new AlertDialog.Builder(this).setMessage("Delete this file permanently?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { delete(); }
                }).show();
    }

    private void delete() {
        Uri uri = items.get(pos).uri;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                PendingIntent ask = (PendingIntent) Class.forName("android.provider.MediaStore")
                        .getMethod("createDeleteRequest", ContentResolver.class, Collection.class)
                        .invoke(null, getContentResolver(), Collections.singletonList(uri));
                startIntentSenderForResult(ask.getIntentSender(), DELETE, null, 0, 0, 0);
            } else if (getContentResolver().delete(uri, null, null) > 0) {
                removed();
            } else {
                failed();
            }
        } catch (SecurityException e) {
            // Android 10 asks the user to approve, then we try again.
            try {
                Object action = e.getClass().getMethod("getUserAction").invoke(e);
                PendingIntent ask = (PendingIntent) action.getClass().getMethod("getActionIntent").invoke(action);
                startIntentSenderForResult(ask.getIntentSender(), RETRY, null, 0, 0, 0);
            } catch (Exception other) {
                failed();
            }
        } catch (Exception e) {
            failed();
        }
    }

    private void failed() { Toast.makeText(this, "Could not delete this file", Toast.LENGTH_LONG).show(); }

    private void removed() {
        items.remove(pos);
        if (items.isEmpty()) { finish(); return; }
        pos = Math.min(pos, items.size() - 1);
        show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK) return;
        if (request == DELETE) removed();
        else if (request == RETRY) delete();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("pos", pos);
    }

    @Override protected void onPause() {
        super.onPause();
        if (video != null) video.pause();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
    }
}
