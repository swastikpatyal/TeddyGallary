package com.mygallery.app;

/** Crop box geometry in picture pixels. Boxes are {left, top, right, bottom}. No Android types. */
class CropMath {
    static final int LEFT = 1, TOP = 2, RIGHT = 4, BOTTOM = 8, MOVE = 16;

    /** Largest centred box of the given width/height ratio; ratio 0 means the whole picture. */
    static float[] initial(float w, float h, float ratio) {
        if (ratio <= 0) return new float[] {0, 0, w, h};
        float bw = Math.min(w, h * ratio), bh = bw / ratio;
        return new float[] {(w - bw) / 2, (h - bh) / 2, (w + bw) / 2, (h + bh) / 2};
    }

    static void drag(float[] r, int handle, float dx, float dy, float w, float h, float ratio, float min) {
        if (handle == MOVE) {
            float mx = clamp(dx, -r[0], w - r[2]), my = clamp(dy, -r[1], h - r[3]);
            r[0] += mx; r[2] += mx; r[1] += my; r[3] += my;
            return;
        }
        if (ratio <= 0) {
            if ((handle & LEFT) != 0) r[0] = clamp(r[0] + dx, 0, r[2] - min);
            if ((handle & RIGHT) != 0) r[2] = clamp(r[2] + dx, r[0] + min, w);
            if ((handle & TOP) != 0) r[1] = clamp(r[1] + dy, 0, r[3] - min);
            if ((handle & BOTTOM) != 0) r[3] = clamp(r[3] + dy, r[1] + min, h);
            return;
        }
        // Locked shape: only corners resize, and the opposite corner stays put.
        boolean left = (handle & LEFT) != 0, top = (handle & TOP) != 0;
        if ((handle & (LEFT | RIGHT)) == 0 || (handle & (TOP | BOTTOM)) == 0) return;
        float ax = left ? r[2] : r[0], ay = top ? r[3] : r[1];
        float wantW = (r[2] - r[0]) + (left ? -dx : dx);
        float wantH = (r[3] - r[1]) + (top ? -dy : dy);
        float bw = Math.abs(dx) >= Math.abs(dy) ? wantW : wantH * ratio;
        float max = Math.min(left ? ax : w - ax, (top ? ay : h - ay) * ratio);
        bw = Math.min(max, Math.max(bw, Math.min(max, Math.max(min, min * ratio))));
        float bh = bw / ratio;
        r[0] = left ? ax - bw : ax;
        r[2] = left ? ax : ax + bw;
        r[1] = top ? ay - bh : ay;
        r[3] = top ? ay : ay + bh;
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
}
