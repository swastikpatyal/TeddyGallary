package com.mygallery.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EditActivity extends Activity {
    static Media source;
    private static final int ACCENT = 0xFFF0AE78;
    private static final String[] TOOLS = {"Crop", "Rotate", "Adjust", "Filters", "Draw", "Text"};
    private static final String[] FILTERS = {"Original", "Mono", "Sepia", "Vivid", "Warm", "Cool", "Fade", "Invert"};
    private static final String[] ADJUST = {"Brightness", "Contrast", "Saturation", "Warmth"};
    private static final String[] RATIO_NAMES = {"Free", "Original", "1:1", "4:3", "3:4", "16:9", "9:16"};

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Media media;
    private Bitmap original;
    private EditView view;
    private LinearLayout panel, tools;
    private ProgressBar busy;
    private int tool = -1, filter, adjusting, ratioChoice;
    private final int[] values = new int[4]; // each -100..100
    private boolean changed, saving;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        media = source;
        if (media == null) { finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);

        LinearLayout head = new LinearLayout(this);
        head.setPadding(dp(8), dp(8), dp(8), dp(8));
        head.addView(chip("Cancel", false, new Runnable() { public void run() { onBackPressed(); } }));
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        head.addView(chip("Reset", false, new Runnable() { public void run() { reset(); } }));
        head.addView(chip("Save copy", true, new Runnable() { public void run() { save(); } }));
        root.addView(head);

        FrameLayout stage = new FrameLayout(this);
        view = new EditView(this);
        stage.addView(view, new FrameLayout.LayoutParams(-1, -1));
        busy = new ProgressBar(this);
        stage.addView(busy, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setMinimumHeight(dp(112));
        panel.setGravity(Gravity.CENTER);
        root.addView(panel);
        tools = new LinearLayout(this);
        tools.setPadding(dp(4), dp(4), dp(4), dp(8));
        root.addView(tools);
        setContentView(root);
        showTools();

        pool.execute(new Runnable() {
            public void run() {
                Bitmap b = media.decode(getApplicationContext(), 4096);
                try {
                    if (b != null) b = b.copy(Bitmap.Config.ARGB_8888, true);
                } catch (OutOfMemoryError e) {
                    b = null;
                }
                final Bitmap loaded = b;
                ui.post(new Runnable() {
                    public void run() {
                        if (isDestroyed()) return;
                        busy.setVisibility(View.GONE);
                        if (loaded == null) { toast("Could not open this photo"); finish(); return; }
                        original = loaded;
                        view.picture = loaded;
                        view.invalidate();
                    }
                });
            }
        });
    }

    private void showTools() {
        tools.removeAllViews();
        for (int i = 0; i < TOOLS.length; i++) {
            final int which = i;
            TextView t = chip(TOOLS[i], false, new Runnable() { public void run() { select(which); } });
            t.setTextColor(i == tool ? ACCENT : Color.WHITE);
            t.setPadding(0, dp(12), 0, dp(12));
            tools.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private void select(int which) {
        if (original == null || saving) return;
        if (which <= 1 && !bake()) return; // crop and rotate need text and drawing merged in
        tool = which;
        view.crop = null;
        view.drawing = tool == 4;
        view.typing = tool == 5;
        if (tool == 0) setRatio(0);
        showTools();
        showPanel();
        view.invalidate();
    }

    private void showPanel() {
        panel.removeAllViews();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(4), dp(8), dp(4));
        if (tool == 0) {
            for (int i = 0; i < RATIO_NAMES.length; i++) {
                final int choice = i;
                row.addView(chip(RATIO_NAMES[i], i == ratioChoice, new Runnable() {
                    public void run() { setRatio(choice); showPanel(); }
                }));
            }
            panel.addView(scroller(row));
            panel.addView(chip("Apply crop", true, new Runnable() { public void run() { applyCrop(); } }),
                    new LinearLayout.LayoutParams(-2, -2));
        } else if (tool == 1) {
            row.addView(chip("Rotate left", false, turn(-90, 1, 1)));
            row.addView(chip("Rotate right", false, turn(90, 1, 1)));
            row.addView(chip("Flip \u2194", false, turn(0, -1, 1)));
            row.addView(chip("Flip \u2195", false, turn(0, 1, -1)));
            panel.addView(scroller(row));
        } else if (tool == 2) {
            SeekBar bar = new SeekBar(this);
            bar.setMax(200);
            bar.setProgress(values[adjusting] + 100);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int p, boolean user) {
                    if (!user) return;
                    values[adjusting] = p - 100;
                    changed = true;
                    view.setColors(colors());
                }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) {}
            });
            panel.addView(bar, new LinearLayout.LayoutParams(-1, dp(48)));
            for (int i = 0; i < ADJUST.length; i++) {
                final int which = i;
                row.addView(chip(ADJUST[i], i == adjusting, new Runnable() {
                    public void run() { adjusting = which; showPanel(); }
                }));
            }
            panel.addView(scroller(row));
        } else if (tool == 3) {
            for (int i = 0; i < FILTERS.length; i++) {
                final int which = i;
                row.addView(chip(FILTERS[i], i == filter, new Runnable() {
                    public void run() {
                        filter = which;
                        changed = true;
                        view.setColors(colors());
                        showPanel();
                    }
                }));
            }
            panel.addView(scroller(row));
        } else if (tool == 4 || tool == 5) {
            int[] pens = {0xFFFF3B30, 0xFFFFCC00, 0xFF34C759, 0xFF0A84FF, 0xFFFFFFFF, 0xFF000000};
            String[] names = {"Red", "Yellow", "Green", "Blue", "White", "Black"};
            for (int i = 0; i < pens.length; i++) {
                final int color = pens[i];
                View dot = new View(this);
                GradientDrawable circle = Ui.round(color, dp(20));
                int chosen = tool == 5 && view.selected != null ? view.selected.paint.getColor() : view.penColor;
                circle.setStroke(dp(chosen == color ? 4 : 1), chosen == color ? ACCENT : Color.GRAY);
                dot.setBackground(circle);
                dot.setContentDescription(names[i]);
                dot.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        view.penColor = color;
                        if (tool == 5 && view.selected != null) view.selected.paint.setColor(color);
                        view.invalidate();
                        showPanel();
                    }
                });
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(36), dp(36));
                size.setMargins(dp(6), 0, dp(6), 0);
                row.addView(dot, size);
            }
            panel.addView(scroller(row));
            LinearLayout more = new LinearLayout(this);
            more.setGravity(Gravity.CENTER);
            if (tool == 5) {
                more.addView(chip("Add text", true, new Runnable() { public void run() { askText(); } }));
                more.addView(chip("A\u2212", false, resize(0.85f)));
                more.addView(chip("A+", false, resize(1.18f)));
                more.addView(chip("Remove", false, new Runnable() {
                    public void run() {
                        view.texts.remove(view.selected);
                        view.selected = view.texts.isEmpty() ? null : view.texts.get(view.texts.size() - 1);
                        view.invalidate();
                        showPanel();
                    }
                }));
                panel.addView(more);
                return;
            }
            more.addView(chip("Thin", view.penDp == 3, pen(3)));
            more.addView(chip("Medium", view.penDp == 6, pen(6)));
            more.addView(chip("Thick", view.penDp == 14, pen(14)));
            more.addView(chip("Undo", false, new Runnable() {
                public void run() {
                    if (!view.strokes.isEmpty()) view.strokes.remove(view.strokes.size() - 1);
                    view.invalidate();
                }
            }));
            panel.addView(more);
        }
    }

    private void askText() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("Type here");
        new AlertDialog.Builder(this).setTitle("Add text").setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String s = input.getText().toString().trim();
                        if (s.length() == 0) return;
                        view.addText(s);
                        showPanel();
                    }
                }).show();
    }

    private Runnable resize(final float factor) {
        return new Runnable() {
            public void run() {
                if (view.selected == null) return;
                view.selected.paint.setTextSize(view.selected.paint.getTextSize() * factor);
                view.invalidate();
            }
        };
    }

    private Runnable pen(final float size) {
        return new Runnable() { public void run() { view.penDp = size; showPanel(); } };
    }

    private void setRatio(int choice) {
        ratioChoice = choice;
        float w = view.picture.getWidth(), h = view.picture.getHeight();
        float[] ratios = {0, w / h, 1, 4f / 3, 3f / 4, 16f / 9, 9f / 16};
        view.ratio = ratios[choice];
        view.crop = CropMath.initial(w, h, view.ratio);
        view.invalidate();
    }

    private void applyCrop() {
        float[] c = view.crop;
        if (c == null) return;
        Bitmap b = view.picture;
        int x = Math.max(0, Math.round(c[0])), y = Math.max(0, Math.round(c[1]));
        int w = Math.max(1, Math.min(b.getWidth() - x, Math.round(c[2] - c[0])));
        int h = Math.max(1, Math.min(b.getHeight() - y, Math.round(c[3] - c[1])));
        try {
            view.picture = Bitmap.createBitmap(b, x, y, w, h);
            changed = true;
            setRatio(0);
            showPanel();
        } catch (OutOfMemoryError e) {
            toast("Not enough memory to crop this photo");
        }
    }

    private Runnable turn(final int degrees, final int sx, final int sy) {
        return new Runnable() {
            public void run() {
                Matrix m = new Matrix();
                m.postScale(sx, sy);
                m.postRotate(degrees);
                Bitmap b = view.picture;
                try {
                    view.picture = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
                    changed = true;
                    view.invalidate();
                } catch (OutOfMemoryError e) {
                    toast("Not enough memory to rotate this photo");
                }
            }
        };
    }

    /** Draws finished pen strokes into the picture, so later crops and turns keep them. */
    private boolean bake() {
        if (view.strokes.isEmpty() && view.texts.isEmpty()) return true;
        try {
            Bitmap b = view.picture.copy(Bitmap.Config.ARGB_8888, true);
            Canvas c = new Canvas(b);
            for (EditView.Stroke s : view.strokes) c.drawPath(s.path, s.paint);
            for (EditView.Label l : view.texts) l.draw(c);
            view.picture = b;
            view.strokes.clear();
            view.texts.clear();
            view.selected = null;
            changed = true;
            return true;
        } catch (OutOfMemoryError e) {
            toast("Not enough memory to keep the drawing");
            return false;
        }
    }

    private ColorMatrix colors() {
        ColorMatrix m = new ColorMatrix();
        switch (filter) {
            case 1: m.setSaturation(0); break;
            case 2:
                m.setSaturation(0);
                m.postConcat(channels(1.07f, 1f, 0.82f, 12));
                break;
            case 3: m.setSaturation(1.5f); break;
            case 4: m.postConcat(channels(1.12f, 1.02f, 0.88f, 0)); break;
            case 5: m.postConcat(channels(0.9f, 1f, 1.14f, 0)); break;
            case 6: m.postConcat(channels(0.82f, 0.82f, 0.82f, 34)); break;
            case 7: m.postConcat(channels(-1, -1, -1, 255)); break;
        }
        ColorMatrix saturation = new ColorMatrix();
        saturation.setSaturation(1 + values[2] / 100f);
        m.postConcat(saturation);
        float warm = values[3] / 500f;
        m.postConcat(channels(1 + warm, 1, 1 - warm, 0));
        float contrast = 1 + values[1] / 200f;
        float shift = 128 * (1 - contrast) + values[0] * 0.8f;
        m.postConcat(channels(contrast, contrast, contrast, shift));
        return m;
    }

    private static ColorMatrix channels(float r, float g, float b, float add) {
        return new ColorMatrix(new float[] {
                r, 0, 0, 0, add,
                0, g, 0, 0, add,
                0, 0, b, 0, add,
                0, 0, 0, 1, 0});
    }

    private void reset() {
        if (original == null || saving) return;
        view.picture = original;
        view.strokes.clear();
        view.crop = null;
        view.drawing = false;
        view.typing = false;
        view.texts.clear();
        view.selected = null;
        tool = -1;
        filter = 0;
        for (int i = 0; i < values.length; i++) values[i] = 0;
        changed = false;
        view.setColors(colors());
        showTools();
        showPanel();
    }

    private void save() {
        if (original == null || saving) return;
        // A crop box that is still open is applied as part of saving.
        if (view.crop != null && (view.crop[0] > 0.5f || view.crop[1] > 0.5f
                || view.crop[2] < view.picture.getWidth() - 0.5f || view.crop[3] < view.picture.getHeight() - 0.5f))
            applyCrop();
        if (!bake()) return;
        saving = true;
        view.crop = null;
        view.drawing = false;
        view.typing = false;
        view.invalidate();
        panel.removeAllViews();
        busy.setVisibility(View.VISIBLE);
        final Bitmap picture = view.picture;
        final android.graphics.Paint paint = view.picturePaint;
        pool.execute(new Runnable() {
            public void run() {
                boolean ok = false;
                try {
                    Bitmap out = Bitmap.createBitmap(picture.getWidth(), picture.getHeight(), Bitmap.Config.ARGB_8888);
                    new Canvas(out).drawBitmap(picture, 0, 0, paint);
                    write(out);
                    ok = true;
                } catch (Throwable e) {
                    android.util.Log.e("TeddyGallary", "save failed", e);
                }
                final boolean saved = ok;
                ui.post(new Runnable() {
                    public void run() {
                        saving = false;
                        if (isDestroyed()) return;
                        busy.setVisibility(View.GONE);
                        if (saved) {
                            toast("Saved to Pictures/TeddyGallary");
                            finish();
                        } else {
                            toast("Could not save the photo");
                            showPanel();
                        }
                    }
                });
            }
        });
    }

    private void write(final Bitmap b) throws Exception {
        boolean png = "image/png".equals(media.mime);
        final Bitmap.CompressFormat format = png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG;
        Saver.save(getApplicationContext(), false, "Teddy_" + System.currentTimeMillis() + (png ? ".png" : ".jpg"),
                png ? "image/png" : "image/jpeg", new Saver.Writer() {
                    public void write(java.io.OutputStream out) throws Exception {
                        if (!b.compress(format, 95, out)) throw new java.io.IOException("compress failed");
                    }
                });
    }

    @Override public void onBackPressed() {
        if (saving) return;
        if (!changed && view.strokes.isEmpty() && view.texts.isEmpty()) { finish(); return; }
        new AlertDialog.Builder(this).setMessage("Discard your changes?")
                .setNegativeButton("Keep editing", null)
                .setPositiveButton("Discard", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { finish(); }
                }).show();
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

    private View scroller(LinearLayout row) {
        HorizontalScrollView s = new HorizontalScrollView(this);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(row);
        s.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        return s;
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override protected void onDestroy() {
        super.onDestroy();
        pool.shutdown();
    }
}
