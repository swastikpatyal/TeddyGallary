package com.mygallery.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.ImageView;
import android.widget.TextView;

/** Small helpers for building the screens in code. */
class Ui {
    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static int color(Context c, int res) { return c.getResources().getColor(res, c.getTheme()); }

    static GradientDrawable round(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    static Drawable ripple(Context c, int radiusDp) {
        return new RippleDrawable(ColorStateList.valueOf(0x40888888), null, round(0xFFFFFFFF, dp(c, radiusDp)));
    }

    static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static ImageView icon(Context c, int res, int color) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setColorFilter(color);
        return i;
    }
}
