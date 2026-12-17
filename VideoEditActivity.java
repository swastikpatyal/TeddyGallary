package com.mygallery.app;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VideoEditActivity extends Activity {
    static Media source;
    private static final int ACCENT = 0xFFF0AE78;
    private static final float[] SPEEDS = {0.5f, 1f, 1.5f, 2f};

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Media media;
    private VideoView video;
    private SeekBar from, to;
    private TextView range, mute, turn, speed, play;
    private ProgressBar busy;
    private int duration, sourceRotation, rotation, speedIndex = 1, position;
    private boolean muted, saving;

    /** Stops the preview at the end of the selected part. */
    private final Runnable watch = new Runnable() {
        public void run() {
            if (!video.isPlaying()) return;
            if (video.getCurrentPosition() >= to.getProgress()) pause();
            else ui.postDelayed(this, 100);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        media = source;
        if (media == null) { finish(); return; }
        readInfo();
        if (duration <= 0) { toast("Could not open this video"); finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        LinearLayout head = new LinearLayout(this);
        head.setPadding(dp(8), dp(8), dp(8), dp(8));
        head.addView(chip("Cancel", false, new Runnable() { public void run() { onBackPressed(); } }));
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        head.addView(chip("Save copy", true, new Runnable() { public void run() { export(); } }));
        root.addView(head);

        FrameLayout stage = new FrameLayout(this);
        video = new VideoView(this);
        video.setVideoURI(media.uri);
        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            public void onPrepared(MediaPlayer mp) { video.seekTo(Math.max(1, position)); }
        });
        video.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            public void onCompletion(MediaPlayer mp) { play.setText("\u25B6 Preview"); }
        });
        stage.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        busy = new ProgressBar(this);
        busy.setVisibility(View.GONE);
        stage.addView(busy, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        range = Ui.text(this, "", 14, Color.WHITE, true);
        range.setGravity(Gravity.CENTER);
        range.setPadding(0, dp(8), 0, 0);
        root.addView(range);
        from = bar(root, "Start", 0);
        to = bar(root, "End", duration);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        play = chip("\u25B6 Preview", false, new Runnable() { public void run() { preview(); } });
        row.addView(play);
        row.addView(chip("Save frame", false, new Runnable() { public void run() { saveFrame(); } }));
        root.addView(row);

        LinearLayout tools = new LinearLayout(this);
        tools.setGravity(Gravity.CENTER);
        tools.setPadding(0, 0, 0, dp(8));
        mute = chip("Sound on", false, new Runnable() { public void run() { muted = !muted; labels(); } });
        turn = chip("Rotate", false, new Runnable() { public void run() { rotation = (rotation + 90) % 360; labels(); } });
        speed = chip("Speed 1x", false, new Runnable() {
            public void run() { speedIndex = (speedIndex + 1) % SPEEDS.length; labels(); }
        });
        tools.addView(mute);
        tools.addView(turn);
        tools.addView(speed);
        root.addView(tools);
        setContentView(root);
        labels();
    }

    private void readInfo() {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(this, media.uri);
            duration = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            String turned = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (turned != null) sourceRotation = Integer.parseInt(turned);
        } catch (Exception e) {
            android.util.Log.e("TeddyGallary", "cannot read video", e);
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    private SeekBar bar(LinearLayout root, String label, int start) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(8), 0);
        row.addView(Ui.text(this, label, 13, Color.LTGRAY, false), new LinearLayout.LayoutParams(dp(40), -2));
        SeekBar s = new SeekBar(this);
        s.setMax(duration);
        s.setProgress(start);
        s.setContentDescription(label);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int p, boolean user) {
                if (!user) return;
                // Keep at least one second (or the whole clip) between start and end.
                int gap = Math.min(1000, duration);
                if (bar == from) p = Math.min(p, to.getProgress() - gap);
                else p = Math.max(p, from.getProgress() + gap);
                bar.setProgress(p);
                pause();
                video.seekTo(p);
                labels();
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        row.addView(s, new LinearLayout.LayoutParams(0, dp(40), 1));
        root.addView(row);
        return s;
    }

    private void labels() {
        if (from == null || to == null || mute == null) return;
        float factor = SPEEDS[speedIndex];
        int length = (int) ((to.getProgress() - from.getProgress()) / factor);
        range.setText(time(from.getProgress()) + " \u2013 " + time(to.getProgress()) + "   \u2022   saves as " + time(length));
        boolean silent = muted || factor != 1f;
        mute.setText(factor != 1f ? "No sound" : muted ? "Muted" : "Sound on");
        mute.setTextColor(silent ? ACCENT : Color.WHITE);
        turn.setText(rotation == 0 ? "Rotate" : "Rotate " + rotation + "\u00B0");
        turn.setTextColor(rotation == 0 ? Color.WHITE : ACCENT);
        speed.setText("Speed " + (factor == (int) factor ? String.valueOf((int) factor) : String.valueOf(factor)) + "x");
        speed.setTextColor(factor == 1f ? Color.WHITE : ACCENT);
    }

    private static String time(int ms) {
        return String.format("%d:%02d.%d", ms / 60000, ms / 1000 % 60, ms % 1000 / 100);
    }

    private void preview() {
        if (saving) return;
        if (video.isPlaying()) { pause(); return; }
        int now = video.getCurrentPosition();
        if (now < from.getProgress() || now >= to.getProgress() - 200) video.seekTo(from.getProgress());
        video.start();
        play.setText("Pause");
        ui.postDelayed(watch, 100);
    }

    private void pause() {
        video.pause();
        ui.removeCallbacks(watch);
        play.setText("\u25B6 Preview");
    }

    private void working(boolean on) {
        saving = on;
        busy.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void saveFrame() {
        if (saving) return;
        pause();
        final long at = video.getCurrentPosition() * 1000L;
        working(true);
        pool.execute(new Runnable() {
            public void run() {
                boolean ok = false;
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try {
                    r.setDataSource(getApplicationContext(), media.uri);
                    final Bitmap frame = r.getFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST);
                    Saver.save(getApplicationContext(), false, "Teddy_" + System.currentTimeMillis() + ".jpg",
                            "image/jpeg", new Saver.Writer() {
                                public void write(OutputStream out) throws Exception {
                                    if (!frame.compress(Bitmap.CompressFormat.JPEG, 95, out))
                                        throw new java.io.IOException("compress failed");
                                }
                            });
                    ok = true;
                } catch (Throwable e) {
                    android.util.Log.e("TeddyGallary", "frame failed", e);
                } finally {
                    try { r.release(); } catch (Exception ignored) {}
                }
                done(ok, "Frame saved to Pictures/TeddyGallary", "Could not save this frame", false);
            }
        });
    }

    private void export() {
        if (saving) return;
        pause();
        working(true);
        final long start = from.getProgress() * 1000L;
        // At the very end, take every remaining frame.
        final long end = to.getProgress() >= duration ? Long.MAX_VALUE : to.getProgress() * 1000L;
        final float factor = SPEEDS[speedIndex];
        final boolean silent = muted || factor != 1f;
        final int angle = sourceRotation + rotation;
        pool.execute(new Runnable() {
            public void run() {
                boolean ok = false;
                final File temp = new File(getCacheDir(), "export.mp4");
                try {
                    VideoTools.export(getApplicationContext(), media.uri, temp.getPath(), start, end, silent, angle, factor);
                    Saver.save(getApplicationContext(), true, "Teddy_" + System.currentTimeMillis() + ".mp4",
                            "video/mp4", new Saver.Writer() {
                                public void write(OutputStream out) throws Exception {
                                    InputStream in = new FileInputStream(temp);
                                    try {
                                        byte[] buffer = new byte[65536];
                                        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
                                    } finally {
                                        in.close();
                                    }
                                }
                            });
                    ok = true;
                } catch (Throwable e) {
                    android.util.Log.e("TeddyGallary", "export failed", e);
                } finally {
                    temp.delete();
                }
                done(ok, "Saved to Movies/TeddyGallary",
                        silent ? "This video format could not be saved" : "Could not save. Try again with sound muted", true);
            }
        });
    }

    private void done(final boolean ok, final String good, final String bad, final boolean close) {
        ui.post(new Runnable() {
            public void run() {
                if (isDestroyed()) return;
                working(false);
                toast(ok ? good : bad);
                if (ok && close) finish();
            }
        });
    }

    private TextView chip(String label, boolean active, final Runnable action) {
        TextView t = Ui.text(this, label, 14, active ? Color.BLACK : Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        if (active) t.setBackground(Ui.round(ACCENT, dp(24)));
        t.setPadding(dp(16), dp(10), dp(16), dp(10));
        t.setForeground(Ui.ripple(this, 24));
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { action.run(); }
        });
        return t;
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override public void onBackPressed() {
        if (saving) toast("Please wait, still saving");
        else super.onBackPressed();
    }

    @Override protected void onPause() {
        super.onPause();
        if (video != null && play != null) {
            position = video.getCurrentPosition();
            pause();
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        pool.shutdown();
    }
}
