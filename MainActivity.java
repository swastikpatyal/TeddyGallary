package com.mygallery.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LruCache<String, Bitmap> cache;

    private List<Media> all = new ArrayList<Media>();
    private final List<List<Media>> albums = new ArrayList<List<Media>>();
    private List<Media> openAlbum;
    private boolean albumTab, loaded;
    private int loadSeq, columns;

    /** A list row is a String (date header) or an int[] {start, end} range. */
    private final List<Object> rows = new ArrayList<Object>();
    private final Rows adapter = new Rows();

    private TextView title, subtitle, message;
    private ImageView back;
    private ListView list;
    private LinearLayout empty, photosTab, albumsTab;
    private TextView grant;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        cache = new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 8)) {
            protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
        };
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (!night && Build.VERSION.SDK_INT >= 26) // dark navigation bar icons on light background
            getWindow().getDecorView().setSystemUiVisibility(
                    getWindow().getDecorView().getSystemUiVisibility() | 0x10);

        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(20), dp(20), dp(12));
        back = Ui.icon(this, R.drawable.ic_back, color(R.color.text));
        back.setPadding(0, dp(10), dp(16), dp(10));
        back.setContentDescription("Back");
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onBackPressed(); }
        });
        header.addView(back, new LinearLayout.LayoutParams(dp(40), dp(44)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        title = Ui.text(this, "", 30, color(R.color.text), true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(title);
        subtitle = Ui.text(this, "", 14, color(R.color.muted), false);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.icon);
        header.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));
        column.addView(header);

        list = new ListView(this);
        list.setDivider(null);
        list.setSelector(android.R.color.transparent);
        list.setClipToPadding(false);
        list.setPadding(dp(10), 0, dp(10), dp(96));
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(adapter);
        column.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(column);

        empty = new LinearLayout(this);
        empty.setOrientation(LinearLayout.VERTICAL);
        empty.setGravity(Gravity.CENTER);
        message = Ui.text(this, "", 16, color(R.color.muted), false);
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(40), dp(16), dp(40), dp(20));
        empty.addView(message);
        grant = Ui.text(this, "Allow access", 16, color(R.color.bg), true);
        grant.setBackground(Ui.round(color(R.color.accent), dp(28)));
        grant.setPadding(dp(28), dp(14), dp(28), dp(14));
        grant.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // App settings works even after "Don't ask again".
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null)));
            }
        });
        empty.addView(grant, new LinearLayout.LayoutParams(-2, -2));
        root.addView(empty, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout nav = new LinearLayout(this);
        nav.setBackground(Ui.round(color(R.color.surface), dp(36)));
        nav.setElevation(dp(8));
        nav.setPadding(dp(8), dp(8), dp(8), dp(8));
        photosTab = tab("Photos", R.drawable.ic_photos, false);
        albumsTab = tab("Albums", R.drawable.ic_albums, true);
        nav.addView(photosTab);
        nav.addView(albumsTab);
        FrameLayout.LayoutParams where = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        where.bottomMargin = dp(16);
        root.addView(nav, where);

        setContentView(root);
        render();
        if (!hasAccess()) requestPermissions(permissions(), 1);
    }

    private LinearLayout tab(String label, int icon, final boolean isAlbums) {
        LinearLayout t = new LinearLayout(this);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(22), dp(12), dp(22), dp(12));
        t.addView(Ui.icon(this, icon, color(R.color.muted)), new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView name = Ui.text(this, label, 14, color(R.color.muted), true);
        name.setPadding(dp(8), 0, 0, 0);
        t.addView(name);
        t.setForeground(Ui.ripple(this, 28));
        t.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                albumTab = isAlbums;
                openAlbum = null;
                render();
                list.setSelection(0);
            }
        });
        return t;
    }

    private void style(LinearLayout tab, boolean active) {
        int c = color(active ? R.color.accent : R.color.muted);
        ((ImageView) tab.getChildAt(0)).setColorFilter(c);
        ((TextView) tab.getChildAt(1)).setTextColor(c);
        tab.setBackground(active ? Ui.round(color(R.color.accent_soft), dp(28)) : null);
        // Changing the background can reset padding, so set it again.
        tab.setPadding(dp(22), dp(12), dp(22), dp(12));
    }

    private String[] permissions() {
        if (Build.VERSION.SDK_INT >= 34) return new String[] {"android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"};
        if (Build.VERSION.SDK_INT >= 33) return new String[] {"android.permission.READ_MEDIA_IMAGES",
                "android.permission.READ_MEDIA_VIDEO"};
        if (Build.VERSION.SDK_INT >= 29) return new String[] {Manifest.permission.READ_EXTERNAL_STORAGE};
        return new String[] {Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE};
    }

    private boolean hasAccess() {
        for (String p : permissions())
            if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) return true;
        return false;
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] results) { reload(); }

    @Override protected void onResume() {
        super.onResume();
        reload();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
    }

    private void reload() {
        if (!hasAccess()) { render(); return; }
        final int seq = ++loadSeq;
        pool.execute(new Runnable() {
            public void run() {
                final List<Media> items = Media.load(getApplicationContext());
                ui.post(new Runnable() {
                    public void run() {
                        if (seq != loadSeq || isDestroyed()) return;
                        all = items;
                        loaded = true;
                        Map<String, List<Media>> byId = new LinkedHashMap<String, List<Media>>();
                        for (Media m : all) {
                            if (!byId.containsKey(m.bucketId)) byId.put(m.bucketId, new ArrayList<Media>());
                            byId.get(m.bucketId).add(m);
                        }
                        albums.clear();
                        albums.addAll(byId.values());
                        if (openAlbum != null) openAlbum = byId.get(openAlbum.get(0).bucketId);
                        render();
                    }
                });
            }
        });
    }

    private boolean showingAlbums() { return albumTab && openAlbum == null; }

    private List<Media> items() { return openAlbum != null ? openAlbum : all; }

    private String day(long seconds) {
        long ms = seconds * 1000;
        if (DateUtils.isToday(ms)) return "Today";
        if (DateUtils.isToday(ms + DateUtils.DAY_IN_MILLIS)) return "Yesterday";
        return DateFormat.format("EEE, d MMM yyyy", new Date(ms)).toString();
    }

    private void render() {
        int width = getResources().getConfiguration().screenWidthDp;
        columns = showingAlbums() ? Math.max(2, width / 190) : Math.max(3, width / 120);
        rows.clear();
        if (showingAlbums()) {
            for (int i = 0; i < albums.size(); i += columns)
                rows.add(new int[] {i, Math.min(i + columns, albums.size())});
        } else {
            List<Media> shown = items();
            int i = 0;
            while (i < shown.size()) {
                String day = day(shown.get(i).date);
                int end = i + 1;
                while (end < shown.size() && day(shown.get(end).date).equals(day)) end++;
                rows.add(day);
                for (; i < end; i += columns) rows.add(new int[] {i, Math.min(i + columns, end)});
                i = end;
            }
        }

        title.setText(openAlbum != null ? openAlbum.get(0).bucket : albumTab ? "Albums" : "TeddyGallary");
        int n = showingAlbums() ? albums.size() : items().size();
        subtitle.setText(!loaded ? "" : n + (showingAlbums() ? (n == 1 ? " album" : " albums") : (n == 1 ? " item" : " items")));
        back.setVisibility(openAlbum != null ? View.VISIBLE : View.GONE);
        style(photosTab, !albumTab);
        style(albumsTab, albumTab);

        boolean access = hasAccess();
        boolean none = loaded && all.isEmpty();
        empty.setVisibility(!access || none ? View.VISIBLE : View.GONE);
        grant.setVisibility(access ? View.GONE : View.VISIBLE);
        message.setText(!access ? "Let TeddyGallary see your photos and videos to show them here."
                : "No photos or videos yet");
        adapter.notifyDataSetChanged();
    }

    private void open(int index) {
        if (showingAlbums()) {
            openAlbum = albums.get(index);
            render();
            list.setSelection(0);
        } else {
            ViewerActivity.items = new ArrayList<Media>(items());
            startActivity(new Intent(this, ViewerActivity.class).putExtra("pos", index));
        }
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        render();
    }

    @Override public void onBackPressed() {
        if (openAlbum != null) { openAlbum = null; render(); list.setSelection(0); }
        else super.onBackPressed();
    }

    private int dp(int v) { return Ui.dp(this, v); }

    private int color(int res) { return Ui.color(this, res); }

    private static class Square extends FrameLayout {
        Square(android.content.Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); }
    }

    private static class Cell {
        LinearLayout box;
        Square square;
        ImageView image;
        TextView badge, name, count;
        String key;
    }

    private Cell newCell(boolean album) {
        Cell c = new Cell();
        c.box = new LinearLayout(this);
        c.box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(album ? 6 : 2);
        c.box.setPadding(pad, pad, pad, pad);
        int radius = album ? 22 : 12;
        c.square = new Square(this);
        c.square.setBackground(Ui.round(color(R.color.surface), dp(radius)));
        c.square.setClipToOutline(true);
        c.image = new ImageView(this);
        c.image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        c.square.addView(c.image, new FrameLayout.LayoutParams(-1, -1));
        c.badge = Ui.text(this, "", 11, Color.WHITE, true);
        c.badge.setBackground(Ui.round(0x99000000, dp(10)));
        c.badge.setPadding(dp(7), dp(2), dp(7), dp(2));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        corner.setMargins(dp(6), dp(6), dp(6), dp(6));
        c.square.addView(c.badge, corner);
        c.square.setForeground(Ui.ripple(this, radius));
        c.box.addView(c.square);
        c.name = Ui.text(this, "", 15, color(R.color.text), true);
        c.name.setSingleLine(true);
        c.name.setEllipsize(TextUtils.TruncateAt.END);
        c.name.setPadding(dp(4), dp(8), dp(4), 0);
        c.count = Ui.text(this, "", 13, color(R.color.muted), false);
        c.count.setPadding(dp(4), 0, dp(4), dp(6));
        if (album) {
            c.box.addView(c.name);
            c.box.addView(c.count);
        }
        return c;
    }

    private void bind(final Cell cell, final Media m) {
        final String key = m.uri + "@" + m.date;
        cell.key = key;
        Bitmap hit = cache.get(key);
        cell.image.setImageBitmap(hit);
        if (hit != null) return;
        pool.execute(new Runnable() {
            public void run() {
                if (!key.equals(cell.key)) return; // scrolled away
                final Bitmap b = m.thumbnail(getApplicationContext(), 400);
                if (b == null) return;
                cache.put(key, b);
                ui.post(new Runnable() {
                    public void run() { if (key.equals(cell.key)) cell.image.setImageBitmap(b); }
                });
            }
        });
    }

    private class Rows extends BaseAdapter {
        public int getCount() { return rows.size(); }
        public Object getItem(int i) { return rows.get(i); }
        public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 3; }
        @Override public int getItemViewType(int i) {
            return rows.get(i) instanceof String ? 0 : showingAlbums() ? 2 : 1;
        }

        public View getView(int pos, View view, ViewGroup parent) {
            Object row = rows.get(pos);
            if (row instanceof String) {
                TextView header = (TextView) view;
                if (header == null) {
                    header = Ui.text(MainActivity.this, "", 16, color(R.color.text), true);
                    header.setPadding(dp(8), dp(18), dp(8), dp(8));
                }
                header.setText((String) row);
                return header;
            }
            boolean album = showingAlbums();
            LinearLayout line = (LinearLayout) view;
            if (line == null || line.getChildCount() != columns) {
                line = new LinearLayout(MainActivity.this);
                for (int i = 0; i < columns; i++) {
                    Cell cell = newCell(album);
                    cell.box.setTag(cell);
                    line.addView(cell.box, new LinearLayout.LayoutParams(0, -2, 1));
                }
            }
            int[] range = (int[]) row;
            for (int i = 0; i < columns; i++) {
                Cell cell = (Cell) line.getChildAt(i).getTag();
                final int index = range[0] + i;
                if (index >= range[1]) {
                    cell.box.setVisibility(View.INVISIBLE);
                    cell.key = null;
                    continue;
                }
                cell.box.setVisibility(View.VISIBLE);
                Media m;
                if (album) {
                    m = albums.get(index).get(0);
                    cell.name.setText(m.bucket);
                    cell.count.setText(String.valueOf(albums.get(index).size()));
                    cell.badge.setVisibility(View.GONE);
                } else {
                    m = items().get(index);
                    long s = m.duration / 1000;
                    cell.badge.setVisibility(m.video ? View.VISIBLE : View.GONE);
                    cell.badge.setText(String.format("\u25B6 %d:%02d", s / 60, s % 60));
                }
                cell.square.setContentDescription(album ? m.bucket : m.name);
                cell.square.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { open(index); }
                });
                bind(cell, m);
            }
            return line;
        }
    }
}
